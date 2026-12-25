# Multi Language

English | [简体中文](DETAIL.zh-CN.md)

An IntelliJ Platform plugin that adds lightweight language support to IntelliJ-based IDEs
that do not already provide it — for example the free / unified IntelliJ IDEA, PyCharm,
WebStorm, RubyMine, CLion, Rider, DataGrip and Android Studio. Plugin id:
`io.github.black1552.multilanguage`.

## What it does

Multi Language contributes real languages and file types for **Go**, **PHP**, **Python**
and **Lua** and provides the parts a plugin must own itself: syntax highlighting, comment
toggling, brace matching, colours settings pages and file icons. For **JavaScript**,
**TypeScript** it adds language services to the languages provided by the IDE's JavaScript
plugin. **Vue** is provided entirely by this plugin (language, `.vue` file type,
highlighting and language service); no separate Vue plugin is required. Everything
that needs to understand code — completion, diagnostics, navigation, rename, formatting —
is delegated to language servers over the Language Server Protocol through the
[LSP4IJ](https://plugins.jetbrains.com/plugin/23257-lsp4ij) plugin.

| Language | How the language exists | Language server |
| --- | --- | --- |
| Go | `Multi Language` (`Go`, `go.mod`, `go.work`) | gopls |
| PHP | `Multi Language` (`PHP`) | Intelephense (phpactor fallback) |
| Python | `Multi Language` (`MultiPython`, shown as **Python (Multi Language)`) | basedpyright / pyright |
| Lua | `Multi Language` (`Lua`) | LuaLS (`lua-language-server`) |
| JavaScript / TypeScript | IDE's JavaScript plugin (`JavaScript`, `ECMAScript 6`, `TypeScript`, `TypeScript JSX`) | typescript-language-server |
| Vue | `Multi Language` (`MultiVue`; `.vue` file type) | Vue language server 3.4.1 (hybrid bridge) |

## Languages

### Go via gopls

`*.go`, `go.mod` and `go.work` get their own languages, lexers, syntax highlighting,
colour settings pages, commenters, brace matchers and quote handlers. A Go toolchain is
discovered automatically, and if `gopls` is missing the plugin offers to install it. The
Go module cache and `$GOROOT/src` are published as External Libraries; debugging runs
through Delve over the Debug Adapter Protocol.

### PHP via Intelephense

`.php` and `.phtml` get a dedicated language, syntax highlighting, colour settings page,
commenter and brace matcher. Completion, diagnostics, navigation and formatting come from
[Intelephense](https://intelephense.com/), discovered on `PATH` and in Composer's global
binary directory; phpactor is supported on macOS/Linux. Composer `vendor/` directories are
attached as External Libraries.

### Python via basedpyright / pyright

`.py`, `.pyi` and `.pyw` get their own lexer, highlighter, colour settings page, commenter
and brace matcher. Completion, diagnostics and navigation come from
[basedpyright](https://github.com/DetachHead/basedpyright) (`basedpyright-langserver
--stdio`), or from `pyright-langserver` (`pyright`) as a fallback. The server is discovered
on `PATH` and in the npm global prefix.

**Language id:** the language is registered as `MultiPython` and the file type as
"Python (Multi Language)". This is intentional: the official Python plugin (PyCharm,
DataSpell, …) registers the language id `Python`; using a distinct id lets Multi Language
coexist with the official Python plugin instead of registering a second `Python` language
and parser. In an IDE without Python support, `.py` files use our file type and get
basedpyright; in PyCharm the native Python file type/support takes precedence and our
Python language stays idle.

### Lua via LuaLS

`.lua` files get a dedicated lexer/highlighter/colour settings page/commenter/brace
matcher. Code intelligence comes from
[LuaLS](https://github.com/LuaLS/lua-language-server) (`lua-language-server`), discovered
from `LUA_LANGUAGE_SERVER`, `PATH`, `%LOCALAPPDATA%\Programs\lua-language-server` and
common install directories. LuaLS speaks LSP over stdio itself; no `--stdio` flag is
passed.

### JavaScript / TypeScript via typescript-language-server

The IDE's existing JavaScript plugin languages are mapped to
[typescript-language-server](https://github.com/typescript-language-server/typescript-language-server)
(`typescript-language-server --stdio`):

| IntelliJ language | Typical files | LSP languageId |
| --- | --- | --- |
| `JavaScript` | older JS language level | `javascript` |
| `ECMAScript 6` | `.js`, `.jsx` (base language of the JS view provider) | `javascript` |
| `TypeScript` | `.ts`, `.mts`, `.cts` | `typescript` |
| `TypeScript JSX` | `.tsx` | `typescriptreact` |

`ECMAScript 6` is mapped in addition to `JavaScript` because ordinary `.js`/`.jsx` files
report their base language as `ECMAScript 6`; mapping only `JavaScript` would miss them.
`Flow JS` is not mapped (Flow is not TypeScript). Requires the JavaScript plugin; this
service is additive to the JavaScript plugin's own TypeScript service, so both can provide
completion/diagnostics. If duplicates are unwanted, disable the `TypeScript/JavaScript
Language Server` in **Settings | Languages & Frameworks | Language Servers**.

### Vue via Vue language server 3.4.1 (hybrid bridge)

`.vue` files are owned by a language and file type contributed by this plugin itself:
`MultiVue`, shown as **Vue (Multi Language)**, with its own lexer/highlighter for the
template, `<script>` (JS/TS) and `<style>` (CSS) sections, commenter, brace matcher, colour
settings page and icon. Template tag names, attribute names and attribute values reuse the
IDE's HTML/JSX `XML_TAG_NAME` / `XML_ATTRIBUTE_NAME` / `XML_ATTRIBUTE_VALUE` colours, so a
Vue `<div class="...">` matches `div` in JSX.

[@vue/language-server](https://github.com/vuejs/language-tools) **3.4.1** is started in
**hybrid mode** by the plugin's Node bridge (`src/main/resources/web/vueBridge.mjs`, extracted
to the IDE system directory at runtime). Volar 3.x does not run TypeScript itself: it sends
custom `tsserver/request` notifications (`_vue:projectInfo`, `_vue:getComponentMeta`,
`_vue:encodedSemanticClassifications-full`, …) that the editor must forward to a tsserver
loaded with `@vue/typescript-plugin`. The bridge starts both processes, forwards LSP between
LSP4IJ and Volar, relays `tsserver/request` to tsserver and sends `tsserver/response` back,
and mirrors `didOpen`/`didChange`/`didClose` so unsaved Vue edits are analysed. LSP4IJ
itself is unchanged, so no experimental platform API is used.

The **project-local TypeScript** (`node_modules/typescript/lib`) is preferred as `tsdk` and
as the tsserver runtime; without it the global `typescript` install is used. Volar reads the
project's `tsconfig.json` (or `jsconfig.json` for JS projects) via the tsserver project
info. Volar starts together with the TypeScript language server (JS and TS share one
`typescript-language-server`). Install with
`npm install -g @vue/language-server@3.4.1 typescript@6.0.3`; the `@vue/typescript-plugin`
comes as a dependency of `@vue/language-server`.

**No extra Vue plugin needed.** Because the language is `MultiVue` (not the official
`Vue`/`VueLite` ids), this plugin works without the official Vue plugin or Vue Lite. If
either is also enabled, disable it (or one of the Vue servers) to avoid duplicate `.vue`
file types and duplicate Volar diagnostics. The server is mapped both to `MultiVue` and by
the `*.vue` file name pattern.

#### Semantic colours and template reference checks

* **Script mode follows the file**: `<script>` / `lang="js"` / `lang="jsx"` use JavaScript
  keywords only; `lang="ts"` / `lang="tsx"` additionally highlight TypeScript keywords
  (`type`, `interface`, `enum`, `declare`, `readonly`, …) and built-in type names.
* **Semantic tokens** from Volar are mapped by `VueSemanticTokensColorsProvider`:
  `component` → component teal, `function`/`method` → theme function blue, `variable` →
  constant purple italic, `property` → purple, types (`class`/`interface`/`enum`/`type`/
  `typeParameter`/`namespace`) → teal, `parameter`/`enumMember` → their theme colours.
  Vue components used in tags (`<ElConfigProvider>`, `<RouterView>`, imported `.vue`
  components) are recognised dynamically by Volar and coloured distinctly from native
  HTML tags.
* **Imported names** are coloured by `VueImportColorAnnotator`, because TypeScript/Volar
  semantic tokens never cover the import specifiers themselves. It resolves relative
  imports (including `@/` → `src/`), `export * from` / `export { … } from` re-exports and
  package entries, distinguishes `function` (blue), `const`/Pinia store constants (purple
  italic, e.g. `useUserStore`), arrow-function consts (blue), components (`.vue`, icon
  packages, tags), and types; unresolved third-party names fall back to name heuristics.
  The same colour keys are shared with the semantic-token provider, so import ↔ declaration
  ↔ template usage match.
* **Template attributes**: imported/local identifiers inside bound attributes and
  interpolations (`:locale="locales[language]"`, `@click="syncMemberPermissions"`,
  `{{ dimension.label }}`) get the same semantic colours as their declarations.
* **Unresolved reference warnings**: `VueUnresolvedReferenceAnnotator` reports simple
  identifiers/member paths in bound attributes (`:`, `@`, `v-bind`, `v-on`, `v-if`, `v-show`,
  `v-model`, `v-html`, `v-text`, `v-memo`) and interpolations that are neither imported nor
  declared in the `<script setup>` file. `defineProps<{…}>` inline props, `v-for` aliases,
  `v-slot` aliases, `defineModel` variables and common globals are recognised. The check is
  deliberately conservative: files with `defineProps<ExternalType>()` / runtime object props,
  Options API files, and complex expressions (operators, calls, ternaries, object literals)
  are skipped.
* **Status bar**: `WebLanguageStatusBarWidgetFactory` adds a `Vue 3.4.1 + TS 5.6.3` style
  indicator for Vue files (and the TypeScript server for JS/TS files). Clicking lists
  “当前文件上运行的语言服务”, including the TypeScript language server when running.
* **Ctrl+B / Go to Declaration**: Volar 3.4.1 in hybrid mode returns no LSP definition
  results (the TypeScript service owns that feature). The bridge therefore intercepts
  `textDocument/definition` / `declaration` / `typeDefinition` / `implementation` requests
  and answers them from the Vue-aware tsserver (`definition`, `typeDefinition`,
  `implementation` commands), converting its `file`/`start`/`end` results to LSP
  `Location[]`. This covers imported functions/constants, script and template references,
  local declarations, and Vue component tags (`.vue` components and globally registered
  component types).

If you previously added Vue's LSP4IJ template server (a user-defined "Vue.js Language
Server" mapping `*.vue`), disable it in **Settings | Languages & Frameworks | Language
Servers**; the plugin's own `vue-language-server` entry is the one that uses the bridge.

## Features

* **Syntax highlighting** for Go, `go.mod`, `go.work`, PHP, Python and Lua, with colour
  scheme pages, user-overridable colours, comment toggling and brace matching.
* **Completion**, diagnostics, hover, navigation, references, rename, formatting,
  signature help, folding, structure view and call hierarchy through the language servers
  (as far as each server implements them).
* **Usage count inlay hints** for Go and PHP (`在用 N`, above declarations of functions,
  methods, structs/types, classes/interfaces/traits/enums and constants); click the hint to
  show usages. Implemented with the stable `InlayModel` API.
* **Go/PHP extras:** function calls share the declaration colour, Go/PHP Code Style pages
  wired to Reformat Code, Go run/test configurations and Delve debugging, External Libraries
  for Go modules and Composer `vendor/`.
* **Built-in rainbow brackets (all supported languages):** no Rainbow Brackets Lite
  installation is required. A language-server-independent annotator scans each supported
  file with its own lexer, pairs `()`, `[]`, `{}` (and Vue's `{{ }}`) by nesting depth and
  cycles 7 theme-aware colours; string/comment brackets are ignored. It covers Go, `go.mod`,
  `go.work`, PHP, Python, Lua, Vue and JavaScript / TypeScript, and is enforced over
  semantic-token colours. The optional `rainbow-brackets.xml` still contributes bracket
  pairs to Rainbow Brackets Lite when that plugin happens to be installed.
* **Web extras:** JS/TS/Vue language services via separate LSP4IJ servers, with an
  actionable setup banner when Node.js, the server module or the Vue tsdk is missing.
* **File icons** for Go, `go.mod`, `go.work`, PHP, Python and Lua.

## Requirements

* **Go**: Go toolchain and [gopls](https://pkg.go.dev/golang.org/x/tools/gopls)
  (`go install golang.org/x/tools/gopls@latest`); [Delve](https://github.com/go-delve/delve)
  for debugging.
* **PHP**: PHP 8.1+ and [Intelephense](https://intelephense.com/)
  (`npm install -g intelephense`); phpactor supported on macOS/Linux; Composer optional.
* **Python**: Node.js + `npm install -g basedpyright` (or `npm install -g pyright`).
* **Lua**: `lua-language-server` from
  [LuaLS releases](https://github.com/LuaLS/lua-language-server/releases), on `PATH`,
  under `%LOCALAPPDATA%\Programs\lua-language-server`, or via `LUA_LANGUAGE_SERVER`.
* **JavaScript / TypeScript**: `npm install -g typescript@6.0.3 typescript-language-server@6.1.0`
  and the IDE's JavaScript plugin.
* **Vue**: Node.js 22.22.2+ and `npm install -g @vue/language-server@3.4.1 typescript@6.0.3`
  (a project-local `node_modules/typescript` is preferred automatically). The Vue language
  and `.vue` file type are built into this plugin; no separate Vue plugin is required. If
  the official Vue plugin or Vue Lite is also installed, disable it (or one of the Vue
  servers) to avoid duplicates.
* **LSP4IJ** (from the JetBrains Marketplace).
* Any IntelliJ-based IDE from build 251 (2025.1) onwards.

## Known limitations

* **No full PSI/type system.** Go, PHP, Python and Lua use a flat, bracket-nested PSI
  tree; semantic questions are answered by language servers. Full refactorings, code
  generation, inspections, coverage/profiling UIs are not provided.
* **Language-server dependent.** Without the server, syntax highlighting, file icons and
  editor behaviour still work, but completion/diagnostics/navigation degrade.
* **Python language is "Python (Multi Language)".** This keeps coexistence with the
  official Python plugin; in PyCharm, native Python support is used for `.py` files.
* **Other Vue plugins should be disabled.** Our Vue support uses its own `MultiVue`
  language and a `*.vue` mapping; if the official Vue plugin or Vue Lite is enabled too,
  disable it (or one of the Vue servers) to avoid duplicate file types and diagnostics.
* **JS/TS service is additive.** The JavaScript plugin's own TypeScript service may run
  alongside; duplicate diagnostics/completion can occur. Disable one server in LSP4IJ if
  that is unwanted.
* **Vue server version:** 3.4.1 (hybrid mode) via the plugin's built-in Node bridge; 2.x is
  rejected because it lacks the hybrid `tsserver/request` protocol used by the bridge.
* **Only Go/PHP have usage-count hints**; they are not shown for the other languages.
* JavaScript/TypeScript require the IDE's JavaScript plugin; Vue (including its `.vue`
  file type and basic highlighting) is bundled with this plugin.

## Licence

Apache-2.0. The code is based on the Apache-2.0 licensed "Go Language Helper" project
(attribution, not part of this package namespace); see the `LICENSE` file in the project
root for the full text. gopls, Go, PHP, Intelephense, phpactor, Delve, basedpyright/pyright,
LuaLS, typescript-language-server, Vue language server, Node.js and the IDE plugins are
separate projects with their own licences and are not redistributed with this plugin.

* The Go gopher in `icons/go.svg` is the Go gopher by Renée French, licensed under the
  Creative Commons Attribution 3.0 License; source:
  <https://golang.google.cn/images/favicon-gopher.svg>.
