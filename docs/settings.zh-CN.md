# 设置

[English](settings.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

**文件：** `settings/GoSettings.kt`、`settings/GoConfigurable.kt`、`actions/GoActions.kt`

## 存储

`GoSettings` 是一个应用级 `@Service`，实现 `PersistentStateComponent<GoSettings>`，存储在 IDE 配置目录下的 `go-language-helper.xml` 中。它之所以是应用级而非项目级，是因为它保存的内容——`gopls` 位于何处以及应如何表现——是机器的属性，而不是某个项目的属性。将来可以在不迁移存储位置的情况下增加项目级覆盖。

所采用的模式（`getState()` 返回 `this`，`loadState` 用 `XmlSerializerUtil.copyBean` 复制）让设置对象保持为一袋普通的 `var`，而 Kotlin UI DSL 绑定的正是这种对象。

| 设置 | 默认值 | 作用 |
| --- | --- | --- |
| `enabled` | `true` | 总开关，由 `LanguageServerEnablementSupport` 读取 |
| `goplsPath` | 空 | 显式指定 gopls 路径；为空表示自动发现 |
| `goPath` | 空 | 显式指定 go 路径；为空表示自动发现 |
| `goplsArguments` | 空 | 额外的 CLI 参数，由 `ParametersListUtil` 解析 |
| `completeUnimported` | `true` | 补全时会提示来自未导入包的符号 |
| `usePlaceholders` | `true` | 补全时填入函数参数 |
| `staticcheck` | `false` | 额外的 staticcheck 分析（更慢） |
| `gofumpt` | `false` | 更严格的格式化 |
| `semanticTokens` | `true` | 在词法高亮之上叠加由服务器驱动的高亮 |
| `inlayHints` | `true` | 内联显示参数名与推断类型 |
| `customSettingsJson` | 空 | 合并覆盖到生成的 gopls 设置之上的原始 JSON |
| `suppressMissingGoplsWarning` | `false` | 由 “Do not show again” 和编辑器横幅中的 Dismiss 设置 |
| `reportGoplsErrorsInLog` | `true` | 服务器错误写入 LSP 控制台，而不是每次弹出气泡 |
| `goplsErrorReportingApplied` | `false` | 记录性标记，确保上面那一行只被推送到 LSP4IJ 一次 |
| `suppressLspServerSuggestions` | `true` | 一次性关闭 LSP4IJ 的 “install a language server” 横幅 |

在合理之处，默认值遵循 gopls 自身的默认值，但有两处偏差：`staticcheck` 和 `inlayHints` 默认关闭，因为两者都会带来明显的额外开销，而“慢”的第一印象比“安静”的第一印象更糟。

## 面板

`GoConfigurable` 是用 Kotlin UI DSL 构建的 `BoundSearchableConfigurable`，注册在 **Settings | Languages & Frameworks | Go** 下（`parentId="language"`）。

它用一个实时标签显示*检测到的*路径，从而把最常见的支持问题（“它到底有没有找到我的 gopls？”）变成用户可以自行回答的问题，并在旁边提供 **Install or Update gopls** 和 **Re-detect** 按钮。

`apply()` 会清空发现缓存、刷新标签并调用 `GoplsService.restartAll()`，让设置变更立即生效，而不必等到下次重启 IDE。

**Advanced** 分组是一个原始 JSON 文本区域，会合并覆盖到生成的设置之上。gopls 的选项多到不值得都做成复选框，有了它，用户永远不会因为等待插件发版而被卡住。

## 操作

*Tools | Go* 下有两个操作，都是 `DumbAware`，因此在 IDE 建立索引期间也能工作：

- **Install or Update gopls**：与通知中的操作走同一路径。
- **Restart gopls Language Server**：清空缓存并重启；在修改 `GOFLAGS`、切换 Go 版本或安装新的 gopls 之后，就该用它。

## 插件写入其他位置的设置

上面的选项中有两个并不会在运行时被本插件读取。它们会被一次性推送到属于 LSP4IJ 的设置中，因为那里的默认值对于本插件已经管理的服务器来说是不对的。

`suppressLspServerSuggestions` 会把 `lsp.install.server.notification.disabled` 写入应用的 `PropertiesComponent`。它就是 LSP4IJ 的 “*.go files are supported by language servers” 横幅上 Dismiss 链接背后的标志；否则该横幅会提出根据模板再构建一个 gopls，并在任何 gopls 不在 `PATH` 上的机器上失败。见 [troubleshooting.zh-CN.md](troubleshooting.zh-CN.md)。

`reportGoplsErrorsInLog` 把 LSP4IJ 的按服务器错误报告设置为 `in_log`。gopls 会对任何没有包元数据的文件返回错误，而标准库的 `builtin.go` 永远属于此类，因此若不这样设置，每次导航进去都会为每个功能请求弹出一个气泡。

两者都只应用一次并记录下来，因此用户之后修改它们，不会在下次打开 Go 项目时被覆盖回去。两者都做了包裹处理，这样将来 LSP4IJ 发生变化时，代价只是一条日志，而不是项目无法打开。
