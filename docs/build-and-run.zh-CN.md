# 构建、运行与安装

[English](build-and-run.md) | 简体中文

> 注：本文档部分内容仍以 Go/PHP 为主；Python、Lua、JavaScript/TypeScript、Vue 的说明见 [README](../README.zh-CN.md) 与 [DETAIL](DETAIL.zh-CN.md)。

## 前置条件

- **必须正好是 JDK 21。**`build.gradle.kts` 声明了 `jvmToolchain(21)`，这不是一个可以向上取整的下限：`pluginSinceBuild=251` 意味着插件必须能在 2025.1 中加载，而该版本的 JBR 是 21。Java 25 的字节码在那里会因 `UnsupportedClassVersionError` 失败，所以在这里换用更新的 JDK 不是升级，而是会让构建失败。

  每个 JetBrains IDE 都自带 JBR，但较新的版本自带的是 **JBR 25**，无法满足该工具链要求。使用前请先确认：

  ```bash
  export JAVA_HOME="/c/Program Files/JetBrains/WebStorm 2025.3.2/jbr"
  "$JAVA_HOME/bin/java" -version     # must say 21.x, not 25.x
  ```

  PowerShell：

  ```powershell
  $env:JAVA_HOME = "C:\Program Files\JetBrains\WebStorm 2025.3.2\jbr"
  & "$env:JAVA_HOME\bin\java.exe" -version
  ```

  Gradle 只需要在某个位置*有一个* JDK 21；启动 Gradle 的 JVM 可以是任意版本。为了不必反复切换 `JAVA_HOME`，可以在你的**用户级** Gradle 文件（`~/.gradle/gradle.properties`，不是本仓库）中一次性列出已有的 JDK，Gradle 会自行找到 21：

  ```properties
  org.gradle.java.installations.paths=C:/Program Files/JetBrains/WebStorm 2025.3.2/jbr
  ```

  在 IntelliJ IDEA 中，对应 **Settings | Build, Execution, Deployment | Build Tools | Gradle | Gradle JVM**。
- **LSP4IJ**：在将要运行插件的 IDE 中安装（Marketplace 搜索 "LSP4IJ"）。Gradle 沙盒会自动安装；真实 IDE 不会。
- **Go 和 gopls**：插件需要有可通信的对象。只要存在 `go`，插件就能自行安装 gopls。

## 针对哪个 IDE 构建

`gradle.properties`：

```properties
platformLocalPath=C:/Program Files/JetBrains/PyCharm 2025.3.1.1
platformType=PC
platformVersion=2025.2.3
```

设置 `platformLocalPath` 时优先使用它：构建会使用已安装的 IDE，不会下载任何内容，`runIde` 也会启动那个确切的 IDE。清空它后，Gradle 会改为下载 `platformType`/`platformVersion`，CI 机器或其他贡献者通常会这样做（`PC` = PyCharm Community，`IC` = IntelliJ IDEA Community）。

写入插件的兼容范围是 `pluginSinceBuild=251`，没有上限，因此 IDE 更新后插件仍能加载，不会因每次新版本发布而被禁用。

## 命令

```bash
./gradlew buildPlugin   # build/distributions/multi-language-0.3.0.zip
./gradlew runIde        # sandbox IDE with this plugin + LSP4IJ preinstalled
./gradlew test          # lexer tests
./gradlew verifyPlugin  # JetBrains plugin verifier (downloads IDEs to verify against)
```

## 在沙盒中测试（最快的迭代方式）

```bash
./gradlew runIde
```

这会从 `platformLocalPath` 启动 IDE，使用 `.intellijPlatform/sandbox/` 中的隔离配置，因此你真实的 IDE 设置不受影响，同时已安装 LSP4IJ。接下来：

1. 打开一个 Go 项目。本仓库的 `examples/hello/` 是专门为此保留的最小模块。
2. `main.go` 应显示 Go 图标、着色的关键字，并且 **Ctrl+/** 可以正常工作。
3. 如果缺少 gopls，你会收到一条带有 **Install gopls** 按钮的通知。
4. 检查 **View | Tool Windows | LSP Consoles**：其中应列出 `gopls`，且状态为*已启动*。
5. 尝试补全、在符号上按 **Ctrl+B**、**Ctrl+Alt+L**（使用 gofmt 格式化）、结构视图和悬停提示。

停止 IDE 即可结束该 Gradle 任务。

## 安装到真实的 PyCharm

1. 先安装 **LSP4IJ**：**Settings | Plugins | Marketplace**，搜索 `LSP4IJ` 并安装。没有它，本插件无法启用，因为它声明了硬依赖。
2. `./gradlew buildPlugin`。
3. **Settings | Plugins | ⚙ | Install Plugin from Disk...**，选择 `build/distributions/multi-language-0.3.0.zip`。
4. 重启 IDE。
5. 如有需要，在 **Settings | Languages & Frameworks | Go** 中配置。

如果确实想把它打包进某个 IDE 安装中，例如交给别人一个预配置好的 IDE，可以把发行包解压到 IDE 的 `plugins` 目录（`C:\Program Files\JetBrains\PyCharm 2025.3.1.1\plugins\`），使 `plugins/multi-language/lib/*.jar` 存在，并对 LSP4IJ 的 zip 做同样操作。该目录通常有写保护，而且 IDE 更新不会带着插件一起迁移，因此默认还是用“从磁盘安装”更好。

## 后续发布

`buildPlugin` 已经能生成符合 Marketplace 要求的 zip。真正上传时，你需要添加 `signPlugin`/`publishPlugin` 配置以及 `PRIVATE_KEY`/`PUBLISH_TOKEN`，并先运行 `verifyPlugin`，因为 Marketplace 会运行同一个验证器。
