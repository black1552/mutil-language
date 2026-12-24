# Syntax highlighting

English | [简体中文](highlighting.zh-CN.md)

**Files:** `highlight/GoSyntaxHighlighter.kt`, `highlight/GoColorSettingsPage.kt`

## Why this exists

A lexer alone paints nothing. The platform asks a `SyntaxHighlighter` which
`TextAttributesKey` to use for each token type, and it asks a `SyntaxHighlighterFactory`,
registered per language, for that highlighter.

## Colour keys

`GoColors` declares one `TextAttributesKey` per visual category:

```kotlin
val KEYWORD = TextAttributesKey.createTextAttributesKey(
    "GO_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD)
```

The second argument is the fallback. By inheriting from
`DefaultLanguageHighlighterColors`, Go code takes its colours from whatever theme the user
has, be that Darcula, a custom scheme or a high-contrast scheme, and looks like the rest of the IDE
on day one. The user can still override any single key, because it has its own id.

Never hard-code a `Color` here. That is what makes a plugin look broken in half the themes.

## The highlighter

`GoSyntaxHighlighter(dialect)` runs the *same* `GoLexer` as the parser definition. This
matters, because two different tokenisations would drift and produce colouring that does not
match selection or folding. `getTokenHighlights` is a `when` over the dialect's token
instances returning `pack(key)`.

One highlighter class serves all three languages; `GoSyntaxHighlighterFactory`,
`GoModSyntaxHighlighterFactory` and `GoWorkSyntaxHighlighterFactory` are one-line subclasses
so each can be named in `plugin.xml`.

## Two layers of colour

What the lexer produces is *lexical* highlighting: it knows `foo` is an identifier, not that
it is a function, a field or a package. gopls supplies the second layer through
`textDocument/semanticTokens`, which LSP4IJ applies on top. That is why
`semanticTokens` is a setting worth leaving on, because it is the difference between
"identifiers are one colour" and something close to GoLand.

If semantic highlighting is disabled (or gopls is not running), the lexical layer still
stands on its own.

## Colour settings page

`GoColorSettingsPage` puts Go under **Settings | Editor | Color Scheme | Go** with a demo
snippet and a descriptor per key. It is small, and it is what turns "the plugin picked
colours" into "the user picks colours". The demo text is deliberately ordinary Go so every
descriptor has something to point at.

Adding a token type means adding: the `IElementType`, a branch in `getTokenHighlights`, a
`TextAttributesKey` in `GoColors`, and an `AttributesDescriptor` here.
