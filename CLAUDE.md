# Multi Language

English | [简体中文](CLAUDE.zh-CN.md)

> **Note:** This guide describes the plugin's early Go-only architecture (originally
> "Go Language Helper"). It has not yet been updated for PHP, Python, Lua,
> JavaScript/TypeScript and Vue support added in 0.3.0; see [README.md](README.md) and
> [docs/DETAIL.md](docs/DETAIL.md) for the current feature set.

An IntelliJ Platform plugin that adds Go support to IDEs that do not ship it, primarily
**PyCharm**, but it works in any IntelliJ-based IDE.

The plugin is deliberately thin. It does **not** implement a Go compiler front end. It:

1. Teaches the IDE that `.go`, `go.mod` and `go.work` are real languages (file type, lexer,
   colours, comments, braces).
2. Starts and manages the official **gopls** language server through the **LSP4IJ** plugin,
   which supplies completion, diagnostics, hover, navigation, rename, formatting, folding,
   signature help and the structure view.
3. Finds the Go toolchain automatically and offers to install `gopls` when it is missing, so
   the user never has to fill in an LSP4IJ server template by hand.

The guiding split: **syntax is the plugin's job, semantics are gopls' job.** Anything that
requires knowing what an identifier *means* is asked over LSP.

## Layout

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

## Why each part exists

**`lang/`: `GoDialect`, the three languages, the file types.**
The platform keys almost everything off a `Language`, so `.go` has to become one; otherwise
it is plain text. Three languages rather than one because gopls branches on the LSP
`languageId` (`go`, `go.mod`, `go.work`) and gives module files their own diagnostics and
quick fixes. `GoDialect` is an abstract `Language` that carries the keyword sets and a couple
of feature flags, so one lexer, one highlighter, one brace matcher serve all three and each
language only needs a two-line subclass.

**`lexer/`: `GoLexer`.**
The platform ships the lexer *framework*, never a lexer for a specific language; PyCharm has
nothing that can tokenise Go. The alternative was to skip the `Language` entirely and let a
TextMate bundle colour `*.go`, but then folding, signature help and the structure view could
not be bound to a language in `plugin.xml`, and comment/brace behaviour would depend on the
user's TextMate bundles. So there is a ~200 line scanner producing tokens only, with no grammar and
no semantics. Deliberately restartable at any token boundary, which is why its state is
always 0.

**`psi/`: token types and `GoParserDefinitionBase`.**
The platform refuses to build PSI for a language with no `ParserDefinition`, so one is
mandatory; a *grammar* is not. The parser produces a flat tree of tokens. That is enough for
the platform to know which leaves are comments and strings (folding, spellcheck, word
selection) and enough for LSP4IJ to have a `PsiFile` to work with, without duplicating the
type checker that gopls already is.

**`highlight/`: colours.**
A lexer paints nothing by itself; the platform asks a `SyntaxHighlighter` per token type.
Every key inherits from `DefaultLanguageHighlighterColors` so Go looks correct in every
theme, and a `ColorSettingsPage` lets the user override any of them. gopls' semantic tokens
are layered on top of this by LSP4IJ.

**`editor/`: commenter, brace matcher, quote handler.**
Three things the platform cannot infer: that `//` is a line comment (and that `go.mod` has no
block comments), that `{}` is the structural brace pair, and that quotes inside a Go string
should not be auto-paired. Small, but their absence is felt on the first keystroke.

**`lsp/`: the actual Go intelligence.**
`GoplsServerFactory` registers the server with LSP4IJ; `GoplsConnectionProvider` starts the
process, resolving the executable *at start time*, so installing gopls while the IDE runs is
enough; `GoplsLanguageClient` answers gopls' `workspace/configuration` request with the
user's settings; `GoToolchain` finds `go`/`gopls` the way a terminal would and patches the
child process `PATH` (an IDE started from a shortcut rarely has the shell's `PATH`, and gopls
shells out to `go` constantly); `GoplsInstaller` runs `go install …/gopls@latest` in the
background; `GoStartupActivity` makes a missing toolchain a visible, actionable notification
instead of silence.

**`run/`: starting the go command.**
`ConfigurationType`, `RunConfiguration` and `RunLineMarkerContributor` are core platform
extension points, so run configurations need nothing from the official Go plugin. Recognising
`func main()` and `TestXxx` for the gutter is done by asking whether the previous meaningful
token is `func`, which keeps the flat-PSI bet intact; see
[docs/run-configurations.md](docs/run-configurations.md).

**`settings/` and `actions/`: control without YAML.**
The whole point of the plugin over "install LSP4IJ and configure it yourself" is that nothing
must be configured by hand. The settings panel exists for the cases discovery cannot cover:
an unusual install location, extra gopls flags, `staticcheck`/`gofumpt`/inlay hints, and a raw
JSON escape hatch for any gopls option that does not deserve a checkbox. Applying settings
restarts the server so changes land immediately.

## Documentation

| Document | Covers |
| --- | --- |
| [docs/architecture.md](docs/architecture.md) | How the pieces fit together and what happens when a `.go` file is opened |
| [docs/languages-and-file-types.md](docs/languages-and-file-types.md) | `GoDialect`, the three languages, file type registration |
| [docs/lexer.md](docs/lexer.md) | The token scanner, why it exists, how to extend it |
| [docs/parser.md](docs/parser.md) | The flat `ParserDefinition` and PSI, and why there is no grammar |
| [docs/highlighting.md](docs/highlighting.md) | Colour keys, the highlighter, the colour settings page |
| [docs/editor-support.md](docs/editor-support.md) | Commenter, brace matcher, quote handler |
| [docs/lsp-integration.md](docs/lsp-integration.md) | LSP4IJ wiring, the gopls process, `workspace/configuration` |
| [docs/toolchain.md](docs/toolchain.md) | How `go` and `gopls` are discovered and installed |
| [docs/navigation.md](docs/navigation.md) | Go to definition, Ctrl+B on a declaration, the usages popup |
| [docs/run-configurations.md](docs/run-configurations.md) | The Go run configuration type and the gutter icons |
| [docs/settings.md](docs/settings.md) | Persisted state, the Settings panel, and what is written into LSP4IJ |
| [docs/build-and-run.md](docs/build-and-run.md) | Building, running the sandbox, installing into a real IDE |
| [docs/troubleshooting.md](docs/troubleshooting.md) | Known traps, including the Turkish-locale build failure |

## Build commands

```bash
./gradlew buildPlugin     # -> build/distributions/multi-language-<version>.zip
./gradlew runIde          # launches the IDE from gradle.properties with the plugin loaded
./gradlew test            # lexer tests
./gradlew verifyPlugin    # JetBrains plugin verifier (downloads IDEs)
```

The build needs **JDK 21 specifically**. `build.gradle.kts` pins `jvmToolchain(21)` so the
plugin keeps running on the oldest IDE in its compatibility range. Newer JetBrains runtimes
bundle JBR 25 and will fail toolchain resolution. On this machine none is on the `PATH`, so
point `JAVA_HOME` at a runtime that really is 21 and check it:

```bash
export JAVA_HOME="/c/Program Files/JetBrains/WebStorm 2025.3.2/jbr"   # JBR 21
"$JAVA_HOME/bin/java" -version                                        # must print 21.x
```

## Conventions

- Kotlin only, 4-space indent, explicit types on public API.
- Every extension point is registered in `plugin.xml`; nothing is registered programmatically.
- Language-specific behaviour is parameterised by `GoDialect` rather than duplicated per
  language. When adding behaviour for `go.mod`/`go.work`, extend the shared base class and
  register a thin subclass, the way `GoModBraceMatcher` does.
- The plugin must keep working when Go is not installed at all: every toolchain lookup
  returns `null` rather than throwing, and the user is told once, with an action to fix it.
- LSP4IJ classes come from the plugin dependency declared in `build.gradle.kts`. Never bundle
  LSP4J yourself. LSP4IJ owns that class loader, and a second copy causes `ClassCastException`.
- Build JVM locale is pinned to `en`/`US` in `gradle.properties`; see
  [docs/troubleshooting.md](docs/troubleshooting.md) for why that is not optional here.
