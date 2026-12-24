# Languages and file types

English | [简体中文](languages-and-file-types.zh-CN.md)

**Files:** `lang/GoDialect.kt`, `lang/GoFileTypes.kt`

## Three languages, one implementation

The plugin contributes three IntelliJ `Language` objects:

| Language id | Files | Why separate |
| --- | --- | --- |
| `Go` | `*.go` | Go source |
| `go.mod` | `go.mod` | gopls expects `languageId: "go.mod"` for module files |
| `go.work` | `go.work` | gopls expects `languageId: "go.work"` |

They are separate because the LSP `languageId` is declared per language mapping in
`plugin.xml`, and gopls behaves differently for each: module diagnostics, `require`
quick fixes and version lenses only happen when it is told the document really is a
`go.mod`.

Three languages would normally mean three lexers, three parser definitions and three
highlighters. Instead, `GoDialect` is an abstract `Language` subclass that carries the data
those components need:

```kotlin
abstract class GoDialect(
    id: String,
    displayName: String,
    val keywords: Set<String>,
    val builtins: Set<String> = emptySet(),
    val constants: Set<String> = emptySet(),
    val supportsRawStrings: Boolean = true,
    val supportsRunes: Boolean = true,
) : Language(id) {
    val tokens: GoTokenTypes by lazy { GoTokenTypes(this) }
}
```

`GoLanguage`, `GoModLanguage` and `GoWorkLanguage` are objects that fill in the blanks. Every
component then takes a `GoDialect` and a two-line subclass registers it for one language:

```kotlin
class GoModBraceMatcher : GoBraceMatcherBase(GoModLanguage)
```

`tokens` is `by lazy` on purpose: an `IElementType` registers itself against its `Language`,
so it must not be constructed while the `Language` constructor is still running.

## File types

`GoFileType`, `GoModFileType` and `GoWorkFileType` are `LanguageFileType` objects registered
in `plugin.xml`:

```xml
<fileType name="Go" language="Go" extensions="go"
          implementationClass="io.github.black1552.golang.lang.GoFileType" fieldName="INSTANCE"/>
<fileType name="Go module" language="go.mod" fileNames="go.mod"
          implementationClass="io.github.black1552.golang.lang.GoModFileType" fieldName="INSTANCE"/>
```

`fieldName="INSTANCE"` is how the platform reaches a Kotlin `object`. `.go` is matched by
extension; `go.mod` and `go.work` by exact file name, which is why `getDefaultExtension()`
for those types is never actually used for matching.

`go.sum` is deliberately left alone. It is a generated hash list, gopls does not want it
opened as a language document, and the plain-text view is the honest one.

## Icons

`lang/GoIcons.kt` loads `/icons/go.svg` and `/icons/gomod.svg` through `IconLoader`. They are
simple lettered badges rather than the Go gopher, which is a trademarked mascot with its own
licence terms, not something to ship inside a plugin zip without thought.

## Adding another Go-adjacent file type

1. Add an `object XLanguage : GoDialect(...)` with the right keyword set.
2. Add an `object XFileType : LanguageFileType(XLanguage)`.
3. Add `class XParserDefinition : GoParserDefinitionBase(XLanguage, XFileType)` and a
   highlighter factory subclass.
4. Register the file type, parser definition, highlighter factory, commenter and brace
   matcher in `plugin.xml`, plus a `languageMapping` if gopls should see the file.
