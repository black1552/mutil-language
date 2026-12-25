# Multi Language

[English](DETAIL.md) | 简体中文

一款为尚未提供相应支持的基于 IntelliJ 的 IDE 添加轻量级语言支持的 IntelliJ Platform 插件——例如免费版/统一版 IntelliJ IDEA、PyCharm、WebStorm、RubyMine、CLion、Rider、DataGrip 和 Android Studio。插件 ID：`io.github.black1552.multilanguage`。

## 功能概述

Multi Language 为 **Go**、**PHP**、**Python** 和 **Lua** 提供真正的语言与文件类型，并实现插件必须自行负责的部分：语法高亮、注释切换、括号匹配、颜色设置页和文件图标。对于 **JavaScript**、**TypeScript**，它把语言服务添加到 IDE 的 JavaScript 插件所提供的语言上；**Vue** 则完全由本插件提供（语言、`.vue` 文件类型、高亮与语言服务），无需单独安装 Vue 插件。所有需要理解代码的能力——补全、诊断、导航、重命名、格式化——都通过 [LSP4IJ](https://plugins.jetbrains.com/plugin/23257-lsp4ij) 插件，经 Language Server Protocol 委托给语言服务器。

| 语言 | 语言的提供方式 | 语言服务器 |
| --- | --- | --- |
| Go | `Multi Language`（`Go`、`go.mod`、`go.work`） | gopls |
| PHP | `Multi Language`（`PHP`） | Intelephense（phpactor 备用） |
| Python | `Multi Language`（`MultiPython`，显示为 **Python (Multi Language)**） | basedpyright / pyright |
| Lua | `Multi Language`（`Lua`） | LuaLS（`lua-language-server`） |
| JavaScript / TypeScript | IDE 的 JavaScript 插件（`JavaScript`、`ECMAScript 6`、`TypeScript`、`TypeScript JSX`） | typescript-language-server |
| Vue | `Multi Language`（`MultiVue`；`.vue` 文件类型） | Vue language server 3.4.1（混合模式桥接） |

## 语言支持

### 通过 gopls 支持 Go

`*.go`、`go.mod` 和 `go.work` 各自拥有独立的语言、词法分析器、语法高亮、颜色设置页、注释器、括号匹配器和引号处理器。Go 工具链会被自动发现；如果缺少 `gopls`，插件会提示安装。Go 模块缓存和 `$GOROOT/src` 会作为 External Libraries 发布；调试通过 Debug Adapter Protocol 交由 Delve 完成。

### 通过 Intelephense 支持 PHP

`.php` 和 `.phtml` 拥有专用语言、语法高亮、颜色设置页、注释器和括号匹配器。补全、诊断、导航和格式化由 [Intelephense](https://intelephense.com/) 提供，该服务器会在 `PATH` 和 Composer 的全局二进制目录中查找；macOS/Linux 上支持 phpactor。Composer 的 `vendor/` 目录会作为 External Libraries 挂载。

### 通过 basedpyright / pyright 支持 Python

`.py`、`.pyi` 和 `.pyw` 拥有独立的词法分析器、高亮器、颜色设置页、注释器和括号匹配器。补全、诊断和导航由 [basedpyright](https://github.com/DetachHead/basedpyright)（`basedpyright-langserver --stdio`）提供，缺少时回退到 `pyright-langserver`（`pyright`）。服务器会在 `PATH` 和 npm 全局前缀目录中查找。

**Language id：**语言注册为 `MultiPython`，文件类型注册为 "Python (Multi Language)"。这是有意为之：官方 Python 插件（PyCharm、DataSpell 等）注册的语言 id 是 `Python`；使用不同的 id 能让 Multi Language 与官方 Python 插件共存，而不会再注册一个 `Python` 语言和解析器。在没有 Python 支持的 IDE 中，`.py` 文件使用我们的文件类型并交给 basedpyright；在 PyCharm 中，原生 Python 文件类型/支持优先，我们的 Python 语言保持空闲。

### 通过 LuaLS 支持 Lua

`.lua` 文件拥有专用的词法分析器/高亮器/颜色设置页/注释器/括号匹配器。代码智能来自 [LuaLS](https://github.com/LuaLS/lua-language-server)（`lua-language-server`），会从 `LUA_LANGUAGE_SERVER`、`PATH`、`%LOCALAPPDATA%\Programs\lua-language-server` 以及常见安装目录中查找。LuaLS 本身通过 stdio 使用 LSP，因此不会传入 `--stdio` 参数。

### 通过 typescript-language-server 支持 JavaScript / TypeScript

IDE 现有 JavaScript 插件的语言会映射到 [typescript-language-server](https://github.com/typescript-language-server/typescript-language-server)（`typescript-language-server --stdio`）：

| IntelliJ 语言 | 常见文件 | LSP languageId |
| --- | --- | --- |
| `JavaScript` | 较旧的 JS 语言级别 | `javascript` |
| `ECMAScript 6` | `.js`、`.jsx`（JS 视图提供者的基础语言） | `javascript` |
| `TypeScript` | `.ts`、`.mts`、`.cts` | `typescript` |
| `TypeScript JSX` | `.tsx` | `typescriptreact` |

除了 `JavaScript` 之外还映射 `ECMAScript 6`，是因为普通的 `.js`/`.jsx` 文件报告的基础语言是 `ECMAScript 6`；只映射 `JavaScript` 会漏掉它们。`Flow JS` 不做映射（Flow 不是 TypeScript）。需要安装 JavaScript 插件；该服务是在 JavaScript 插件自身 TypeScript 服务之上的附加服务，因此两者都可能提供补全/诊断。如果不希望出现重复项，请在 **Settings | Languages & Frameworks | Language Servers** 中禁用 `TypeScript/JavaScript Language Server`。

### 通过 Vue language server 3.4.1（混合模式桥接）支持 Vue

`.vue` 文件由本插件自带的语言与文件类型拥有：`MultiVue`，显示为 **Vue (Multi Language)**，并带有自己的词法/高亮器（覆盖模板、`<script>`（JS/TS）与 `<style>`（CSS）段）、注释器、括号匹配器、配色设置页和图标。模板标签名、属性名与属性值沿用 IDE 的 HTML/JSX `XML_TAG_NAME` / `XML_ATTRIBUTE_NAME` / `XML_ATTRIBUTE_VALUE` 配色，所以 Vue 的 `<div class="...">` 与 JSX 中的 `div` 颜色一致。

[@vue/language-server](https://github.com/vuejs/language-tools) **3.4.1** 由插件自带的 Node 桥接脚本（`src/main/resources/web/vueBridge.mjs`，运行时释放到 IDE 系统目录）以**混合模式**启动。Volar 3.x 自己不运行 TypeScript：它发送自定义的 `tsserver/request` 通知（`_vue:projectInfo`、`_vue:getComponentMeta`、`_vue:encodedSemanticClassifications-full` 等），要求编辑器转发给加载了 `@vue/typescript-plugin` 的 tsserver。桥接脚本同时启动这两个进程，在 LSP4IJ 与 Volar 之间转发 LSP，把 `tsserver/request` 转给 tsserver 并把 `tsserver/response` 送回 Volar，同时转发 `didOpen` / `didChange` / `didClose`，让未保存的 Vue 编辑内容也参与分析。LSP4IJ 本身无需改动，也不使用任何实验性平台 API。

**优先使用项目本地 TypeScript**（`node_modules/typescript/lib`）作为 `tsdk` 与 tsserver 运行时；项目没有安装时回退到全局 `typescript`。Volar 通过 tsserver 的项目信息读取 `tsconfig.json`（JS 项目为 `jsconfig.json`）。Volar 与 TypeScript 语言服务一起启动（JS 与 TS 共用一个 `typescript-language-server`）。安装命令：`npm install -g @vue/language-server@3.4.1 typescript@6.0.3`；`@vue/typescript-plugin` 作为 `@vue/language-server` 的依赖一并安装。

**无需额外的 Vue 插件。** 由于语言 id 是 `MultiVue`（不是官方的 `Vue` / `VueLite`），本插件无需官方 Vue 插件或 Vue Lite 即可工作。如果同时启用了它们，请停用（或停用其中一个 Vue 服务器），以免 `.vue` 文件类型和 Volar 诊断重复。服务器既映射到 `MultiVue`，也按 `*.vue` 文件名模式映射。

#### 语义配色与模板引用检查

* **脚本模式跟随文件**：`<script>` / `lang="js"` / `lang="jsx"` 只使用 JavaScript 关键字；`lang="ts"` / `lang="tsx"` 额外高亮 TypeScript 关键字（`type`、`interface`、`enum`、`declare`、`readonly` 等）与内建类型名。
* **Volar 语义 token** 由 `VueSemanticTokensColorsProvider` 映射：`component` → 组件青绿，`function`/`method` → 主题函数蓝，`variable` → 常量紫斜体，`property` → 紫色，类型（`class`/`interface`/`enum`/`type`/`typeParameter`/`namespace`）→ 青绿，`parameter`/`enumMember` → 对应主题色。模板里使用的 Vue 组件（`<ElConfigProvider>`、`<RouterView>`、导入的 `.vue` 组件）由 Volar 动态识别，颜色与原生 HTML 标签不同。
* **导入名** 由 `VueImportColorAnnotator` 着色（TypeScript/Volar 语义 token 不覆盖 import 声明本身）。它会解析相对导入（含 `@/` → `src/`）、`export * from` / `export { … } from` 再导出与包入口，区分 `function`（蓝）、`const` / Pinia store 常量（紫斜体，如 `useUserStore`）、箭头函数常量（蓝）、组件（`.vue`、图标包、被用作标签的组件）与类型；无法解析的第三方名称按名称启发式推断。它与语义 token 提供器使用**同一组颜色键**，所以 import ↔ 声明 ↔ 模板使用处颜色一致。
* **模板属性**：绑定属性与插值里的导入/本地标识符（`:locale="locales[language]"`、`@click="syncMemberPermissions"`、`{{ dimension.label }}`）采用与声明相同的语义颜色。
* **未解析引用警告**：`VueUnresolvedReferenceAnnotator` 对绑定属性（`:`、`@`、`v-bind`、`v-on`、`v-if`、`v-show`、`v-model`、`v-html`、`v-text`、`v-memo`）和插值中的**简单标识符 / 成员路径**检查：如果它既没有 import，也没有在 `<script setup>` 中声明，就给出警告。内联 `defineProps<{…}>` 属性、`v-for` 别名、`v-slot` 别名、`defineModel` 变量与常见全局对象会被识别为已解析。该检查刻意保守：`defineProps<外部类型>()` / 运行时对象 props 的文件、Options API 文件以及复杂表达式（运算符、调用、三元、对象字面量等）会被跳过，以免误报。
* **状态栏**：`WebLanguageStatusBarWidgetFactory` 为 Vue 文件显示 `Vue 3.4.1 + TS 5.6.3` 这样的指示（JS/TS 文件显示 TypeScript 服务）。点击后弹出“当前文件上运行的语言服务”，运行中的 TypeScript 语言服务也会列出。
* **Ctrl+B / 转到声明**：Volar 3.4.1 混合模式下不会返回 LSP 定义结果（该能力由 TypeScript 服务负责）。桥接脚本因此拦截 `textDocument/definition` / `declaration` / `typeDefinition` / `implementation` 请求，向带 Vue 插件的 tsserver 发送 `definition` / `typeDefinition` / `implementation` 命令，并把它的 `file`/`start`/`end` 结果转换为 LSP `Location[]`。覆盖导入的函数/常量、脚本与模板引用、本地声明，以及 Vue 组件标签（`.vue` 组件与全局注册的组件类型）。

如果你之前添加过 Vue 的 LSP4IJ 模板服务器（一个用户自定义的 "Vue.js Language Server"，映射 `*.vue`），请在 **Settings | Languages & Frameworks | Language Servers** 中禁用；使用桥接的是本插件自己的 `vue-language-server` 条目。

## 功能特性

* 对 Go、`go.mod`、`go.work`、PHP、Python 和 Lua 的**语法高亮**，附带配色方案页、可由用户覆盖的颜色、注释切换和括号匹配。
* 通过语言服务器提供**补全**、诊断、悬停提示、导航、引用、重命名、格式化、签名帮助、代码折叠、结构视图和调用层次（以各服务器实际实现的能力为限）。
* 面向 Go 和 PHP 的**用法计数 inlay hints**（`在用 N`，显示在函数、方法、结构体/类型、类/接口/trait/枚举以及常量的声明上方）；点击提示即可显示用法。使用稳定的 `InlayModel` API 实现。
* **Go/PHP 附加功能：**函数调用与声明使用相同颜色、Go/PHP 代码样式页接入 Reformat Code、Go 运行/测试配置和 Delve 调试、Go 模块与 Composer `vendor/` 的 External Libraries。
* **所有支持语言内置彩虹括号：**无需安装 Rainbow Brackets Lite。一个不依赖语言服务的注解器用各语言自己的词法分析器扫描文件，把 `()`、`[]`、`{}`（以及 Vue 的 `{{ }}`）按嵌套深度配对，并循环使用 7 种随主题适配的颜色；字符串和注释中的括号会被忽略。支持 Go、`go.mod`、`go.work`、PHP、Python、Lua、Vue 以及 JavaScript / TypeScript，并会覆盖语义 token 的括号颜色。若恰好安装了 Rainbow Brackets Lite，可选的 `rainbow-brackets.xml` 仍会向它提供括号对。
* **Web 附加功能：**通过独立的 LSP4IJ 服务器提供 JS/TS/Vue 语言服务；当缺少 Node.js、服务器模块或 Vue tsdk 时，会显示可操作的配置提示横幅。
* 为 Go、`go.mod`、`go.work`、PHP、Python 和 Lua 提供**文件图标**。

## 环境要求

* **Go**：Go 工具链和 [gopls](https://pkg.go.dev/golang.org/x/tools/gopls)（`go install golang.org/x/tools/gopls@latest`）；调试需要 [Delve](https://github.com/go-delve/delve)。
* **PHP**：PHP 8.1+ 和 [Intelephense](https://intelephense.com/)（`npm install -g intelephense`）；macOS/Linux 上支持 phpactor；Composer 可选。
* **Python**：Node.js + `npm install -g basedpyright`（或 `npm install -g pyright`）。
* **Lua**：来自 [LuaLS releases](https://github.com/LuaLS/lua-language-server/releases) 的 `lua-language-server`，位于 `PATH`、`%LOCALAPPDATA%\Programs\lua-language-server` 下，或通过 `LUA_LANGUAGE_SERVER` 指定。
* **JavaScript / TypeScript**：`npm install -g typescript@6.0.3 typescript-language-server@6.1.0` 以及 IDE 的 JavaScript 插件。
* **Vue**：Node.js 22.22.2+ 与 `npm install -g @vue/language-server@3.4.1 typescript@6.0.3`（项目本地 `node_modules/typescript` 会自动优先使用）。Vue 语言与 `.vue` 文件类型内置于本插件，无需单独安装 Vue 插件。如果同时安装了官方 Vue 插件或 Vue Lite，请停用它（或停用其中一个 Vue 服务器）以免重复。
* **LSP4IJ**（来自 JetBrains Marketplace）。
* 任意 build 251（2025.1）及以上的基于 IntelliJ 的 IDE。

## 已知限制

* **没有完整的 PSI/类型系统。**Go、PHP、Python 和 Lua 使用扁平的、按括号嵌套的 PSI 树；语义问题由语言服务器回答。不提供完整的重构、代码生成、检查，以及覆盖率/性能分析 UI。
* **依赖语言服务器。**没有服务器时，语法高亮、文件图标和编辑器行为仍可工作，但补全/诊断/导航会降级。
* **Python 语言名为 "Python (Multi Language)"。**这样可以与官方 Python 插件共存；在 PyCharm 中，`.py` 文件使用原生 Python 支持。
* **应停用其他 Vue 插件。**本插件的 Vue 支持使用自己的 `MultiVue` 语言与 `*.vue` 映射；如果同时启用了官方 Vue 插件或 Vue Lite，请停用它们（或停用其中一个 Vue 服务器），以免文件类型与诊断重复。
* **JS/TS 服务是附加的。**JavaScript 插件自带的 TypeScript 服务可能同时运行，因此可能出现重复的诊断/补全。如果不希望如此，请在 LSP4IJ 中禁用其中一个服务器。
* **Vue 服务器版本：**仅支持 3.4.1（混合模式），由插件内置 Node 桥接驱动；2.x 缺少桥接使用的 `tsserver/request` 混合协议，因此不再支持。
* **只有 Go/PHP 有用法计数提示**；其他语言不显示。
* JavaScript/TypeScript 需要 IDE 的 JavaScript 插件；Vue（包括 `.vue` 文件类型与基础高亮）由本插件自带。

## 许可证

Apache-2.0。本代码基于采用 Apache-2.0 许可的 "Go Language Helper" 项目（仅保留署名，不属于本包命名空间）；完整文本请参见项目根目录下的 `LICENSE` 文件。gopls、Go、PHP、Intelephense、phpactor、Delve、basedpyright/pyright、LuaLS、typescript-language-server、Vue language server、Node.js 以及各 IDE 插件均为独立项目，各自采用不同的许可证，不随本插件再分发。

* `icons/go.svg` 中的 Go gopher 是由 Renée French 创作的 Go gopher，采用 Creative Commons Attribution 3.0 License 许可；来源：<https://golang.google.cn/images/favicon-gopher.svg>。
