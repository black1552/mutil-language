# Multi Language

[English](README.md) | 简体中文

**Multi Language**（`io.github.black1552.multilanguage`）是一款 IntelliJ Platform 插件，为尚未提供相应支持的基于 IntelliJ 的 IDE 添加轻量级语言支持：

- **Go**、**PHP**、**Python** 和 **Lua** —— 文件类型、语法高亮、编辑器行为、颜色设置页和语言服务器；
- **JavaScript**、**TypeScript**（包括 JSX/TSX）—— 为 IDE 的 JavaScript 插件语言附加语言服务。**Vue** —— 插件自带的 Vue 单文件组件语言（文件类型、语法高亮和语言服务），**不需要单独安装 Vue 插件**。

一个插件，一次安装，正常情况下无需手动配置语言服务器。完整说明、环境要求和已知限制见 [docs/DETAIL.zh-CN.md](docs/DETAIL.zh-CN.md)。

## 功能概览

- **Go** —— 语法高亮、注释、括号匹配、实时模板、带行号槽图标的运行/测试配置（`go run`/`build`/`test`/`vet`）、`gofmt`/`goimports`、在 External Libraries 中显示 Go 模块缓存，以及通过 Debug Adapter Protocol 使用 Delve 进行调试。
- **PHP** —— 语法高亮、注释、括号匹配，以及通过 [Intelephense](https://intelephense.com/) 提供的代码智能（macOS/Linux 上支持 phpactor）。
- **Python** —— 语法高亮、注释、括号匹配、颜色设置页，以及通过 [basedpyright](https://github.com/DetachHead/basedpyright)（`basedpyright-langserver`）或 pyright（`pyright-langserver`）提供的代码智能。注册为 **Python (Multi Language)**，使用独立的 language id，因此能与 PyCharm 中的官方 Python 插件共存，而不会因争用 `Python` id 发生冲突。
- **Lua** —— 语法高亮、注释、括号匹配、颜色设置页，以及通过 [LuaLS](https://github.com/LuaLS/lua-language-server)（`lua-language-server`）提供的代码智能。
- **JavaScript / TypeScript** —— 将来自 [typescript-language-server](https://github.com/typescript-language-server/typescript-language-server) 的语言服务挂接到 JavaScript 插件的 `JavaScript`、`ECMAScript 6`、`TypeScript` 和 `TypeScript JSX` 语言上，使普通的 `.js`、`.jsx`、`.ts` 和 `.tsx` 文件都能获得 LSP 功能（补全、诊断、悬停提示、定义、引用、重命名、格式化……）。
- **Vue** —— 本插件自带的 Vue 单文件组件语言：`.vue` 文件类型、模板 / `<script>` / `<style>` 语法高亮、注释、括号匹配、配色设置页，以及 [Vue language server](https://github.com/vuejs/language-tools) 3.4.1（Volar，混合模式）提供的代码智能。插件自带一个 Node 桥接脚本 `web/vueBridge.mjs`，把 Volar 与加载了 `@vue/typescript-plugin` 的 tsserver 连接起来，因此组件属性元数据、模板悬停/补全、语义 token 与模板表达式都能通过 LSP4IJ 工作。原生模板标签继续沿用 IDE 的 HTML/JSX 配色；导入的 Vue 组件会被实时识别并按组件色（青绿）渲染，原生 `<div>` 等标签颜色不变。Vue 脚本按 `<script lang="ts">` 自动采用 JavaScript 或 TypeScript 高亮；导入的函数（蓝）、变量/常量（紫斜体）、组件（青绿）、类型按目标声明种类着色，模板属性表达式里使用同一套语义颜色（如 `:locale="locales[language]"`、`@click="syncMemberPermissions"`）。绑定属性 / 插值中没有在本 Vue 文件导入或声明的简单函数、变量、常量引用会给出警告；状态栏会显示当前运行的服务（例如 `Vue 3.4.1 + TS 5.6.3`），点击可查看服务列表。Volar 优先使用项目本地 TypeScript（没有则回退全局安装），并与 TypeScript 语言服务一起启动（JS 与 TS 共用一个 `typescript-language-server`）。**不需要单独安装 Vue 插件**。如果同时启用了官方 Vue 插件或第三方 **Vue Lite**，请停用它（或停用其中一个 Vue 服务器），以免 `.vue` 处理重复。**Ctrl+B / 转到声明** 支持 import、脚本与模板引用以及 Vue 组件标签：桥接脚本直接向带 Vue 插件的 tsserver 查询定义（Volar 3.x 混合模式把这类请求交给 TypeScript 服务）。
- **Go 和 PHP 声明上方可点击的用法计数**（`在用 N`），使用平台稳定的 `InlayModel` API 实现（未使用已弃用或实验性 inlay API）；点击即可显示用法。
- **所有已映射语言的代码智能**：通过 [LSP4IJ](https://plugins.jetbrains.com/plugin/23257-lsp4ij) 提供补全、诊断、悬停提示、转到定义、引用、重命名、格式化、签名帮助、代码折叠、结构视图、调用层次和 inlay hints，具体以各服务器实际实现的能力为限。
- **Go/PHP 附加功能** —— 函数调用与声明使用相同颜色、Go/PHP 代码样式页已接入 Reformat Code、Composer/Go 模块的 External Libraries，以及 Go 调试。
- **所有支持语言内置彩虹括号** —— 无需安装或配置 Rainbow Brackets Lite：Go、`go.mod`、`go.work`、PHP、Python、Lua、Vue（模板 `{{ ... }}`、`<script>` 与 `<style>` 中的括号）以及 JavaScript / TypeScript 的各类括号都会按嵌套深度循环使用 7 种随主题适配的颜色。开箱即用，且会覆盖语言服务语义高亮的括号颜色。如果同时安装了 Rainbow Brackets Lite，本插件仍会向它贡献括号对以保持兼容。
- 为 Go、`go.mod`、`go.work`、PHP、Python 和 Lua 提供在 16 × 16 下依然清晰可辨的文件图标。

## 环境要求

- **Go**：Go 工具链和 `gopls`（`go install golang.org/x/tools/gopls@latest`）；调试需要 Delve。
- **PHP**：PHP 运行时（8.1+）和 `intelephense`（`npm install -g intelephense`）；macOS/Linux 上支持 phpactor。
- **Python**：Node.js 和 `basedpyright`（`npm install -g basedpyright`）；如果缺少 basedpyright，则回退使用 `pyright`（`npm install -g pyright`）。
- **Lua**：来自 [LuaLS releases](https://github.com/LuaLS/lua-language-server/releases) 的 `lua-language-server`（安装在 `%LOCALAPPDATA%\Programs\lua-language-server`、位于 `PATH` 中，或由 `LUA_LANGUAGE_SERVER` 环境变量指定）。
- **JavaScript / TypeScript**：`npm install -g typescript@6.0.3 typescript-language-server@6.1.0`，以及带有 JavaScript 插件的 IDE（IntelliJ IDEA / WebStorm 已内置）。
- **Vue**：Node.js 22.22.2+ 与 `npm install -g @vue/language-server@3.4.1 typescript@6.0.3`。如果项目自带 `node_modules/typescript`，会自动优先使用（推荐，状态栏会显示 `Vue 3.4.1 + TypeScript 5.6.3` 这样的实际版本）。Vue 语言和 `.vue` 文件类型由本插件自带，**不需要单独安装 Vue 插件**。如果同时安装了官方 Vue 插件或 Vue Lite，请停用它（或停用其中一个 Vue 服务器）以免重复。
- **LSP4IJ** —— 从 Marketplace 自动安装；如果从磁盘安装插件，请先装好 LSP4IJ。
- build 251（2025.1）及以上的基于 IntelliJ 的 IDE。
- 构建插件需要 **JDK 21**。

## 构建

构建以 `gradle.properties` 中 `platformLocalPath` 所配置的 IDE 为目标（将其清空则改为下载 IDE）。需要 JDK 21。

```bat
gradlew.bat buildPlugin
```

插件 zip 会输出到 `build/distributions/multi-language-<version>.zip`。

## 安装

- **Settings | Plugins | ⚙ | Install Plugin from Disk...**，选择该 zip，重启 IDE；或
- 将发行包解压到 `%APPDATA%\JetBrains\<IDE><version>\plugins\multi-language\` 并重启。

## 许可证

Apache-2.0，基于采用 Apache-2.0 许可的 "Go Language Helper" 项目（仅保留署名，不属于本包命名空间）；详见 [LICENSE](LICENSE) 和 [docs/DETAIL.zh-CN.md](docs/DETAIL.zh-CN.md)。
