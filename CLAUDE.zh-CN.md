# Multi Language

[English](CLAUDE.md) | 简体中文

> 注：本文档描述的是插件早期的 Go 专用阶段（原 "Go Language Helper"），尚未涵盖当前版本的 PHP、Python、Lua、JavaScript/TypeScript 与 Vue 支持；这些内容请以 [README](README.zh-CN.md) 与 [DETAIL](docs/DETAIL.zh-CN.md) 为准。

一款为未内置 Go 支持的 IDE 添加 Go 语言支持的 IntelliJ Platform 插件，主要面向 **PyCharm**，但也适用于任何基于 IntelliJ 的 IDE。

本插件刻意保持轻量。它**不**实现 Go 编译器前端，而是：

1. 让 IDE 认识到 `.go`、`go.mod` 和 `go.work` 是真正的语言（文件类型、词法分析器、颜色、注释、括号）。
2. 通过 **LSP4IJ** 插件启动并管理官方 **gopls** 语言服务器，由它提供补全、诊断、悬停提示、导航、重命名、格式化、代码折叠、签名帮助和结构视图。
3. 自动查找 Go 工具链，并在缺少 `gopls` 时提示安装，用户因此无需手动填写 LSP4IJ 服务器模板。

核心分工原则：**语法是插件的工作，语义是 gopls 的工作。** 任何需要理解标识符*含义*的事情，都通过 LSP 询问。

## 目录结构

```
build.gradle.kts                         IntelliJ Platform Gradle Plugin 2.x build
gradle.properties                        IDE to build against, LSP4IJ version, build JVM flags
src/main/resources/META-INF/plugin.xml   every extension point registration
src/main/kotlin/io/github/black1552/golang/
  lang/        Language + FileType definitions for go, go.mod, go.work
  lexer/       the shared hand written lexer
  psi/         token types and the flat parser definition
  highlight/   syntax highlighter, colour keys, colour settings page
  editor/      commenter, brace matcher, quote handler
  lsp/         gopls process, LSP client, toolchain discovery, installer, notifications
  run/         run configurations for go run/build/test/vet, and the gutter icons
  settings/    persisted settings and the Settings UI
  actions/     Tools menu actions
src/test/kotlin/                         lexer tests (no IDE fixture needed)
```

## 各个部分为何存在

**`lang/`：`GoDialect`、三种语言和文件类型。**
平台几乎所有机制都以 `Language` 为键，因此 `.go` 必须成为一种 `Language`，否则只会被当作纯文本。之所以定义三种语言而不是一种，是因为 gopls 会根据 LSP `languageId`（`go`、`go.mod`、`go.work`）走不同分支，并给模块文件提供专属的诊断和快速修复。`GoDialect` 是一个抽象 `Language`，携带关键字集合和几个特性开关，因此一个词法分析器、一个高亮器、一个括号匹配器即可服务全部三种语言，每种语言只需一个两行的子类。

**`lexer/`：`GoLexer`。**
平台只提供词法分析器*框架*，从不提供针对具体语言的词法分析器；PyCharm 中没有任何组件能对 Go 代码做词法切分。另一种方案是完全跳过 `Language`，让 TextMate bundle 为 `*.go` 着色，但那样就无法在 `plugin.xml` 中把代码折叠、签名帮助和结构视图绑定到某种语言，注释和括号行为也会取决于用户的 TextMate bundle。因此这里实现了一个约 200 行的扫描器，只产出 token，不含语法和语义。它被刻意设计为可在任意 token 边界重新开始，因此其状态始终为 0。

**`psi/`：token 类型和 `GoParserDefinitionBase`。**
如果某种语言没有 `ParserDefinition`，平台就不会为其构建 PSI，因此 `ParserDefinition` 是必需的，而*语法*不是。该解析器生成一棵扁平的 token 树。这足以让平台知道哪些叶子是注释和字符串（用于折叠、拼写检查、单词选择），也足以让 LSP4IJ 有一个可用的 `PsiFile`，同时无需重复实现 gopls 已经提供的类型检查器。

**`highlight/`：颜色。**
词法分析器本身不会着色；平台会针对每种 token 类型向 `SyntaxHighlighter` 查询颜色。所有颜色键都继承自 `DefaultLanguageHighlighterColors`，因此 Go 代码在各种主题下都能正确显示；`ColorSettingsPage` 则允许用户覆盖其中任意颜色。gopls 的语义 token 由 LSP4IJ 叠加在这一层之上。

**`editor/`：注释器、括号匹配器、引号处理器。**
有三件事平台无法自行推断：`//` 是行注释（以及 `go.mod` 没有块注释）、`{}` 是结构性的成对括号、Go 字符串内部的引号不该自动配对。这些功能虽小，但一旦缺失，敲下第一个键时就会察觉。

**`lsp/`：真正的 Go 智能能力。**
`GoplsServerFactory` 向 LSP4IJ 注册服务器；`GoplsConnectionProvider` 负责启动进程，并在*启动时*解析可执行文件，因此 IDE 运行期间安装 gopls 也能生效；`GoplsLanguageClient` 用用户设置回应 gopls 的 `workspace/configuration` 请求；`GoToolchain` 像终端那样查找 `go`/`gopls`，并修补子进程的 `PATH`（从快捷方式启动的 IDE 往往没有 shell 的 `PATH`，而 gopls 会频繁调用 `go`）；`GoplsInstaller` 在后台执行 `go install …/gopls@latest`；`GoStartupActivity` 把缺失的工具链变成显眼、可操作的通知，而不是毫无提示。

**`run/`：启动 go 命令。**
`ConfigurationType`、`RunConfiguration` 和 `RunLineMarkerContributor` 都是平台的核心扩展点，因此运行配置无需依赖官方 Go 插件。为行号槽识别 `func main()` 和 `TestXxx` 时，只需判断前一个有意义的 token 是否为 `func`，这让“扁平 PSI”的路线始终保持成立；参见 [docs/run-configurations.zh-CN.md](docs/run-configurations.zh-CN.md)。

**`settings/` 和 `actions/`：无需 YAML 的控制。**
与“安装 LSP4IJ 并自行配置”相比，本插件的全部意义就在于无需任何手动配置。设置面板用于覆盖自动发现无法处理的场景：非标准的安装位置、额外的 gopls 参数、`staticcheck`/`gofumpt`/inlay hints，以及为不值得单独设复选框的 gopls 选项提供的原始 JSON 逃生通道。应用设置时会重启服务器，让变更立即生效。

## 文档

| 文档 | 内容 |
| --- | --- |
| [docs/architecture.zh-CN.md](docs/architecture.zh-CN.md) | 各部分如何协同工作，以及打开 `.go` 文件时会发生什么 |
| [docs/languages-and-file-types.zh-CN.md](docs/languages-and-file-types.zh-CN.md) | `GoDialect`、三种语言、文件类型注册 |
| [docs/lexer.zh-CN.md](docs/lexer.zh-CN.md) | token 扫描器、存在的原因以及如何扩展 |
| [docs/parser.zh-CN.md](docs/parser.zh-CN.md) | 扁平的 `ParserDefinition` 与 PSI，以及为何没有语法 |
| [docs/highlighting.zh-CN.md](docs/highlighting.zh-CN.md) | 颜色键、高亮器、颜色设置页 |
| [docs/editor-support.zh-CN.md](docs/editor-support.zh-CN.md) | 注释器、括号匹配器、引号处理器 |
| [docs/lsp-integration.zh-CN.md](docs/lsp-integration.zh-CN.md) | LSP4IJ 接线、gopls 进程、`workspace/configuration` |
| [docs/toolchain.zh-CN.md](docs/toolchain.zh-CN.md) | 如何发现并安装 `go` 和 `gopls` |
| [docs/navigation.zh-CN.md](docs/navigation.zh-CN.md) | 转到定义、在声明上按 Ctrl+B、用法弹窗 |
| [docs/run-configurations.zh-CN.md](docs/run-configurations.zh-CN.md) | Go 运行配置类型与行号槽图标 |
| [docs/settings.zh-CN.md](docs/settings.zh-CN.md) | 持久化状态、设置面板，以及写入 LSP4IJ 的内容 |
| [docs/build-and-run.zh-CN.md](docs/build-and-run.zh-CN.md) | 构建、运行沙盒、安装到真实 IDE |
| [docs/troubleshooting.zh-CN.md](docs/troubleshooting.zh-CN.md) | 已知陷阱，包括土耳其语区域设置导致的构建失败 |

## 构建命令

```bash
./gradlew buildPlugin     # -> build/distributions/multi-language-<version>.zip
./gradlew runIde          # launches the IDE from gradle.properties with the plugin loaded
./gradlew test            # lexer tests
./gradlew verifyPlugin    # JetBrains plugin verifier (downloads IDEs)
```

构建**必须使用 JDK 21**。`build.gradle.kts` 固定了 `jvmToolchain(21)`，以保证插件能在其兼容范围内最旧的 IDE 上继续运行。较新的 JetBrains 运行时会捆绑 JBR 25，导致工具链解析失败。这台机器上 `PATH` 中没有任何可用的 JDK，因此请把 `JAVA_HOME` 指向真正是 21 的运行环境并加以确认：

```bash
export JAVA_HOME="/c/Program Files/JetBrains/WebStorm 2025.3.2/jbr"   # JBR 21
"$JAVA_HOME/bin/java" -version                                        # must print 21.x
```

## 约定

- 仅使用 Kotlin，4 空格缩进，公共 API 显式标注类型。
- 所有扩展点都注册在 `plugin.xml` 中；没有以编程方式注册的内容。
- 语言特有的行为通过 `GoDialect` 参数化，而不是为每种语言各复制一份。为 `go.mod`/`go.work` 添加行为时，请扩展共享基类并注册一个薄子类，就像 `GoModBraceMatcher` 那样。
- 即使完全没有安装 Go，插件也必须能正常工作：每次工具链查找都返回 `null` 而不是抛出异常，并且只提醒用户一次，同时给出修复操作。
- LSP4IJ 的类来自 `build.gradle.kts` 中声明的插件依赖。绝不要自行打包 LSP4J。LSP4IJ 拥有其类加载器，重复的副本会导致 `ClassCastException`。
- 构建 JVM 的区域设置已在 `gradle.properties` 中固定为 `en`/`US`；为何在此处不可省略，请参见 [docs/troubleshooting.zh-CN.md](docs/troubleshooting.zh-CN.md)。
