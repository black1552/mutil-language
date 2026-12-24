# Publishing Multi Language to JetBrains Marketplace

English | [简体中文](PUBLISHING.zh-CN.md)

This document is the checklist for putting the plugin on
[JetBrains Marketplace](https://plugins.jetbrains.com/). Nothing here is automatic except the
upload script; the account, the vendor page and the review stay with the owner.

## 1. Account and vendor (one-time)

1. Log in at <https://plugins.jetbrains.com/> with a JetBrains account.
2. Open **Author Dashboard** and create a **Vendor** (for this project the vendor name is
   `Multi Language`; use the real contact e-mail in the vendor profile).
3. Add the plugin: **Add new plugin** → upload form. The first upload creates a draft that
   the owner can submit for review.
4. Create a **permanent token** at <https://plugins.jetbrains.com/author/me/tokens> and keep it
   locally; never commit it.

## 2. Build the upload artifact

```bat
set JAVA_HOME=C:\Users\black\.jdks\temurin-21.0.13.1
gradlew.bat buildPlugin
rem -> build\distributions\multi-language-0.3.0.zip
```

The plugin descriptor must satisfy the Marketplace rules:

- `<id>io.github.black1552.multilanguage</id>` and a unique name (`Multi Language`);
- `since-build` 251 (2025.1) with no `until-build`, see `gradle.properties`;
- `<vendor>` with a real contact address;
- declared dependency on LSP4IJ (`com.redhat.devtools.lsp4ij`);
- a 40x40 plugin icon at `src/main/resources/META-INF/pluginIcon.svg`;
- a Marketplace description (`docs/DETAIL.md`, `locale/en.json`, `locale/zh.json`).

## 3. Upload (automatic with a token)

```powershell
$env:MARKETPLACE_TOKEN = "<permanent token>"
node scripts/upload-to-marketplace.mjs
# or point at a specific archive:
node scripts/upload-to-marketplace.mjs build/distributions/multi-language-0.3.0.zip
```

The script posts the zip to `https://plugins.jetbrains.com/plugin/uploadPlugin`. A successful
HTTP 200 returns the plugin/update identifiers in the response body. If the plugin does not
exist yet, create it once in the dashboard and upload again (or use the dashboard upload
button for the first version and the script for the following ones).

## 4. Before the review

- Run `gradlew.bat verifyPlugin` against the IDE versions you declare support for.
- Make sure the plugin does not bundle LSP4J, Gson or other libraries that the platform or
  LSP4IJ provide; LSP4IJ owns its LSP4J classloader.
- Confirm the description does not promise features the language servers cannot provide
  (full PSI, deep refactorings, GoLand/PhpStorm parity).
- Keep the Apache-2.0 licence file (`LICENSE`) and the attribution to the Apache-2.0
  `go-language-helper` project from which parts of the Go support are derived.
- Screenshots: attach at least one 1280x800 screenshot of the plugin in action.

## 5. Review and updates

After submission, JetBrains runs automated checks and a human review. Subsequent releases can
be uploaded with the same script; the plugin's version comes from `build.gradle.kts`.
