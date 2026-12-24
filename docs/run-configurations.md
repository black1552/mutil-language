# Running Go

English | [简体中文](run-configurations.zh-CN.md)

The plugin contributes a run configuration type and the gutter icons that create one. None of
this needs the official Go plugin: `ConfigurationType`, `RunConfiguration` and
`RunLineMarkerContributor` are core platform extension points.

## The configuration

`GoRunConfigurationType` registers one type, **Go**, with a single factory. A configuration
carries:

| Field | Meaning |
| --- | --- |
| Command | `go run`, `go build`, `go test` or `go vet` |
| Package or file | Passed after the flags: `.`, `./...`, `./cmd/app`, `main.go` |
| Working directory | Empty means "work it out", see below |
| go flags | Passed *before* the package, for example `-v`, `-race`, `-run TestFoo` |
| Program arguments | Passed *after* the package. Ignored by `go build` and `go vet` |
| Environment variables | Merged over the toolchain environment |

`GoRunState` assembles the command line and starts the process. Two details matter.

The toolchain is resolved at launch through `GoToolchain`, not at configuration time, so a Go
installed after the IDE started still works, and the directory holding `go` is prepended to the
child `PATH`. Without that, a configuration would fail on exactly the machines this plugin
exists for: an IDE started from a shortcut rarely sees the shell's `PATH`.

A `RegexpFilter` is added to the console, so `file:line` in a panic or a `go test` failure is
clickable.

## Working directory

Empty means the plugin picks one: the project root when it holds a `go.mod` or `go.work`,
otherwise the first child directory that does, otherwise the project root. Opening a repository
whose module sits in a subdirectory is common enough to be worth handling, and a wrong guess is
visible and editable rather than silent.

## Gutter icons

`GoRunLineMarkerContributor` puts a run arrow next to `func main()` in a `package main` file, and
next to `TestXxx`, `BenchmarkXxx`, `FuzzXxx` and `ExampleXxx` in a `_test.go` file.
`GoRunConfigurationProducer` turns the click into a real, editable configuration rather than a
throwaway.

Recognising those functions without a grammar is the interesting part, and it lives in
`GoRunTargets.kt`. The parser builds a flat tree of tokens on purpose, see
[parser.md](parser.md), so there is no `GoFunctionDeclaration` node to ask. Instead the
contributor asks whether the previous meaningful token is the `func` keyword. That also correctly
*rejects* methods, because `func (r Receiver) Name()` has `)` before the name, and there is no
useful run configuration for a method.

For a test, the generated configuration anchors the name: `-run ^TestFoo$`. Without the anchors
`go test -run TestFoo` would also run `TestFooBar`.

Subtests declared with `t.Run` get no icon. Finding them means reading string literals out of a
function body, which is a parser.

## What is intentionally missing

Debugging. That needs Delve driven over the Debug Adapter Protocol, and a `RunConfiguration`
that implements the platform's debugger contract. LSP4IJ ships DAP support, so this is possible
rather than blocked, but it is a much larger piece of work than starting a process.

Coverage, profiling and test result trees are likewise absent: the platform's test runner UI
wants structured events from the process, and `go test` output would have to be parsed into
them.
