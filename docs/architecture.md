# Architecture

English | [简体中文](architecture.zh-CN.md)

## The split

The plugin has two halves that barely talk to each other.

**Half 1, the IDE side.** The platform needs to know that a `.go` file is not plain text:
which `Language` it belongs to, how to break it into tokens, which colours to paint, what a
comment looks like, which braces pair. This is the `lang`, `lexer`, `psi`, `highlight` and
`editor` packages. It is entirely syntactic: it never resolves a symbol or reports an error.

**Half 2, the language server side.** Everything semantic comes from `gopls`, a process the
plugin starts and talks to over LSP via the **LSP4IJ** plugin. This is the `lsp`, `settings`
and `actions` packages.

The seam between them is one line of `plugin.xml`:

```xml
<languageMapping language="Go" serverId="gopls" languageId="go"/>
```

LSP4IJ reads that and knows: when a file whose `Language` is `Go` is opened, start the server
registered under id `gopls` and send it `textDocument/didOpen` with `languageId: "go"`.

## What happens when a user opens main.go

1. The platform matches the `go` extension to `GoFileType`, which carries `GoLanguage`.
2. `GoParserDefinition` is looked up for that language; its lexer tokenises the file and its
   parser produces a single flat PSI node. The file is now a `GoPsiFile`.
3. `GoSyntaxHighlighterFactory` provides `GoSyntaxHighlighter`, which re-runs the same lexer
   and paints keywords, strings, numbers and comments.
4. LSP4IJ notices a file mapped to the `gopls` server and asks `GoplsServerFactory` for a
   connection provider.
5. `GoplsConnectionProvider.start()` resolves the `gopls` executable *at that moment*
   (see [toolchain.md](toolchain.md)), builds a command line rooted at the project directory
   and starts the process. If no executable is found it raises
   `CannotStartProcessException` and posts a notification with an **Install gopls** action.
6. gopls initialises and asks for its configuration with `workspace/configuration`.
   `GoplsLanguageClient.createSettings()` answers with the JSON built from the plugin
   settings.
7. Diagnostics, completion, hover, folding and the rest now flow through LSP4IJ into the
   normal IDE surfaces.

## Dependency direction

```
actions ──► lsp ──► settings
              │
lang ◄────────┘ (only for file/type lookups; lsp does not import psi or highlight)
psi ──► lang, lexer
highlight ──► lang, lexer
editor ──► lang
```

`lang` is the only package that everything else may depend on. `lsp` knows nothing about
tokens, and `lexer` knows nothing about gopls. Keeping that separation is what makes it
possible to change either half without touching the other.

## Why LSP4IJ instead of talking LSP directly

Writing an LSP client means re-implementing document synchronisation, completion ranking,
diagnostics lifetimes, code actions, semantic tokens and a dozen other adapters onto IntelliJ
APIs. LSP4IJ already does all of it, is maintained by Red Hat, and is the route JetBrains
itself recommends for non-paid IDEs. The cost is a hard dependency:

```xml
<depends>com.redhat.devtools.lsp4ij</depends>
```

The plugin will not load unless LSP4IJ is installed. That is intentional. Without it there
would be no Go intelligence at all, only colours.
