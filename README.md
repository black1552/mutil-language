# Multi Language

English | [简体中文](README.zh-CN.md)

**Multi Language** (`io.github.black1552.multilanguage`) is an IntelliJ Platform plugin that
adds lightweight language support to IntelliJ-based IDEs that do not already provide it:

- **Go**, **PHP**, **Python** and **Lua** — file types, syntax highlighting, editor behaviour,
  colour settings pages and language servers;
- **JavaScript**, **TypeScript** (including JSX/TSX) — language services attached to the
  IDE's JavaScript plugin languages. **Vue** — a built-in Vue single-file component language
  (file type, highlighting and language service), with no separate Vue plugin needed.

One plugin, one installation, no manual language-server configuration in the normal case.
The full description, requirements and limitations live in [docs/DETAIL.md](docs/DETAIL.md).

## Features at a glance

- **Go** — syntax highlighting, comments, braces, live templates, run/test configurations
  (`go run`/`build`/`test`/`vet`) with gutter icons, `gofmt`/`goimports`, Go module cache in
  External Libraries, and Delve debugging through the Debug Adapter Protocol.
- **PHP** — syntax highlighting, comments, braces, and code intelligence through
  [Intelephense](https://intelephense.com/) (phpactor is supported on macOS/Linux).
- **Python** — syntax highlighting, comments, braces, colour settings page and code
  intelligence through [basedpyright](https://github.com/DetachHead/basedpyright)
  (`basedpyright-langserver`) or pyright (`pyright-langserver`). Registered as
  **Python (Multi Language)** with its own language id so it coexists with the official
  Python plugin in PyCharm instead of conflicting over the `Python` id.
- **Lua** — syntax highlighting, comments, braces, colour settings page and code
  intelligence through [LuaLS](https://github.com/LuaLS/lua-language-server)
  (`lua-language-server`).
- **JavaScript / TypeScript** — language services from
  [typescript-language-server](https://github.com/typescript-language-server/typescript-language-server)
  attached to the JavaScript plugin's `JavaScript`, `ECMAScript 6`, `TypeScript` and
  `TypeScript JSX` languages, so plain `.js`, `.jsx`, `.ts` and `.tsx` files all get LSP
  features (completion, diagnostics, hover, definition, references, rename, formatting…).
- **Vue** — a built-in Vue single-file component language provided by this plugin:
  `.vue` file type, syntax highlighting for template / `<script>` / `<style>`, comments,
  braces, colour settings page and code intelligence from
  [Vue language server](https://github.com/vuejs/language-tools) 3.4.1 (Volar, hybrid mode).
  The plugin ships a small Node bridge (`web/vueBridge.mjs`) that connects Volar to a
  tsserver loaded with `@vue/typescript-plugin`, so component prop metadata, template
  hover/completion, semantic tokens and template expressions work through LSP4IJ. Vue
  template tags keep the IDE's HTML/JSX colours, while imported components are recognised
  and coloured (teal); native `<div>` tags are unchanged. Vue script code automatically
  follows JavaScript or TypeScript according to `<script lang="ts">`; imported functions
  (blue), variables/constants (purple italic), components (teal) and types are coloured by
  their declaration kind, and template attribute expressions use the same semantic colours
  (e.g. `:locale="locales[language]"`, `@click="syncMemberPermissions"`). Simple references
  in bound attributes / interpolations that are neither imported nor declared in the Vue
  file get a warning. A status-bar indicator shows the running services (for example
  `Vue 3.4.1 + TS 5.6.3`) and clicking it lists them. Volar uses the project's TypeScript
  (falling back to the global one) and starts together with the TypeScript language service
  (JS and TS share one `typescript-language-server`). No separate Vue plugin is required.
  **Ctrl+B / Go to Declaration** works for imports, script and template references and Vue
  component tags: the bridge answers definition requests directly from the Vue-aware
  tsserver (Volar 3.x hybrid mode delegates these to the TypeScript service).
  If the official Vue plugin or the third-party **Vue Lite** plugin is also enabled,
  disable it (or one of the Vue servers) to avoid duplicate `.vue` handling.
- **Clickable usage counts** above Go and PHP declarations (`在用 N`), implemented with the
  platform's stable `InlayModel` API (no deprecated or experimental inlay API usage);
  clicking shows the usages.
- **Code intelligence** for all mapped languages through
  [LSP4IJ](https://plugins.jetbrains.com/plugin/23257-lsp4ij): completion, diagnostics,
  hover, go to definition, references, rename, formatting, signature help, folding,
  structure view, call hierarchy and inlay hints as far as each server implements them.
- **Go/PHP extras** — function calls share the declaration colour, Go/PHP code style pages
  wired to Reformat Code, Composer/Go module External Libraries, and Go debugging.
- **Built-in rainbow brackets for every supported language** — no Rainbow Brackets Lite
  installation or configuration needed: bracket pairs in Go, `go.mod`, `go.work`, PHP,
  Python, Lua, Vue (template `{{ ... }}`, `<script>` and `<style>` brackets) and
  JavaScript / TypeScript are coloured by nesting depth, cycling through 7 theme-aware
  colours. The effect works out of the box and is enforced over language-server semantic
  colours. If Rainbow Brackets Lite is also installed, this plugin still contributes
  bracket pairs to it for compatibility.
- File icons that stay legible at 16 × 16 for Go, `go.mod`, `go.work`, PHP, Python and Lua.

## Requirements

- **Go**: a Go toolchain and `gopls` (`go install golang.org/x/tools/gopls@latest`); Delve
  for debugging.
- **PHP**: a PHP runtime (8.1+) and `intelephense` (`npm install -g intelephense`);
  phpactor is supported on macOS/Linux.
- **Python**: Node.js and `basedpyright` (`npm install -g basedpyright`); `pyright`
  (`npm install -g pyright`) is used as a fallback if basedpyright is absent.
- **Lua**: `lua-language-server` from [LuaLS releases](https://github.com/LuaLS/lua-language-server/releases)
  (installed at `%LOCALAPPDATA%\Programs\lua-language-server`, on `PATH`, or pointed to by
  the `LUA_LANGUAGE_SERVER` environment variable).
- **JavaScript / TypeScript**: `npm install -g typescript@6.0.3 typescript-language-server@6.1.0`
  and an IDE with the JavaScript plugin available (bundled in IntelliJ IDEA / WebStorm).
- **Vue**: Node.js 22.22.2+ and `npm install -g @vue/language-server@3.4.1 typescript@6.0.3`.
  A project-local `node_modules/typescript` is used automatically when present (recommended;
  it is what `Vue 3.4.1 + TypeScript 5.6.3` shows in the status bar). The plugin provides the
  Vue language and `.vue` file type itself; **no separate Vue plugin is required**. If the
  official Vue plugin or Vue Lite is also installed, disable it (or one of the Vue servers)
  to avoid duplicates.
- **LSP4IJ** — installed automatically from the Marketplace; install it first when
  installing from disk.
- An IntelliJ-based IDE from build 251 (2025.1) onwards.
- **JDK 21** to build the plugin.

## Build

The build targets the IDE configured by `platformLocalPath` in `gradle.properties` (clear
it to download the IDE instead). JDK 21 is required.

```bat
gradlew.bat buildPlugin
```

The plugin zip is written to `build/distributions/multi-language-<version>.zip`.

## Install

- **Settings | Plugins | ⚙ | Install Plugin from Disk...**, pick the zip, restart the IDE; or
- unzip the distribution into `%APPDATA%\JetBrains\<IDE><version>\plugins\multi-language\`
  and restart.

## Licence

Apache-2.0, based on the Apache-2.0 licensed "Go Language Helper" project (attribution,
not part of this package namespace); see [LICENSE](LICENSE) and [docs/DETAIL.md](docs/DETAIL.md).
