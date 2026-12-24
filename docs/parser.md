# Parser and PSI

English | [简体中文](parser.zh-CN.md)

**File:** `src/main/kotlin/io/github/black1552/golang/psi/GoPsi.kt`
(token types: `psi/GoTokenTypes.kt`)

## Why there is a parser definition but no grammar

The platform refuses to build PSI for a `Language` that has no `ParserDefinition`: opening a
file whose language has none produces "no parser definition for language Go" and the editor
degrades. So a `ParserDefinition` is mandatory.

A *grammar*, however, is not. A full Go parser would be thousands of lines of BNF plus
generated PSI classes, and it would duplicate work gopls already does better. gopls has the
real type checker. Every semantic question the IDE asks (what does this identifier refer to,
is this an error, what are the members of this type) is answered over LSP.

So `GoParserDefinitionBase` produces a **flat tree**: one root node containing every token as
a leaf.

```kotlin
override fun createParser(project: Project?): PsiParser = PsiParser { root, builder ->
    val rootMarker = builder.mark()
    while (!builder.eof()) builder.advanceLexer()
    rootMarker.done(root)
    builder.treeBuilt
}
```

## What the flat PSI still buys

- A `PsiFile` exists for every Go document, which is the handle LSP4IJ, the commenter, the
  brace matcher and the structure view all need.
- `getCommentTokens()` and `getStringLiteralElements()` tell the platform which leaves are
  comments and strings. That alone enables comment folding, "select word" behaviour that
  stops at string boundaries, spellchecking inside comments and correct
  comment-aware typing.
- Tokens carry text ranges, so highlighting and gopls' character offsets line up.

## What it costs

- No structural navigation of its own. The structure view comes from LSP
  `textDocument/documentSymbol`, bound in `plugin.xml` to
  `LSPDocumentSymbolStructureViewFactory`.
- No code formatter of its own. Formatting is `textDocument/formatting`, i.e. `gofmt`
  (or `gofumpt`) inside gopls.
- No "smart" editor actions like extend-selection by expression, or structural search.

These are acceptable for a plugin whose purpose is to make PyCharm usable for Go, not to
reimplement GoLand.

## Token types

`GoTokenTypes` is a **class** instantiated once per dialect, not a singleton, because an
`IElementType` belongs to exactly one `Language`. It exposes the individual types plus two
`TokenSet`s (`COMMENTS`, `STRINGS`) that the parser definition hands to the platform, and an
`IFileElementType` used as the root node type.

## If a grammar is ever needed

The natural upgrade path is Grammar-Kit: add a `.bnf`, generate PSI classes, and replace
`GoParserDefinitionBase.createParser`. Nothing else in the plugin would have to change, since
no other component looks at the shape of the tree. That work only pays off for features gopls
cannot do: offline refactoring, structural search, custom inspections written in Kotlin.
