# Settings

English | [简体中文](settings.zh-CN.md)

**Files:** `settings/GoSettings.kt`, `settings/GoConfigurable.kt`, `actions/GoActions.kt`

## Storage

`GoSettings` is an application-level `@Service` implementing
`PersistentStateComponent<GoSettings>`, stored in `go-language-helper.xml` in the IDE config
directory. It is application-level rather than project-level because the things it holds,
where `gopls` lives and how it should behave, are properties of the machine, not of one
project. A project-level override could be added later without moving the storage.

The pattern used (`getState()` returns `this`, `loadState` copies with
`XmlSerializerUtil.copyBean`) keeps the settings object a plain bag of `var`s, which is what
the Kotlin UI DSL binds to.

| Setting | Default | Effect |
| --- | --- | --- |
| `enabled` | `true` | Master switch, read by `LanguageServerEnablementSupport` |
| `goplsPath` | empty | Explicit gopls path; empty means auto-discovery |
| `goPath` | empty | Explicit go path; empty means auto-discovery |
| `goplsArguments` | empty | Extra CLI arguments, parsed with `ParametersListUtil` |
| `completeUnimported` | `true` | Completion proposes symbols from unimported packages |
| `usePlaceholders` | `true` | Completion fills in function arguments |
| `staticcheck` | `false` | Extra staticcheck analyses (slower) |
| `gofumpt` | `false` | Stricter formatting |
| `semanticTokens` | `true` | Server-driven highlighting on top of the lexer |
| `inlayHints` | `true` | Parameter names and inferred types inline |
| `customSettingsJson` | empty | Raw JSON merged over the generated gopls settings |
| `suppressMissingGoplsWarning` | `false` | Set by "Do not show again" and by the editor banner's Dismiss |
| `reportGoplsErrorsInLog` | `true` | Server errors go to the LSP console instead of a balloon each |
| `goplsErrorReportingApplied` | `false` | Bookkeeping, so the line above is pushed into LSP4IJ once |
| `suppressLspServerSuggestions` | `true` | Dismisses LSP4IJ's "install a language server" banner once |

Defaults follow gopls' own defaults where they are sensible, with two deviations:
`staticcheck` and `inlayHints` are off because both cost noticeably more, and a first
impression of "slow" is worse than a first impression of "quiet".

## The panel

`GoConfigurable` is a `BoundSearchableConfigurable` built with the Kotlin UI DSL, registered
under **Settings | Languages & Frameworks | Go** (`parentId="language"`).

It shows the *detected* paths as a live label, which turns the most common support question
("is it even finding my gopls?") into something the user can answer alone, and offers
**Install or Update gopls** and **Re-detect** buttons next to it.

`apply()` drops the discovery cache, refreshes the label and calls `GoplsService.restartAll()`
so a settings change takes effect immediately instead of at the next IDE restart.

The **Advanced** group is a raw JSON text area merged over the generated settings. gopls has
far more options than deserve checkboxes, and this means a user is never blocked waiting for
a plugin release.

## Actions

*Tools | Go* holds two actions, both `DumbAware` so they work while the IDE is indexing:

- **Install or Update gopls**: same path as the notification action.
- **Restart gopls Language Server**: drops caches and restarts; the thing to reach for after
  changing `GOFLAGS`, switching Go versions or installing a new gopls.

## Settings this plugin writes elsewhere

Two of the options above are not read by this plugin at runtime. They are pushed once into
settings that belong to LSP4IJ, because the defaults there are wrong for a server this plugin
already manages.

`suppressLspServerSuggestions` writes `lsp.install.server.notification.disabled` into the
application's `PropertiesComponent`. That is the flag behind the Dismiss link on LSP4IJ's
"*.go files are supported by language servers" banner, which otherwise offers to build a second
gopls from a template and fails on any machine where gopls is not on the `PATH`. See
[troubleshooting.md](troubleshooting.md).

`reportGoplsErrorsInLog` sets LSP4IJ's per-server error reporting to `in_log`. gopls answers with
an error for any file it has no package metadata for, and the standard library's `builtin.go` is
permanently one of those, so navigating into it otherwise raises a balloon per feature request.

Both are applied exactly once and recorded, so a user who changes them afterwards is not
overruled the next time a Go project opens. Both are wrapped so that a future LSP4IJ change
costs a log line rather than the project failing to open.
