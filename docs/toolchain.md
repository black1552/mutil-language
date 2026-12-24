# Toolchain discovery and installation

English | [简体中文](toolchain.zh-CN.md)

**Files:** `lsp/GoToolchain.kt`, `lsp/GoplsInstaller.kt`

## The problem

LSP4IJ can run any language server, but by default *the user* has to tell it where the binary
is, through a server template or a user-defined server form. That is the main thing this
plugin removes: a Go developer should install the plugin and have it work.

Two executables matter: `gopls` (the server) and `go` (used to install or update gopls, and
to answer where tools live).

## Search order

`GoToolchain.find()` tries, in order:

1. **The explicit path from settings**, if set. `~` is expanded. If it is set and wrong, the
   search stops, because an explicit setting that silently falls back would be worse than an error.
2. **`PATH`**, via `PathEnvironmentVariableUtil.findInPath`, with and without the `.exe`
   suffix on Windows.
3. **`GOBIN`**, then every `GOPATH` entry with `/bin` appended, then `~/go/bin`, which is the default
   install location for `go install`.
4. **`go env GOBIN GOPATH`**, i.e. asking the toolchain itself. This spawns a process with a
   5 second timeout, so the result is cached in `cachedGoBinDir` and cleared by
   `dropCaches()` (called from *Re-detect*, from **Apply** in settings, and after an install).
5. **Conventional install directories**: `C:\Program Files\Go\bin`, `/usr/local/go/bin`,
   `/opt/homebrew/bin`, `/usr/local/bin`.

Everything returns `null` rather than throwing. A machine without Go is a normal state for
this plugin, not an error condition.

## Why PATH is patched for the server process

`GoToolchain.environment()` prepends the directory containing `go` to the child process's
`PATH`. gopls shells out to the Go toolchain constantly (`go list`, `go mod`), so a gopls
that cannot find `go` starts and then fails on every request. An IDE launched from a Windows
Start-menu shortcut or a macOS Dock icon frequently has a different `PATH` than the user's
terminal, which is exactly when this bites, and it is hard to diagnose from the symptoms.

## Installing gopls

`GoplsInstaller.install(project)` runs

```
go install golang.org/x/tools/gopls@latest
```

in a background `Task.Backgroundable` with a ten minute cap, working directory set to the
project. It is reachable from three places: the "gopls was not found" notification, the
settings panel, and *Tools | Go | Install or Update gopls*.

Afterwards it drops the discovery cache, re-checks, clears the "do not show again" flag, and
restarts the server, so the editor comes alive without a restart.

If `go` itself is missing the installer refuses immediately and points at
<https://go.dev/dl/>, because installing a Go distribution is the user's job, and guessing at
package managers on their behalf is not something a plugin should do.

Failures report the tail of the process output in the notification. `go install` failures are
usually about proxies, `GOFLAGS` or a too-old Go version, and the message is the only useful
thing to show.
