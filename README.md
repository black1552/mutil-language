# Multi Language

**Multi Language** (`io.github.black1552.multilanguage`) is an IntelliJ Platform plugin that adds **Go**
and **PHP** support to IntelliJ-based IDEs that do not already provide it — for example
IntelliJ IDEA Community, PyCharm, WebStorm, RubyMine, CLion, Rider, DataGrip and
Android Studio.

The full description, requirements and limitations live in [docs/DETAIL.md](docs/DETAIL.md).

## Features at a glance

- Go and PHP syntax highlighting, editor behaviour, colour settings pages and custom file
  icons that stay legible at 16 × 16
- Code intelligence from the language servers — **Go via [gopls](https://pkg.go.dev/golang.org/x/tools/gopls)**
  and **PHP via [Intelephense](https://intelephense.com/)**: completion, diagnostics,
  hover, go to definition, references, rename, formatting and import organisation, call
  hierarchy and the structure view
- Run and test configurations for Go (`go run`/`build`/`test`/`vet`), with gutter icons next
  to `func main()`, tests, benchmarks, fuzz targets and examples
- Debugging for Go through the LSP4IJ Debug Adapter Protocol and **Delve** (`dlv dap`)
- **External Libraries** for the Go module cache, vendor builds and Composer `vendor/`:
  one library per Go module, named exactly as in `go.mod` (`module/path@vX.Y.Z`)
- **Function calls and definitions share the same colour** in Go and PHP (the semantic
  highlighting maps calls to the declaration colour; other token colours are unchanged)
- **Rainbow Brackets Lite integration**: when that plugin is installed, Go and PHP
  brackets get the same rainbow colouring as in Java/Kotlin (the PSI produced for the
  two languages is bracket-nested so Rainbow can compute nesting levels)
- Automatic language detection and language-server discovery; no manual server setup in the
  normal case
- **Code Style pages for Go and PHP** (Settings | Editor | Code Style) wired to **Reformat
  Code**: Go uses `gofmt` when tabs are selected, while PHP and space-based Go use a
  brace-aware re-indenter driven by the configured indentation

## Requirements

- **Go**: a Go toolchain and `gopls` (the plugin can install `gopls` for you); Delve for debugging
- **PHP**: a PHP runtime and Intelephense (`npm install -g intelephense`); phpactor is supported on macOS/Linux
- **LSP4IJ** — installed automatically from the Marketplace; install it first when
  installing from disk
- **JDK 21** to build the plugin

## Build

The build targets the IDE configured by `platformLocalPath` in `gradle.properties` (clear
it to download the IDE instead). JDK 21 is required.

```bat
gradlew.bat buildPlugin
```

The plugin zip is written to `build/distributions/multi-language-<version>.zip`.

## Install

- **Settings | Plugins | ⚙ | Install Plugin from Disk...**, pick the zip, restart the IDE; or
- unzip the distribution into `%APPDATA%\JetBrains\<IDE><version>\plugins\multi-language\`
  and restart.

## Licence

Apache-2.0, based on the Apache-2.0
the upstream Apache-2.0 licensed "Go Language Helper" project (attribution, not part of this package namespace); see the LICENSE file. See
[LICENSE](LICENSE) and [docs/DETAIL.md](docs/DETAIL.md).
