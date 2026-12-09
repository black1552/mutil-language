# Multi Language

An IntelliJ Platform plugin that adds **Go** and **PHP** support to IntelliJ-based IDEs
that do not already provide it, for example IntelliJ IDEA Community, PyCharm, WebStorm,
RubyMine, CLion, Rider, DataGrip and Android Studio. Plugin id: `io.github.black1552.multilanguage`.

## What it does

Multi Language registers real languages and file types for Go and PHP files inside the IDE
and provides the parts a plugin must own itself: syntax highlighting, comment toggling,
brace matching, quote handling, file icons and the editor colour scheme pages. Everything
that needs to understand code — completion, diagnostics, navigation, rename, formatting —
is delegated to the official language servers over the Language Server Protocol, through
the [LSP4IJ](https://plugins.jetbrains.com/plugin/23257-lsp4ij) plugin:

* **Go** — [gopls](https://pkg.go.dev/golang.org/x/tools/gopls), the official Go language
  server.
* **PHP** — [Intelephense](https://intelephense.com/), a PHP language server and
  refactoring tool.

This keeps the plugin small and the answers correct: the language server is the source of
truth, and the plugin makes it feel like a native part of the IDE.

## Languages

### Go via gopls

`*.go`, `go.mod` and `go.work` files get their own languages, lexers, syntax highlighting,
colour settings pages, commenters, brace matchers and quote handlers. A Go toolchain is
discovered automatically, and if `gopls` is missing the plugin offers to install it for
you. The Go module cache and `$GOROOT/src` are published to the Project view as External
Libraries, and debugging runs through Delve over the Debug Adapter Protocol.

### PHP via Intelephense

PHP files (`.php` and `.phtml`) get their own language, syntax highlighting, colour
settings page, commenter and brace matcher. Completion, diagnostics, navigation and
formatting come from [Intelephense](https://intelephense.com/), which the plugin
discovers (on the `PATH` and in Composer's global binary directory) and starts for you.
Composer dependencies under `vendor/` are attached as External Libraries so that
third-party classes appear in navigation and completion.

## Features

* **Syntax highlighting** for Go, `go.mod`, `go.work` and PHP, with colour scheme pages,
  user-overridable colours, comment toggling, brace matching and quote handling.
* **Completion**, including symbols from packages that have not been imported yet.
* **Diagnostics** as you type, with quick fixes.
* **Hover** documentation and inlay hints.
* **Navigation**: go to definition and type definition, find usages, structure view.
* **References** across the project, and **rename** with language-server correctness.
* **Formatting and import organisation** via the language servers (`gofmt`/`gopls` for Go,
  Intelephense's formatter for PHP), with format-on-save support.
* **Code Style settings** for Go and PHP under **Settings | Editor | Code Style** with
  tabs/spaces, indent and continuation indent plus the standard spacing, wrapping and
  blank-line options, and a preview. The configuration drives **Reformat Code**: Go is
  formatted with `gofmt` when tabs are selected, and PHP (or space-based Go) uses a
  brace-aware re-indenter that respects the configured indentation.
* **Call hierarchy** and type hierarchy for Go.
* **Run and test configurations** for Go (`go run`, `go build`, `go test`, `go vet`), with
  gutter icons next to `func main()`, tests, benchmarks, fuzz targets and examples.
* **Debugging for Go** through **Delve DAP**: the plugin registers a `dlv dap` debug
  adapter and creates ready-to-run debug configurations; breakpoints, stepping, variables
  and the call stack work in the IDE's own debugger UI.
* **External Libraries** for the Go module cache (`go list -m -json all`), the vendor
  directory in vendor builds, and Composer `vendor/` directories, so dependencies are
  visible in the Project view. Go dependencies are published as one library per module,
  named exactly as in `go.mod` - e.g. `github.com/gogf/gf/v2@v2.10.5`.
* **Rainbow Brackets Lite integration**: when Rainbow Brackets Lite is installed, the
  brackets in Go and PHP files are coloured with the same nesting-based rainbow
  scheme as in Java/Kotlin. The plugin contributes the bracket pairs through Rainbow's
  optional extension point and produces a bracket-nested PSI tree for these languages;
  without Rainbow installed nothing changes.
* **Custom file icons** for Go and PHP files that read clearly at 16 × 16 and 40 × 40.
* **Automatic language detection**: files are mapped to the right language by extension
  and file name, and language servers start on demand — no manual server setup, template
  configuration or file-pattern editing is required in the normal case.

## Requirements

* **Go**: a Go toolchain (from [go.dev/dl](https://go.dev/dl/)) and the
  [gopls](https://pkg.go.dev/golang.org/x/tools/gopls) language server. `gopls` can be
  installed from the plugin's notification when it is missing. Debugging additionally
  needs [Delve](https://github.com/go-delve/delve) (`dlv`) on the `PATH`.
* **PHP**: a local PHP runtime (8.1 or newer) and the
  [Intelephense](https://intelephense.com/) language server
  (`npm install -g intelephense`); phpactor is also supported on macOS/Linux. Optional: Composer, for External
  Libraries support.
* **LSP4IJ** (from the JetBrains Marketplace). Installing Multi Language from the
  Marketplace pulls it in automatically.
* Any IntelliJ-based IDE from build 251 (2025.1) onwards.

## Known limitations

* **No full PSI and no type system.** The plugin builds a lightweight, flat syntax tree and
  deliberately does not implement a Go or PHP compiler front end. Anything that requires
  understanding what an identifier means is answered by the language server over LSP.
* **No GoLand-level refactoring.** Restructuring refactorings, deep inspections, code
  generation, coverage and profiling UIs, and framework-specific support are absent; only
  language-server capabilities such as rename are available.
* **Language-server dependent.** Without a working `gopls` or PHP language server, the syntax
  features, file icons and run configurations still work, but completion, diagnostics,
  navigation and other semantic features degrade or stop. Some features also depend on the
  language server version that is installed.
* Debugging for Go is driven by the LSP4IJ DAP client, not by a native Go debugger
  implementation, so GoLand-specific debug panes, goroutine views and profiler integration
  are not available; PHP debugging support is not provided.
* Not a replacement for the IDEs' bundled support: where the IDE already ships official
  support for a language (GoLand for Go; PhpStorm and PyCharm Professional for PHP), the
  bundled support claims the same file types, so Multi Language is for the IDEs and
  editions where that support is missing.

## Licence

Apache-2.0. The code is based on the Apache-2.0 licensed
the upstream Apache-2.0 licensed "Go Language Helper" project (attribution, not part of this package namespace); see the LICENSE file. See the
`LICENSE` file in the project root for the full text. gopls, Go, PHP, Intelephense, phpactor and Delve
are separate projects with their own licences and are not redistributed with this plugin.

* The Go gopher in `icons/go.svg` is the Go gopher by Renée French,
  licensed under the Creative Commons Attribution 3.0 License; source:
  <https://golang.google.cn/images/favicon-gopher.svg>.
