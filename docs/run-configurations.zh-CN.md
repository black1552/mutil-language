# 运行 Go

[English](run-configurations.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

插件贡献了一种运行配置类型，以及用于创建这种配置的行号槽图标。这些都不需要官方 Go 插件：`ConfigurationType`、`RunConfiguration` 和 `RunLineMarkerContributor` 都是平台核心扩展点。

## 配置

`GoRunConfigurationType` 注册一种类型 **Go**，只带一个工厂。一个配置包含：

| 字段 | 含义 |
| --- | --- |
| Command | `go run`、`go build`、`go test` 或 `go vet` |
| Package or file | 跟在标志之后传入：`.`、`./...`、`./cmd/app`、`main.go` |
| Working directory | 留空表示“自动推断”，见下文 |
| go flags | 在包*之前*传入，例如 `-v`、`-race`、`-run TestFoo` |
| Program arguments | 在包*之后*传入。`go build` 和 `go vet` 会忽略它 |
| Environment variables | 合并到工具链环境之上 |

`GoRunState` 组装命令行并启动进程。有两个细节很重要。

工具链在启动时通过 `GoToolchain` 解析，而不是在配置时，因此在 IDE 启动后才安装的 Go 依然可用；包含 `go` 的目录会被前置到子进程的 `PATH`。没有这一点，配置恰好会在这款插件为之而生的那些机器上失败：从快捷方式启动的 IDE 很少能看到 shell 的 `PATH`。

控制台会加入一个 `RegexpFilter`，因此 panic 或 `go test` 失败输出中的 `file:line` 可以点击。

## 工作目录

留空表示由插件选择：如果项目根目录下有 `go.mod` 或 `go.work`，就用项目根目录；否则用第一个含这类文件的子目录；再否则仍用项目根目录。打开模块位于子目录中的仓库足够常见，值得处理；而且猜错时结果是可见且可编辑的，而不是静默出错。

## 行号槽图标

`GoRunLineMarkerContributor` 会在 `package main` 文件的 `func main()` 旁放置运行箭头，也会在 `_test.go` 文件的 `TestXxx`、`BenchmarkXxx`、`FuzzXxx` 和 `ExampleXxx` 旁放置运行箭头。`GoRunConfigurationProducer` 会把点击变成一份真正可编辑的配置，而不是一次性的临时运行。

在没有语法的情况下识别这些函数是有意思的部分，它位于 `GoRunTargets.kt` 中。解析器刻意构建扁平的 token 树（见 [parser.zh-CN.md](parser.zh-CN.md)），因此没有 `GoFunctionDeclaration` 节点可供查询。于是该贡献者改为询问前一个有意义的 token 是否为 `func` 关键字。这同时也能正确*排除*方法，因为 `func (r Receiver) Name()` 的名称之前是 `)`，而方法并没有有用的运行配置。

对于测试，生成的配置会锚定名称：`-run ^TestFoo$`。没有这些锚点，`go test -run TestFoo` 也会运行 `TestFooBar`。

用 `t.Run` 声明的子测试不会得到图标。找出它们意味着从函数体中读取字符串字面量，那需要解析器。

## 有意缺失的部分

调试。这需要由 Debug Adapter Protocol 驱动 Delve，以及实现平台调试器契约的 `RunConfiguration`。LSP4IJ 自带 DAP 支持，所以这是可行的而非被阻塞的，但它比启动一个进程的工作量大得多。

覆盖率、性能分析和测试结果树同样缺席：平台的测试运行器 UI 需要来自进程的结构化事件，而 `go test` 的输出必须被解析成这些事件。
