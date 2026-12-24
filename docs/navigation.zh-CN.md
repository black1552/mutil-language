# 导航

[English](navigation.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

转到定义、查找用法、调用层次和类型层次都是 gopls 通过 LSP 作答。插件的职责是让 IDE 问对问题，而有一处需要真正下功夫。

## 在声明上按 Ctrl+B

在任何 JetBrains IDE 中，**Go to Declaration or Usages** 做两件事：在用法上，它跳转到声明；在声明本身上，它转而显示用法。

平台通过询问 PSI 光标是否位于具名声明上来决定走哪条路。本插件的 PSI 是扁平的 token 流，没有这样的节点，因此平台永远不会进入查看用法分支。它会转而向 gopls 请求定义，gopls 返回光标自身所在位置，平台看到目标正是当前位置，于是报告 “Cannot find declaration to go to”。

`GoGotoDeclarationHandler` 补回了缺失的那一半。它向 token 流询问：光标下的标识符是否是一个声明中的名称。这是语法层面的问题，因此属于分工中插件负责的那一半：

| 识别情形 | 判断方式 |
| --- | --- |
| `type T`、`func f`、`var v`、`const c` | 前一个有意义的 token 就是该关键字 |
| `v := ...` | 后一个有意义的 token 是 `:=` |
| `func (r Receiver) Name(...)` | 越过成对括号向前回溯到接收者的 `(`，再找到它前面的 `func` |

结构体字段和参数不会被识别。识别它们需要知道是哪个结构体包裹了它们，而漏判除了 Ctrl+B 之前那条提示外没有任何额外代价。

匹配时，处理器返回一个合成目标，其导航会调用 LSP4IJ 的 **LSP Reference(s)** 操作。该操作只向 gopls 请求 `textDocument/references`。平台自己的 Show Usages 则会走 LSP4IJ 的用法搜索器，它会把实现和类型定义也一并混入引用结果。对于一个接口方法，这意味着标准库中的其他每个实现者都会出现在列表里——这不是 Ctrl+B 在其他任何地方的含义。

实际工作发生在 `navigate()` 中，绝不在查询阶段，因为按住 Ctrl 时平台会试探性地调用声明处理器。

## 用法弹窗的标题

弹窗所打开的元素是 LSP4IJ 合成的 `LSPUsageTriggeredPsiElement`。LSP4IJ 为它注册了一个 `order="last"` 的描述提供器，但该提供器并不响应“用途”类型槽位，于是平台退回到把类名人性化的做法，弹窗标题就成了 “LSP Usage Triggered Psi Element Task”。

`GoUsageTypeDescriptionProvider` 抢先应答该槽位，它只使用元素的文件和偏移量，因此弹窗会显示 “Type Task”、“Method String”、“Function New” 等。任何它无法分类的情况都会回落到原本会应答的人那里。

## 按语言注册

LSP4IJ 只把部分功能绑定到 `TEXT` 和 `textmate`，因此贡献自己 `Language` 的插件必须自行注册这些功能。本插件在 `plugin.xml` 中注册了折叠、结构视图、签名帮助、调用层次、类型层次和代码块提供器。其余所有功能——包括补全、诊断、悬停提示、重命名、格式化、inlay hints 和查找用法——都由 LSP4IJ 全局注册，不需要我们做任何事。
