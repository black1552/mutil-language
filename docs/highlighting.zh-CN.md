# 语法高亮

[English](highlighting.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

**文件：** `highlight/GoSyntaxHighlighter.kt`、`highlight/GoColorSettingsPage.kt`

## 为什么需要它

单靠词法分析器什么也绘制不出来。平台会向 `SyntaxHighlighter` 询问每种 token 类型应使用哪个 `TextAttributesKey`，并向按语言注册的 `SyntaxHighlighterFactory` 索取该高亮器。

## 颜色键

`GoColors` 为每个视觉类别声明一个 `TextAttributesKey`：

```kotlin
val KEYWORD = TextAttributesKey.createTextAttributesKey(
    "GO_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD)
```

第二个参数是回退值。通过继承 `DefaultLanguageHighlighterColors`，Go 代码的颜色取自用户当前使用的任何主题——无论是 Darcula、自定义配色方案还是高对比度方案——从第一天起就与 IDE 其余部分保持一致。用户仍然可以覆盖任意单个键，因为它有自己独立的 id。

绝不要在这里硬编码 `Color`。那正是会让插件在一半主题里看起来像出了故障的原因。

## 高亮器

`GoSyntaxHighlighter(dialect)` 运行与解析器定义*相同*的 `GoLexer`。这一点很重要，因为两套不同的分词方式会逐渐产生偏离，导致着色与选区或折叠不一致。`getTokenHighlights` 是对该方言各 token 实例的一个 `when`，返回 `pack(key)`。

同一个高亮器类服务于全部三种语言；`GoSyntaxHighlighterFactory`、`GoModSyntaxHighlighterFactory` 和 `GoWorkSyntaxHighlighterFactory` 都是单行子类，以便每个类都能在 `plugin.xml` 中被指名引用。

## 两层颜色

词法分析器产生的是*词法*高亮：它知道 `foo` 是标识符，但不知道它是函数、字段还是包。gopls 通过 `textDocument/semanticTokens` 提供第二层，由 LSP4IJ 叠加在其上。因此 `semanticTokens` 是一个值得保持开启的设置，因为它决定了效果是“标识符只有一种颜色”还是接近 GoLand。

如果语义高亮被禁用（或者 gopls 没有运行），词法层依然能独立支撑。

## 颜色设置页

`GoColorSettingsPage` 在 **Settings | Editor | Color Scheme | Go** 下提供 Go 的高亮设置，包含演示片段以及每个键对应的描述符。它规模很小，却正是把“插件选了颜色”变成“用户自己选颜色”的关键。演示文本刻意采用普通的 Go 代码，这样每个描述符都有可演示的对象。

新增一种 token 类型意味着要新增：`IElementType`、`getTokenHighlights` 中的一个分支、`GoColors` 中的一个 `TextAttributesKey`，以及这里的 `AttributesDescriptor`。
