# 故障排查

[English](troubleshooting.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

## 构建失败并报 "Unresolved reference 'redhat'"（土耳其语区域设置）

现象：编译时看不到任何 LSP4IJ 类，日志中出现

```
Unable to read descriptor [plugin.xml] from [...lsp4ij-0.21.0.jar]
[org.jetbrains.intellij.platform] Unknown input: ...com.redhat.devtools.lsp4ij-0.21.0
```

原因：IntelliJ 的 plugin-structure 库在插件 jar 中查找 `plugin.xml` 时，会将 `META-INF` 这类条目名转为小写。在土耳其语区域设置下，`I` 小写后是不带点的 `ı`，因此 `META-INF` 永远匹配不上 `meta-inf`，描述符被判定为“未找到”，该依赖也就被悄无声息地从编译类路径中丢弃。

修复方式（已应用于 `gradle.properties`）：

```properties
org.gradle.jvmargs=... -Duser.language=en -Duser.country=US
```

如果重启 Gradle 守护进程后问题再次出现，请先运行 `./gradlew --stop`，因为较早启动的守护进程会保留旧的 JVM 参数。这只会影响构建 JVM；IDE 和插件仍保持用户的区域设置。

## 插件无法启用

"Plugin 'Multi Language' requires plugin 'com.redhat.devtools.lsp4ij' to be installed." 请从 Marketplace 安装 **LSP4IJ** 并重启。这个依赖是有意为之：没有 LSP4IJ，就只有着色，别无其他。

## 明明已安装 gopls，却报 `Cannot run program "gopls"`

现象：不断出现 `ProcessNotCreatedException: Cannot run program "gopls"` 错误、一个 “IDE error occurred” 气泡提示，以及标题为 **Go Language Server** 的通知，但 `Tools | Go` 和 LSP 控制台却显示插件自己的服务器运行正常。

判断依据是堆栈中的命令：插件**总是**用绝对路径启动 gopls，并会记录日志：

```
INFO - io.github.black1552.golang.lsp.GoplsConnectionProvider - Starting gopls: C:\Users\...\go\bin\gopls.exe
```

因此，错误中只写程序名 `gopls` 的，来自*另一个*服务器：一个 LSP4IJ **用户自定义**服务器，通常是最早根据 LSP4IJ 的 *Go Language Server* 模板（`gopls -mode=stdio`）创建的。该模板只通过 `PATH` 解析 gopls，因此在 `go`/`gopls` 已安装但不在 `PATH` 中的机器上必然失败——而这正是本插件要解决的场景。两个服务器都映射到 `.go`，于是每次代码操作、代码透镜和悬停提示都会被请求两次，而模板那一半注定失败。

修复方法：删除重复项。

1. **Settings | Languages & Frameworks | Language Servers**（LSP4IJ 面板，*不是*插件的 **Go** 面板）。
2. 选中用户自定义的 **Go Language Server** 条目，用 `-` 将其移除。
3. 点击 Apply。要保留的是插件自带的 `gopls` 条目；它由插件提供而非手动创建，因此没有 `-` 按钮。

插件没有受支持的方式去移除另一个插件贡献的用户自定义服务器，所以这一步需要手动操作一次。正确的使用方式是安装本插件，*而不是* LSP4IJ 模板。

### 关掉再次提示创建它的横幅

上述重复项通常起源于每个 `.go` 编辑器顶部的一条 LSP4IJ 横幅：

```
*.go files are supported by language servers (LSP4IJ)   Install Go Language Server   Install Harper   Dismiss
```

点击 *Install Go Language Server* 会打开 LSP4IJ 的 **New Language Server** 对话框，其中预填了 `gopls -mode=stdio`——这正是那个有问题的重复项。请不要保存，直接关闭该对话框，转而点击横幅末尾的 **Dismiss**。该链接常常位于右边缘之外：把编辑器或窗口拉宽才能点到它。

点击 Dismiss 会把 `lsp.install.server.notification.disabled=true` 写入应用程序的 `PropertiesComponent`（`<config>/options/other.xml`），之后该横幅再也不会出现——对所有语言都是如此，不止 Go，所以有必要知道这个按钮实际做了什么。

即使本插件的 gopls 正在运行，该横幅仍会出现，因为 LSP4IJ 在判断某个模板是否已被覆盖时，只检查*用户自定义*服务器：它会比较每个定义的 `templateId`，而只有从模板创建的服务器才有这个字段。由插件贡献的服务器（例如本插件）在该检测中不可见，所以建议会被反复给出。

由于这一建议会把用户直接引向一个无法工作的重复项，插件现在会替用户关掉该横幅：`GoStartupActivity` 在打开 Go 项目时写入同一个标志。这一行为有两点约束。

该标志只写入**一次**。如果该键已有值——无论是因为用户自己关掉了横幅，还是有意重新打开——插件都不会改动它。打开下一个 Go 项目时，不应撤销用户已经做出的选择。

该行为是**可选择退出**的，开关位于 *Settings | Languages & Frameworks | Go*。取消勾选后，插件不再为后续项目写入该标志；它不会恢复已经被关掉的横幅——恢复横幅属于 LSP4IJ 的状态，不属于我们。

该标志是应用级全局的，因此也会让 LSP4IJ 对其他语言的建议一并静默。这是一次有意的取舍：重复的 Go 服务器会直接破坏 Go 支持，而代价只是用户仍可在 LSP4IJ 中手动配置的其他语言少了一条建议横幅。

## Go 文件有颜色，但没有补全或导航

请按以下顺序检查：

1. **Settings | Languages & Frameworks | Go**。*Detected gopls* 一行是否显示了路径？如果没有，就在该面板中安装，或显式设置路径。
2. **View | Tool Windows | LSP Consoles**。`gopls` 是否已列出并启动？*Log* 标签页中有服务器的 stderr 输出。
3. 文件是否位于模块中？gopls 需要文件上方有 `go.mod`，或者有 `go.work`。只打开一个孤立的 `.go` 文件，它能获得的信息非常有限。
4. 在 *Extra gopls arguments* 中添加 `-rpc.trace`，并在 LSP 控制台中观察通信流量。

## gopls 启动后所有操作都失败

几乎总是 `PATH` 问题：gopls 会调用 `go`，而从快捷方式启动的 IDE 可能没有 shell 的 `PATH`。插件会把发现的 `go` 所在目录前置到服务器的 `PATH` 中，因此在设置中显式指定 *go executable* 可以解决这种情况。修改后，请使用 *Tools | Go | Restart gopls Language Server*。

## 格式化没有反应

格式化是由 gopls 处理的 `textDocument/formatting`。它会用 `gofmt` 重新格式化整个文件（开启相应选项时则用 `gofumpt`）。如果毫无反应，文件很可能无法解析，请先查找红色诊断。

## 修改设置似乎没有效果

应用对话框时，设置会通过 `workspace/didChangeConfiguration` 推送，同时服务器也会重启。如果某个 gopls 选项似乎被忽略了，请对照 <https://github.com/golang/tools/blob/master/gopls/doc/settings.md> 检查拼写。通过 **Advanced** JSON 框设置的选项会原样传入；无效的 JSON 会被忽略，只在日志中留下一条警告。

## "Cannot snapshot output property 'instrumentedOutput'"

另一个 Gradle 构建（通常由 IDE 的 Gradle 同步启动）正在同时操作 `build/`。先执行 `./gradlew --stop`，然后重新构建。

## 沙盒 IDE 提示许可证问题

`runIde` 会启动 `platformLocalPath` 指向的任何 IDE。如果它指向一个试用期已过的 PyCharm *Pro* 安装，沙盒会继承该状态。可以把 `platformLocalPath` 指向一个免费的 IDE，或清空它，让 Gradle 改为下载 PyCharm Community（`platformType=PC`）。
