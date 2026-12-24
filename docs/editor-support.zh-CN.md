# 编辑器行为

[English](editor-support.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

**文件：** `editor/GoEditorSupport.kt`

平台无法自行推断的三项小型贡献。每一项都在 `plugin.xml` 中按语言注册。

## 注释器

`GoCommenterBase` 实现 `Commenter`，负责驱动 **Ctrl+/** 和 **Ctrl+Shift+/**。

- Go 使用 `//` 行注释和 `/* */` 块注释。
- `go.mod` 和 `go.work` 只使用 `//`，因为模块文件格式没有块注释，提供块注释只会生成 Go 工具链拒绝接受的文件。

这正是该类接收 `blockComments` 标志而不是只提供一个实现的原因。

## 括号匹配器

`GoBraceMatcherBase` 基于方言自身的括号 token 类型实现 `PairedBraceMatcher`：

```kotlin
BracePair(tokens.LBRACE, tokens.RBRACE, true)   // structural
BracePair(tokens.LPAREN, tokens.RPAREN, false)
BracePair(tokens.LBRACKET, tokens.RBRACKET, false)
```

`true` 将 `{}` 标记为*结构化*括号，正是这一点让“未匹配括号”高亮和面包屑导航的行为合理。它也带来了右括号自动插入和光标所在括号的高亮。

`isPairedBracesAllowedBeforeType` 无条件返回 `true`：判断何时可以自动插入括号需要语法支持，而宽松放行远比判断错误少惹麻烦。

## 引号处理器

`GoQuoteHandler` 继承 `SimpleTokenSetQuoteHandler`，覆盖 `STRING`、`CHAR` 和 `RAW_STRING`。它教会编辑器：在字符串内输入 `"` 时不应再插入一个引号，光标可以越过右引号。仅为 Go 注册，因为 `go.mod` 中没有值得应用该行为的字符串字面量。

## 有意缺失的部分

- **格式化器。** 格式化通过 gopls 的 `textDocument/formatting` 完成，也就是真正的 `gofmt`。在这里另写一个 IntelliJ 格式化器只会与它相互掣肘并落败。
- **回车处理器 / 智能缩进。** 没有语法，插件不可能比平台默认的回车缩进做得更好，而错误的猜测还不如不做。格式化时 gopls 会修正缩进。
- **实时模板、后缀补全。** 第一版有意不纳入范围。
