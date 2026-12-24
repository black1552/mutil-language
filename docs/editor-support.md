# Editor behaviour

English | [简体中文](editor-support.zh-CN.md)

**File:** `editor/GoEditorSupport.kt`

Three small contributions that the platform cannot infer on its own. Each is registered per
language in `plugin.xml`.

## Commenter

`GoCommenterBase` implements `Commenter`, which drives **Ctrl+/** and **Ctrl+Shift+/**.

- Go gets `//` line comments and `/* */` block comments.
- `go.mod` and `go.work` get `//` only, because the module file format has no block comments, and
  offering them would produce a file the Go tooling rejects.

That is the whole reason the class takes a `blockComments` flag instead of being a single
implementation.

## Brace matcher

`GoBraceMatcherBase` implements `PairedBraceMatcher` over the dialect's own brace token
types:

```kotlin
BracePair(tokens.LBRACE, tokens.RBRACE, true)   // structural
BracePair(tokens.LPAREN, tokens.RPAREN, false)
BracePair(tokens.LBRACKET, tokens.RBRACKET, false)
```

The `true` marks `{}` as *structural*, which is what makes the "unmatched brace" highlight
and the breadcrumb behave sensibly. This is also what gives auto-insertion of the closing
brace and highlight-on-caret.

`isPairedBracesAllowedBeforeType` returns `true` unconditionally: deciding when a brace may
be auto-inserted needs a grammar, and being permissive is much less annoying than being
wrong.

## Quote handler

`GoQuoteHandler` extends `SimpleTokenSetQuoteHandler` over `STRING`, `CHAR` and
`RAW_STRING`. It teaches the editor that typing `"` inside a string should not insert a
second one, and that the caret can skip over a closing quote. Registered for Go only, since
`go.mod` has no string literals worth the behaviour.

## What is intentionally missing

- **Formatter.** Formatting is `textDocument/formatting` via gopls, i.e. real `gofmt`.
  Writing an IntelliJ formatter here would fight with it and lose.
- **Enter handler / smart indent.** Without a grammar the plugin cannot do better than the
  platform's default indent-on-enter, and a wrong guess is worse than none. gopls fixes
  indentation on format.
- **Live templates, postfix completion.** Deliberately out of scope for a first version.
