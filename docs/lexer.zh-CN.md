# 词法分析器

[English](lexer.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

**文件：** `src/main/kotlin/io/github/black1552/golang/lexer/GoLexer.kt`

## 为什么需要词法分析器

IntelliJ Platform 提供了词法分析器的*框架*，也就是 `Lexer`、`LexerBase`、`TokenSet` 和 `SyntaxHighlighterBase`，但并没有为任何具体语言提供词法分析器。Java、Python 和 Kotlin 的词法分析器都各自位于对应的插件中。PyCharm 里没有任何能把 Go 分词的东西，所以如果本插件不提供，一个 `.go` 文件就只是纯文本。

还有一个更省事的备选方案：完全跳过 `Language`，用 LSP4IJ 的 `fileNamePatternMapping` 把 `*.go` 映射到 gopls，再让 TextMate bundle 负责着色。它被否决了，因为有若干 LSP 功能必须在 `plugin.xml` 中绑定到真正的 IntelliJ `Language`：折叠（`lang.foldingBuilder`）、签名帮助（`codeInsight.parameterInfo`）和结构视图（`lang.psiStructureViewFactory`）；而且那样一来，注释切换和括号匹配就会取决于用户是否安装了正确的 TextMate bundle。

所以插件配备了词法分析器。它刻意只做产生正确 token 所需的最小工作，背后没有语法。

## 设计

`GoLexer` 继承 `LexerBase`，是对 `CharSequence` 的一个直接扫描器：

- `start()` 记录缓冲区并调用 `advance()`。
- `advance()` 把 `tokenStart` 移到上一个 `tokenEnd` 并调用 `scan()`。
- `scan()` 查看一到两个字符，分派给对应 token 类别的小型例程。

**状态永远是 0。** 增量词法分析通常需要状态，好让平台能从例如块注释中间重新开始。但这里每个 token 都从自己的起始偏移开始扫描，并且是自包含的——块注释是从 `/*` 消费到 `*/` 的单个 token——因此任何 token 边界都是合法的重新开始点，常量状态是正确的。

## Token 类别

| 输入 | Token |
| --- | --- |
| 空格、制表符、换行 | `TokenType.WHITE_SPACE` |
| `// ...` 直到行尾 | `LINE_COMMENT` |
| `/* ... */`，未闭合的延续到 EOF | `BLOCK_COMMENT` |
| `` `raw string` `` | `RAW_STRING` |
| `"interpreted\nstring"` | `STRING` |
| `'r'` | `CHAR` |
| `42`, `0x1f`, `1_000`, `1.5e-3`, `0b1010` | `NUMBER` |
| `func`, `range`, `type`, ... | `KEYWORD` |
| `true`, `false`, `iota`, `nil` | `CONSTANT` |
| `len`, `make`, `string`, `error`, ... | `BUILTIN` |
| 其他任何标识符 | `IDENTIFIER` |
| `( ) [ ] { } , ; .` | 各为一种 token 类型 |
| `<<=`, `:=`, `<-`, `...`, `&^`, ... | `OPERATOR` |
| 其他任何内容 | `TokenType.BAD_CHARACTER` |

字符串和 rune 会在未转义的结束引号处**或行尾**停止，因此漏掉一个引号只会让一行着色，而不会影响文件其余部分。数字采用宽松扫描（字母、数字、`_`、`.`，以及在 `e`/`E`/`p`/`P` 之后的指数符号）；精确的数值校验是 gopls 的职责，不是高亮器的职责。

运算符按固定列表从最长到最短匹配，因此 `<<=` 会优先于 `<<` 和 `<`。

## 一个词法分析器，三种语言

词法分析器接收一个 `GoDialect`（见 [languages-and-file-types.zh-CN.md](languages-and-file-types.zh-CN.md)），并从中读取三样东西：关键字集合、预声明标识符集合，以及是否存在原始字符串和 rune 字面量。Go、`go.mod` 和 `go.work` 三种词法分析器的全部区别就在于此：`go.mod` 拥有关键字 `require`、`replace` 等，但没有反引号字符串。

Token 类型*实例*同样来自方言（`dialect.tokens`），因为一个 `IElementType` 只绑定一个 `Language`。`GoTokenTypes` 是类而不是 `object`，每个方言都会延迟创建自己的一套实例。

## 扩展它

- **新增关键字**：把它加入 `GoDialect.kt` 中相应的集合。其他什么都不用改。
- **新增 token 类别**（比如 struct tag）：在 `GoTokenTypes` 中添加一个 `IElementType`，在 `scan()` 中产出它，在 `GoSyntaxHighlighter` 中把它映射到颜色，并在 `GoColorSettingsPage` 中添加一个 `AttributesDescriptor`。
- **字符串中的转义序列**：目前一个字符串是单个 token。要单独高亮 `\n`，就需要把 `quoted()` 拆成多个 token，并让字符串字面量 token 集合认识它们。

## 它刻意不做的事

不处理嵌套、不插入分号、不做泛型括号消歧、不感知类型。任何需要理解标识符*含义*的事情都属于 gopls，它会以语义 token 的形式发回来；LSP4IJ 再把这些语义 token 叠加在本词法分析器的颜色之上。
