# 工具链发现与安装

[English](toolchain.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

**文件：** `lsp/GoToolchain.kt`、`lsp/GoplsInstaller.kt`

## 问题

LSP4IJ 可以运行任何语言服务器，但默认情况下必须由*用户*通过服务器模板或自定义服务器表单告诉它二进制文件在哪里。这正是本插件要消除的主要麻烦：Go 开发者应该安装插件后就能直接使用。

有两个可执行文件至关重要：`gopls`（服务器）和 `go`（用于安装或更新 gopls，以及回答工具位于何处）。

## 搜索顺序

`GoToolchain.find()` 按以下顺序尝试：

1. **设置中显式指定的路径**（如已设置）。会展开 `~`。如果设置了但路径错误，搜索会停止，因为一个会静默回退的显式设置比报错更糟。
2. **`PATH`**，通过 `PathEnvironmentVariableUtil.findInPath` 查找，在 Windows 上分别尝试带和不带 `.exe` 后缀的形式。
3. **`GOBIN`**，然后是每个 `GOPATH` 条目追加 `/bin`，再然后是 `~/go/bin`——`go install` 的默认安装位置。
4. **`go env GOBIN GOPATH`**，即询问工具链本身。这会启动一个带 5 秒超时的进程，因此结果缓存在 `cachedGoBinDir` 中，并由 `dropCaches()` 清除（调用时机：*Re-detect*、设置中的 **Apply**，以及安装完成之后）。
5. **常规安装目录**：`C:\Program Files\Go\bin`、`/usr/local/go/bin`、`/opt/homebrew/bin`、`/usr/local/bin`。

一切都返回 `null` 而不是抛出异常。对这款插件来说，没有 Go 的机器是一种正常状态，而不是错误条件。

## 为什么为服务器进程修补 PATH

`GoToolchain.environment()` 会把包含 `go` 的目录前置到子进程的 `PATH`。gopls 会频繁地调用 Go 工具链（`go list`、`go mod`），所以找不到 `go` 的 gopls 虽然能启动，但之后每个请求都会失败。从 Windows 开始菜单快捷方式或 macOS Dock 图标启动的 IDE，其 `PATH` 往往与用户终端不同——这正是该问题最容易发作的场景，而且仅凭症状很难诊断。

## 安装 gopls

`GoplsInstaller.install(project)` 在带十分钟时限的后台 `Task.Backgroundable` 中运行下面的命令，工作目录设为项目目录：

```
go install golang.org/x/tools/gopls@latest
```

它可以从三处触发：“gopls was not found” 通知、设置面板，以及 *Tools | Go | Install or Update gopls*。

完成后，它会清空发现缓存、重新检查、清除“不再显示”标志，并重启服务器，让编辑器无需重启即可恢复可用。

如果 `go` 本身缺失，安装器会立即拒绝，并指向 <https://go.dev/dl/>，因为安装 Go 发行版是用户自己的事，代替用户猜测该用哪个包管理器也不是插件该做的事。

失败时会在通知中报告进程输出的末尾部分。`go install` 的失败通常与代理、`GOFLAGS` 或 Go 版本过旧有关，而那些输出信息是唯一值得展示的内容。
