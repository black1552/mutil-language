# 解析器与 PSI

[English](parser.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

**文件：** `src/main/kotlin/io/github/black1552/golang/psi/GoPsi.kt`
（token 类型：`psi/GoTokenTypes.kt`）

## 为什么有解析器定义却没有语法

平台拒绝为没有 `ParserDefinition` 的 `Language` 构建 PSI：打开语言缺少该定义的文件时，会产生 “no parser definition for language Go”，编辑器随之退化。所以 `ParserDefinition` 是必需的。

但*语法*不是必需的。完整的 Go 解析器将意味着数千行 BNF 外加生成的 PSI 类，而且会重复 gopls 已经做得更好的工作。gopls 拥有真正的类型检查器。IDE 提出的每个语义问题（这个标识符指向什么、这里是不是错误、这个类型有哪些成员）都通过 LSP 得到回答。

因此 `GoParserDefinitionBase` 生成一棵**扁平树**：一个根节点，其中每个 token 都是叶子。

```kotlin
override fun createParser(project: Project?): PsiParser = PsiParser { root, builder ->
    val rootMarker = builder.mark()
    while (!builder.eof()) builder.advanceLexer()
    rootMarker.done(root)
    builder.treeBuilt
}
```

## 扁平的 PSI 仍然带来什么

- 每个 Go 文档都有一个 `PsiFile`，这是 LSP4IJ、注释器、括号匹配器和结构视图都需要的句柄。
- `getCommentTokens()` 和 `getStringLiteralElements()` 告诉平台哪些叶子是注释和字符串。仅此一项就启用了注释折叠、在字符串边界处停止的“选择单词”行为、注释内的拼写检查，以及能正确感知注释的输入行为。
- token 带有文本范围，因此高亮与 gopls 的字符偏移能够对齐。

## 代价

- 自身没有结构化导航。结构视图来自 LSP 的 `textDocument/documentSymbol`，在 `plugin.xml` 中绑定到 `LSPDocumentSymbolStructureViewFactory`。
- 自身没有代码格式化器。格式化由 `textDocument/formatting` 完成，即 gopls 内部的 `gofmt`（或 `gofumpt`）。
- 没有“智能”编辑器操作，例如按表达式扩展选区或结构化搜索。

对于一个旨在让 PyCharm 可用于 Go、而不是重新实现 GoLand 的插件来说，这些代价是可以接受的。

## Token 类型

`GoTokenTypes` 是一个**类**，每个方言实例化一次，而不是单例，因为一个 `IElementType` 只属于一个 `Language`。它暴露各个具体的 token 类型，以及两个由解析器定义交给平台的 `TokenSet`（`COMMENTS`、`STRINGS`），还有一个用作根节点类型的 `IFileElementType`。

## 如果将来确实需要语法

自然的升级路径是 Grammar-Kit：添加一个 `.bnf`，生成 PSI 类，并替换 `GoParserDefinitionBase.createParser`。插件中其他任何部分都无需改动，因为没有其他组件会查看树的形状。这项工作只有在实现 gopls 做不到的功能时才有回报：离线重构、结构化搜索、用 Kotlin 编写的自定义检查。
