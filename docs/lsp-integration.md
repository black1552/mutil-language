# LSP integration

English | [简体中文](lsp-integration.zh-CN.md)

**Files:** `lsp/GoplsServer.kt`, `lsp/GoStartupActivity.kt`, plus the
`com.redhat.devtools.lsp4ij` extensions in `plugin.xml`

This is where the plugin earns its keep. Everything semantic, meaning completion, diagnostics,
hover, go to definition, find usages, rename, formatting, folding, signature help, structure
view, inlay hints and semantic colouring, comes from `gopls`, and this package is the glue.

## Registration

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

`languageId` is what goes into `textDocument/didOpen`. gopls branches on it, which is why the
plugin has three languages rather than one.

Three features do **not** flow automatically and must be bound to the language explicitly.
LSP4IJ documents this, and `plugin.xml` does it:

| Extension point | LSP4IJ class | LSP request |
| --- | --- | --- |
| `lang.foldingBuilder` | `LSPFoldingRangeBuilder` | `textDocument/foldingRange` |
| `codeInsight.parameterInfo` | `LSPParameterInfoHandler` | `textDocument/signatureHelp` |
| `lang.psiStructureViewFactory` | `LSPDocumentSymbolStructureViewFactory` | `textDocument/documentSymbol` |

## GoplsServerFactory

Implements `LanguageServerFactory` (what to start) and `LanguageServerEnablementSupport`
(whether it should run at all, read from `GoSettings.enabled`). The enablement hook is what
lets the **Enable the gopls language server** checkbox, and LSP4IJ's own server list, agree
with each other instead of fighting.

## GoplsConnectionProvider

Extends LSP4IJ's `OSProcessStreamConnectionProvider`, which wraps IntelliJ's
`OSProcessHandler`, which gives process-state tracking and routes the server's stderr into
the **LSP console** log tab, which is the first place to look when something misbehaves.

The important design decision is in `start()`: the gopls executable is resolved **at start
time, not at registration time**. Installing gopls while the IDE is running is therefore
enough. No restart is needed, just reopen the file or run *Tools | Go | Restart gopls Language
Server*.

When nothing is found it posts the "gopls was not found" notification (with an **Install
gopls** action) and throws `CannotStartProcessException` with a message that names the exact
`go install` command. A silent failure here would look like "the plugin does not work".

The command line is rooted at the project directory, so gopls resolves the right module, and
the Go toolchain directory is prepended to `PATH` (see [toolchain.md](toolchain.md)) because
an IDE launched from a desktop shortcut often does not inherit the user's shell `PATH`.

## GoplsLanguageClient and configuration

gopls does not take its settings on the command line; it *asks* the client for them with
`workspace/configuration`, section `gopls`. LSP4IJ answers that from
`LanguageClientImpl.createSettings()`, which `GoplsLanguageClient` overrides:

```json
{ "gopls": { "usePlaceholders": true, "staticcheck": false, "gofumpt": false,
             "completeUnimported": true, "semanticTokens": true, "hints": { ... } } }
```

`GoplsConfiguration.build()` produces that from `GoSettings`, then merges the user's raw JSON
over the top so anything gopls supports can be set without a plugin release.

`handleServerStatusChanged` fires `triggerChangeConfiguration()` once the server reports
`started`, so settings are pushed on startup as well as on change.

## Lifecycle

`GoplsService` wraps LSP4IJ's `LanguageServerManager`:

- `restart(project)` stops with `StopOptions().setWillDisable(false)`, because a plain `stop()`
  would also *disable* the server, which is not what "restart" means, then starts again.
- `restartAll()` is used after the settings dialog is applied, since settings are
  application-wide while servers are per project.

## GoStartupActivity

A `ProjectActivity` that, on opening a project that looks like a Go project (a shallow scan
for `go.mod`, `go.work` or a `.go` file), checks for gopls and notifies once if it is
missing. Without it the first experience of a missing toolchain would be "completion silently
does nothing". The scan stays deliberately shallow because it runs on every project open.

## Debugging

Use **View | Tool Windows | LSP Consoles** (LSP4IJ). It shows the server's state, its stderr,
and, if `-rpc.trace` is added to the extra arguments in settings, the full LSP traffic.
