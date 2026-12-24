# LSP 集成

[English](lsp-integration.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

**文件：** `lsp/GoplsServer.kt`、`lsp/GoStartupActivity.kt`，以及 `plugin.xml` 中的 `com.redhat.devtools.lsp4ij` 扩展

这里是插件真正体现价值的地方。所有语义功能——补全、诊断、悬停提示、转到定义、查找用法、重命名、格式化、折叠、签名帮助、结构视图、inlay hints 和语义着色——都来自 `gopls`，而这个包就是粘合剂。

## 注册

```xml
<extensions defaultExtensionNs="com.redhat.devtools.lsp4ij">
    <server id="gopls" name="gopls"
            factoryClass="io.github.black1552.golang.lsp.GoplsServerFactory">
        <description><![CDATA[ shown in the LSP console and settings ]]></description>
    </server>
    <languageMapping language="Go"      serverId="gopls" languageId="go"/>
    <languageMapping language="go.mod"  serverId="gopls" languageId="go.mod"/>
    <languageMapping language="go.work" serverId="gopls" languageId="go.work"/>
</extensions>
```

`languageId` 是写入 `textDocument/didOpen` 的值。gopls 会根据它走不同分支，这就是插件有三种语言而不是一种的原因。

有三项功能**不会**自动生效，必须显式绑定到语言。LSP4IJ 的文档中有说明，`plugin.xml` 里也照做了：

| 扩展点 | LSP4IJ 类 | LSP 请求 |
| --- | --- | --- |
| `lang.foldingBuilder` | `LSPFoldingRangeBuilder` | `textDocument/foldingRange` |
| `codeInsight.parameterInfo` | `LSPParameterInfoHandler` | `textDocument/signatureHelp` |
| `lang.psiStructureViewFactory` | `LSPDocumentSymbolStructureViewFactory` | `textDocument/documentSymbol` |

## GoplsServerFactory

它实现 `LanguageServerFactory`（启动什么）和 `LanguageServerEnablementSupport`（究竟是否应该运行，读取自 `GoSettings.enabled`）。启用钩子正是让 **Enable the gopls language server** 复选框与 LSP4IJ 自己的服务器列表彼此一致而不是互相打架的原因。

## GoplsConnectionProvider

它继承 LSP4IJ 的 `OSProcessStreamConnectionProvider`，后者封装了 IntelliJ 的 `OSProcessHandler`，从而提供进程状态跟踪，并把服务器的 stderr 路由到 **LSP console** 日志标签页——出问题时，那里是第一个该看的地方。

重要的设计决策在 `start()` 中：gopls 可执行文件是在**启动时而非注册时**解析的。因此，在 IDE 运行期间安装 gopls 就足够了。无需重启，只需重新打开文件，或运行 *Tools | Go | Restart gopls Language Server*。

当什么也没找到时，它会发布 “gopls was not found” 通知（带有 **Install gopls** 操作），并抛出 `CannotStartProcessException`，其消息中写明确切的 `go install` 命令。这里的静默失败看起来就像是“插件不工作”。

命令行以项目目录为工作根目录，好让 gopls 解析到正确的模块；同时会把 Go 工具链目录前置到 `PATH`（见 [toolchain.zh-CN.md](toolchain.zh-CN.md)），因为从桌面快捷方式启动的 IDE 往往不会继承用户 shell 的 `PATH`。

## GoplsLanguageClient 与配置

gopls 不从命令行获取设置；它通过 `workspace/configuration` 的 `gopls` 段向客户端*询问*设置。LSP4IJ 由 `LanguageClientImpl.createSettings()` 应答，而 `GoplsLanguageClient` 覆盖了这个方法：

```json
{ "gopls": { "usePlaceholders": true, "staticcheck": false, "gofumpt": false,
             "completeUnimported": true, "semanticTokens": true, "hints": { ... } } }
```

`GoplsConfiguration.build()` 根据 `GoSettings` 生成上述配置，然后把用户的原始 JSON 合并覆盖上去，这样 gopls 支持的任何选项都可以无需等待插件发版就能设置。

服务器上报 `started` 后，`handleServerStatusChanged` 会触发 `triggerChangeConfiguration()`，因此设置不仅在变更时推送，在启动时也会推送。

## 生命周期

`GoplsService` 封装了 LSP4IJ 的 `LanguageServerManager`：

- `restart(project)` 使用 `StopOptions().setWillDisable(false)` 停止，因为普通的 `stop()` 还会*禁用*服务器，而这不是“重启”的含义，随后再重新启动。
- 设置对话框应用后会调用 `restartAll()`，因为设置是应用级的，而服务器是按项目划分的。

## GoStartupActivity

它是在打开看起来像 Go 项目（浅层扫描 `go.mod`、`go.work` 或 `.go` 文件）时运行的一个 `ProjectActivity`：检查 gopls 是否存在，若缺失则通知一次。没有它，工具链缺失的初次体验会是“补全毫无反应”。扫描刻意保持浅层，因为它每次打开项目都会运行。

## 调试

使用 **View | Tool Windows | LSP Consoles**（LSP4IJ）。它会显示服务器的状态和 stderr；如果在设置的额外参数中加入 `-rpc.trace`，还会显示完整的 LSP 通信内容。
