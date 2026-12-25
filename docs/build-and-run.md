# Building, running and installing

English | [简体中文](build-and-run.zh-CN.md)

## Prerequisites

- **JDK 21, exactly.** `build.gradle.kts` declares `jvmToolchain(21)`, and that is not a
  floor to round up from: `pluginSinceBuild=251` means the plugin must load in 2025.1, whose
  JBR is 21. Java 25 bytecode would fail there with `UnsupportedClassVersionError`, so a
  newer JDK is not an upgrade here - it is a broken build.

  Every JetBrains IDE ships a JBR, but recent ones ship **JBR 25**, which will not satisfy
  the toolchain. Check before trusting one:

  ```bash
  export JAVA_HOME="/c/Program Files/JetBrains/WebStorm 2025.3.2/jbr"
  "$JAVA_HOME/bin/java" -version     # must say 21.x, not 25.x
  ```

  PowerShell:

  ```powershell
  $env:JAVA_HOME = "C:\Program Files\JetBrains\WebStorm 2025.3.2\jbr"
  & "$env:JAVA_HOME\bin\java.exe" -version
  ```

  Gradle only needs *a* JDK 21 somewhere; the JVM that launches Gradle can be any version.
  To stop juggling `JAVA_HOME`, list the JDKs you have once in your **user** Gradle file
  (`~/.gradle/gradle.properties`, not this repo) and Gradle will find the 21 by itself:

  ```properties
  org.gradle.java.installations.paths=C:/Program Files/JetBrains/WebStorm 2025.3.2/jbr
  ```

  In IntelliJ IDEA this is **Settings | Build, Execution, Deployment | Build Tools | Gradle |
  Gradle JVM**.
- **LSP4IJ** installed in whichever IDE will run the plugin (Marketplace: "LSP4IJ"). The
  Gradle sandbox installs it for you; a real IDE does not.
- **Go and gopls** for the plugin to have anything to talk to. The plugin can install gopls
  itself once `go` is present.

## Which IDE is built against

`gradle.properties`:

```properties
platformLocalPath=C:/Program Files/JetBrains/PyCharm 2025.3.1.1
platformType=PC
platformVersion=2025.2.3
```

`platformLocalPath` wins when set: the build uses an IDE already installed, which downloads
nothing and makes `runIde` start that exact IDE. Clear it to have Gradle download
`platformType`/`platformVersion` instead, which is what a CI machine or another contributor
would do (`PC` = PyCharm Community, `IC` = IntelliJ IDEA Community).

Compatibility written into the plugin is `pluginSinceBuild=251` with no upper bound, so the
plugin keeps loading after IDE updates instead of being disabled by every release.

## Commands

```bash
./gradlew buildPlugin   # build/distributions/multi-language-0.4.1.zip
./gradlew runIde        # sandbox IDE with this plugin + LSP4IJ preinstalled
./gradlew test          # lexer tests
./gradlew verifyPlugin  # JetBrains plugin verifier (downloads IDEs to verify against)
```

## Testing in the sandbox (fastest loop)

```bash
./gradlew runIde
```

This starts the IDE from `platformLocalPath` with an isolated config in
`.intellijPlatform/sandbox/`, so your real IDE settings are untouched, and with LSP4IJ already
installed. Then:

1. Open a Go project. `examples/hello/` in this repository is a minimal module kept
   for exactly this purpose.
2. `main.go` should have the Go icon, coloured keywords and working **Ctrl+/**.
3. If gopls is missing you get a notification with an **Install gopls** button.
4. Check **View | Tool Windows | LSP Consoles**: `gopls` should be listed and *started*.
5. Try completion, **Ctrl+B** on a symbol, **Ctrl+Alt+L** (formats with gofmt), the structure
   view, and hover.

Stop the IDE to end the Gradle task.

## Installing into your real PyCharm

1. Install **LSP4IJ** first: **Settings | Plugins | Marketplace**, search `LSP4IJ`, install.
   Without it this plugin will not enable, because it declares a hard dependency.
2. `./gradlew buildPlugin`.
3. **Settings | Plugins | ⚙ | Install Plugin from Disk...** and pick
   `build/distributions/multi-language-0.4.1.zip`.
4. Restart the IDE.
5. Configure, if anything needs configuring, in **Settings | Languages & Frameworks | Go**.

To truly bundle it with an installation instead, for example to hand someone a preconfigured
IDE, unzip the distribution into the IDE's `plugins` directory
(`C:\Program Files\JetBrains\PyCharm 2025.3.1.1\plugins\`) so that
`plugins/multi-language/lib/*.jar` exists, and do the same with the LSP4IJ zip. That
directory is normally write-protected, and IDE updates will not carry the plugin forward, so
install-from-disk is the better default.

## Publishing later

`buildPlugin` already produces a Marketplace-shaped zip. For an actual upload you would add
`signPlugin`/`publishPlugin` configuration and a `PRIVATE_KEY`/`PUBLISH_TOKEN`, and run
`verifyPlugin` first, because the Marketplace runs the same verifier.
