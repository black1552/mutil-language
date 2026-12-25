# 将 Multi Language 发布到 JetBrains Marketplace

[English](PUBLISHING.md) | 简体中文

本文档是把插件发布到 [JetBrains Marketplace](https://plugins.jetbrains.com/) 的检查清单。除了上传脚本以外，这里的任何步骤都不是自动的；账号、厂商页面和审核仍需由所有者完成。

## 1. 账号与厂商（一次性）

1. 使用 JetBrains 账号登录 <https://plugins.jetbrains.com/>。
2. 打开 **Author Dashboard** 并创建 **Vendor**（本项目的厂商标名为 `Multi Language`；请在厂商资料中使用真实联系邮箱）。
3. 添加插件：**Add new plugin** → 上传表单。首次上传会创建一个草稿，所有者可将其提交审核。
4. 在 <https://plugins.jetbrains.com/author/me/tokens> 创建**永久令牌**并保存在本地；切勿提交到版本库。

## 2. 构建上传产物

```bat
set JAVA_HOME=C:\Users\black\.jdks\temurin-21.0.13.1
gradlew.bat buildPlugin
rem -> build\distributions\multi-language-0.4.1.zip
```

插件描述符必须满足 Marketplace 的规则：

- `<id>io.github.black1552.multilanguage</id>` 以及唯一名称（`Multi Language`）；
- `since-build` 为 251（2025.1），且不设 `until-build`，参见 `gradle.properties`；
- `<vendor>` 中包含真实联系地址；
- 声明对 LSP4IJ 的依赖（`com.redhat.devtools.lsp4ij`）；
- 位于 `src/main/resources/META-INF/pluginIcon.svg` 的 40x40 插件图标；
- Marketplace 描述（`docs/DETAIL.md`、`locale/en.json`、`locale/zh.json`）。

## 3. 上传（有令牌时自动完成）

```powershell
$env:MARKETPLACE_TOKEN = "<permanent token>"
node scripts/upload-to-marketplace.mjs
# or point at a specific archive:
node scripts/upload-to-marketplace.mjs build/distributions/multi-language-0.4.1.zip
```

脚本会把 zip POST 到 `https://plugins.jetbrains.com/plugin/uploadPlugin`。HTTP 200 成功时，响应体会返回插件/更新标识符。如果插件尚不存在，请先在控制面板中创建一次，然后重新上传（或者首个版本使用控制面板的上传按钮，后续版本再用脚本）。

## 4. 提交审核前

- 针对你声明支持的 IDE 版本运行 `gradlew.bat verifyPlugin`。
- 确保插件没有捆绑平台或 LSP4IJ 已提供的 LSP4J、Gson 或其他库；LSP4IJ 拥有其 LSP4J 类加载器。
- 确认描述没有承诺语言服务器无法提供的功能（完整 PSI、深度重构、与 GoLand/PhpStorm 同等的体验）。
- 保留 Apache-2.0 许可证文件（`LICENSE`），并保留对 Apache-2.0 的 `go-language-helper` 项目的署名，因为部分 Go 支持源自该项目。
- 截图：至少附上一张 1280x800 的插件实际运行截图。

## 5. 审核与更新

提交后，JetBrains 会运行自动检查并进行人工审核。后续版本可以用同一个脚本上传；插件版本来自 `build.gradle.kts`。
