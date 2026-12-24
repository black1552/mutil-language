# Lexer

English | [简体中文](lexer.zh-CN.md)

**File:** `src/main/kotlin/io/github/black1552/golang/lexer/GoLexer.kt`

## Why there is a lexer at all

The IntelliJ Platform ships the lexer *framework*, being `Lexer`, `LexerBase`, `TokenSet` and
`SyntaxHighlighterBase`, but no lexer for any particular language. Java, Python and Kotlin
lexers all live in their own plugins. PyCharm contains nothing that can tokenise Go, so if
this plugin does not supply one, a `.go` file is plain text.

There was a cheaper alternative: skip the `Language` entirely, map `*.go` to gopls with
LSP4IJ's `fileNamePatternMapping`, and let a TextMate bundle do the colouring. It was
rejected because several LSP features must be bound to a real IntelliJ `Language` in
`plugin.xml`: folding (`lang.foldingBuilder`), signature help
(`codeInsight.parameterInfo`) and the structure view (`lang.psiStructureViewFactory`), and
because comment toggling and brace matching would then depend on the user having the right
TextMate bundle installed.

So the plugin has a lexer. It is intentionally the smallest thing that produces correct
tokens, with no grammar behind it.

## Design

`GoLexer` extends `LexerBase` and is a straight forward scanner over a `CharSequence`:

- `start()` records the buffer and calls `advance()`.
- `advance()` moves `tokenStart` to the previous `tokenEnd` and calls `scan()`.
- `scan()` looks at one or two characters and dispatches to a small routine per token class.

**State is always 0.** Incremental lexing normally needs a state so the platform can restart
in the middle of, say, a block comment. Here every token is scanned from its own start offset
and is self-contained, since a block comment is one token consumed from `/*` to `*/`, so any
token boundary is a valid restart point and a constant state is correct.

## Token classes

| Input | Token |
| --- | --- |
| spaces, tabs, newlines | `TokenType.WHITE_SPACE` |
| `// ...` to end of line | `LINE_COMMENT` |
| `/* ... */`, unterminated runs to EOF | `BLOCK_COMMENT` |
| `` `raw string` `` | `RAW_STRING` |
| `"interpreted\nstring"` | `STRING` |
| `'r'` | `CHAR` |
| `42`, `0x1f`, `1_000`, `1.5e-3`, `0b1010` | `NUMBER` |
| `func`, `range`, `type`, ... | `KEYWORD` |
| `true`, `false`, `iota`, `nil` | `CONSTANT` |
| `len`, `make`, `string`, `error`, ... | `BUILTIN` |
| any other identifier | `IDENTIFIER` |
| `( ) [ ] { } , ; .` | one token type each |
| `<<=`, `:=`, `<-`, `...`, `&^`, ... | `OPERATOR` |
| anything else | `TokenType.BAD_CHARACTER` |

Strings and runes stop at an unescaped closing quote **or at end of line**, so a missing
quote colours one line rather than the rest of the file. Numbers are scanned loosely
(letters, digits, `_`, `.`, plus an exponent sign after `e`/`E`/`p`/`P`); precise numeric
validation is gopls' job, not the highlighter's.

Operators are matched longest-first against a fixed list so `<<=` wins over `<<` and `<`.

## One lexer, three languages

The lexer takes a `GoDialect` (see
[languages-and-file-types.md](languages-and-file-types.md)) and reads three things from it:
the keyword set, the predeclared identifier sets, and whether raw strings and rune literals
exist. That is the whole difference between the Go, `go.mod` and `go.work` lexers:
`go.mod` has keywords like `require` and `replace` and no backtick strings.

Token type *instances* also come from the dialect (`dialect.tokens`), because an
`IElementType` is bound to exactly one `Language`. `GoTokenTypes` is a class, not an object,
and each dialect lazily creates its own set.

## Extending it

- **New keyword**: add it to the relevant set in `GoDialect.kt`. Nothing else changes.
- **New token class** (say, struct tags): add an `IElementType` to `GoTokenTypes`, emit it
  from `scan()`, map it to a colour in `GoSyntaxHighlighter`, and add an
  `AttributesDescriptor` to `GoColorSettingsPage`.
- **Escape sequences inside strings**: today a string is a single token. Highlighting `\n`
  differently means splitting `quoted()` into several tokens, and teaching the string
  literal token set about them.

## What it deliberately does not do

No nesting, no semicolon insertion, no generic-bracket disambiguation, no type awareness.
Anything that needs to know what an identifier *means* belongs to gopls, which sends it back
as semantic tokens; LSP4IJ layers those on top of this lexer's colours.
