# 架构

[English](architecture.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

## 分工

插件分为两半，彼此几乎不直接打交道。

**前半部分：IDE 一侧。**平台需要知道 `.go` 文件不是纯文本：它属于哪个 `Language`、如何切分成 token、用什么颜色绘制、注释长什么样、哪些括号成对。这对应 `lang`、`lexer`、`psi`、`highlight` 和 `editor` 包。这一半完全是语法层面的：从不解析符号，也不报告错误。

**后半部分：语言服务器一侧。**所有语义能力都来自 `gopls`——一个由插件启动、并通过 **LSP4IJ** 插件经 LSP 与之通信的进程。这对应 `lsp`、`settings` 和 `actions` 包。

两者之间的接缝是 `plugin.xml` 中的一行：

```xml
<languageMapping language="Go" serverId="gopls" languageId="go"/>
```

LSP4IJ 读取这一行后便知道：当打开一个 `Language` 为 `Go` 的文件时，启动以 `gopls` 为 id 注册的服务器，并向它发送 `languageId: "go"` 的 `textDocument/didOpen`。

## 用户打开 main.go 时会发生什么

1. 平台将 `go` 扩展名匹配到 `GoFileType`，其中携带 `GoLanguage`。
2. 针对该语言查找 `GoParserDefinition`；其词法分析器对文件做 token 化，解析器生成单个扁平的 PSI 节点。此时文件成为一个 `GoPsiFile`。
3. `GoSyntaxHighlighterFactory` 提供 `GoSyntaxHighlighter`，它再次运行同一个词法分析器，并为关键字、字符串、数字和注释着色。
4. LSP4IJ 发现有文件映射到 `gopls` 服务器，于是向 `GoplsServerFactory` 请求连接提供者。
5. `GoplsConnectionProvider.start()` 会*在那一刻*解析 `gopls` 可执行文件（参见 [toolchain.zh-CN.md](toolchain.zh-CN.md)），构建以项目目录为根的命令行并启动进程。如果找不到可执行文件，它会抛出 `CannotStartProcessException`，并发布一条带有 **Install gopls** 操作的通知。
6. gopls 完成初始化，并通过 `workspace/configuration` 请求配置。`GoplsLanguageClient.createSettings()` 会用根据插件设置构建的 JSON 作答。
7. 此后，诊断、补全、悬停提示、折叠等功能便经由 LSP4IJ 流入常规的 IDE 界面。

## 依赖方向

```
actions ──► lsp ──► settings
              │
lang ◄────────┘ (only for file/type lookups; lsp does not import psi or highlight)
psi ──► lang, lexer
highlight ──► lang, lexer
editor ──► lang
```

`lang` 是唯一一个其他所有包都可以依赖的包。`lsp` 对 token 一无所知，`lexer` 对 gopls 也一无所知。保持这种分离，才能在不触碰另一半的情况下改动其中一半。

## 为何通过 LSP4IJ 而不是直接与 LSP 通信

自己编写 LSP 客户端，意味着要重新实现文档同步、补全排序、诊断生命周期、代码操作、语义 token 以及其他十几种到 IntelliJ API 的适配。LSP4IJ 已经完成了所有这些，由 Red Hat 维护，也是 JetBrains 自己为免费 IDE 推荐的路线。代价是一个硬依赖：

```xml
<depends>com.redhat.devtools.lsp4ij</depends>
```

除非已安装 LSP4IJ，否则插件不会加载。这是有意为之：没有它，就完全没有 Go 智能能力，只剩颜色。
