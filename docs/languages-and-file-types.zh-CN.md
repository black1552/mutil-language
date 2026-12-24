# 语言与文件类型

[English](languages-and-file-types.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

**文件：** `lang/GoDialect.kt`、`lang/GoFileTypes.kt`

## 三种语言，一套实现

插件贡献了三个 IntelliJ `Language` 对象：

| 语言 id | 文件 | 为什么分开 |
| --- | --- | --- |
| `Go` | `*.go` | Go 源码 |
| `go.mod` | `go.mod` | gopls 期望模块文件使用 `languageId: "go.mod"` |
| `go.work` | `go.work` | gopls 期望使用 `languageId: "go.work"` |

它们分开是因为 LSP 的 `languageId` 是在 `plugin.xml` 中按语言映射声明的，而 gopls 对每种语言的行为各不相同：只有当它被告知文档确实是 `go.mod` 时，模块诊断、`require` 快速修复和版本透镜才会出现。

三种语言通常意味着三个词法分析器、三个解析器定义和三个高亮器。但在这里，`GoDialect` 是一个抽象的 `Language` 子类，携带这些组件所需的数据：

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

`GoLanguage`、`GoModLanguage` 和 `GoWorkLanguage` 是负责填入这些空缺参数的对象。之后每个组件都接收一个 `GoDialect`，再用两行的子类把它注册到某种语言上：

```kotlin
class GoModBraceMatcher : GoBraceMatcherBase(GoModLanguage)
```

`tokens` 刻意使用 `by lazy`：`IElementType` 会针对其所属的 `Language` 注册自身，因此绝不能在 `Language` 构造函数仍在执行时构造它。

## 文件类型

`GoFileType`、`GoModFileType` 和 `GoWorkFileType` 是在 `plugin.xml` 中注册的 `LanguageFileType` 对象：

```xml
<fileType name="Go" language="Go" extensions="go"
          implementationClass="io.github.black1552.golang.lang.GoFileType" fieldName="INSTANCE"/>
<fileType name="Go module" language="go.mod" fileNames="go.mod"
          implementationClass="io.github.black1552.golang.lang.GoModFileType" fieldName="INSTANCE"/>
```

`fieldName="INSTANCE"` 是平台访问 Kotlin `object` 的方式。`.go` 按扩展名匹配；`go.mod` 和 `go.work` 按精确文件名匹配，因此这些类型的 `getDefaultExtension()` 实际上从不参与匹配。

`go.sum` 被刻意排除在外。它是生成的哈希列表，gopls 不希望把它作为语言文档打开，而纯文本视图才是最妥当的。

## 图标

`lang/GoIcons.kt` 通过 `IconLoader` 加载 `/icons/go.svg` 和 `/icons/gomod.svg`。它们是简单的字母徽标，而不是 Go gopher——后者是有商标保护的吉祥物，有其自己的许可条款，不宜不假思索地打进插件 zip 包。

## 添加另一种与 Go 相邻的文件类型

1. 添加一个带正确关键字集合的 `object XLanguage : GoDialect(...)`。
2. 添加一个 `object XFileType : LanguageFileType(XLanguage)`。
3. 添加 `class XParserDefinition : GoParserDefinitionBase(XLanguage, XFileType)` 和一个高亮器工厂子类。
4. 在 `plugin.xml` 中注册文件类型、解析器定义、高亮器工厂、注释器和括号匹配器；如果希望 gopls 看到该文件，再添加一条 `languageMapping`。
