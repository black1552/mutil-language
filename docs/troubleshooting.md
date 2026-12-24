# Troubleshooting

English | [简体中文](troubleshooting.zh-CN.md)

## The build fails with "Unresolved reference 'redhat'" (Turkish locale)

Symptom: the compile cannot see any LSP4IJ class, and the log contains

```
Unable to read descriptor [plugin.xml] from [...lsp4ij-0.21.0.jar]
[org.jetbrains.intellij.platform] Unknown input: ...com.redhat.devtools.lsp4ij-0.21.0
```

Cause: the IntelliJ plugin-structure library lowercases entry names such as `META-INF` when
it looks for `plugin.xml` inside a plugin jar. In a Turkish locale, lowercasing `I` produces
a dotless `ı`, so `META-INF` never matches `meta-inf`, the descriptor is "not found", and the
dependency is silently dropped from the compile classpath.

Fix, already applied in `gradle.properties`:

```properties
org.gradle.jvmargs=... -Duser.language=en -Duser.country=US
```

If it reappears after a Gradle daemon restart, run `./gradlew --stop` first, because a daemon
started earlier keeps its old JVM arguments. This affects only the build JVM; the IDE and the
plugin keep the user's locale.

## The plugin will not enable

"Plugin 'Multi Language' requires plugin 'com.redhat.devtools.lsp4ij' to be installed."
Install **LSP4IJ** from the Marketplace and restart. The dependency is deliberate. Without
LSP4IJ there would be colouring and nothing else.

## `Cannot run program "gopls"` while gopls is clearly installed

Symptom: a stream of `ProcessNotCreatedException: Cannot run program "gopls"` errors, an
"IDE error occurred" balloon, and notifications titled **Go Language Server**, while
`Tools | Go` and the LSP console show the plugin's own server running normally.

The tell is the command in the stack trace: the plugin **always** launches gopls by absolute
path, and logs it:

```
INFO - io.github.black1552.golang.lsp.GoplsConnectionProvider - Starting gopls: C:\Users\...\go\bin\gopls.exe
```

An error naming the bare program `gopls` therefore comes from a *different* server: an
LSP4IJ **user-defined** server, usually created earlier from LSP4IJ's *Go Language Server*
template (`gopls -mode=stdio`). That template resolves gopls through `PATH` only, so it fails
on any machine where `go`/`gopls` are installed but not on the `PATH`, which is exactly the case this
plugin exists to handle. Both servers are mapped to `.go`, so every code action, code lens
and hover is requested twice and the template's half fails.

Fix: delete the duplicate.

1. **Settings | Languages & Frameworks | Language Servers** (the LSP4IJ panel, *not*
   the plugin's **Go** panel).
2. Select the user-defined **Go Language Server** entry and remove it with `-`.
3. Apply. The plugin's own `gopls` entry is the one to keep; it is contributed by a plugin
   rather than by hand, so it has no `-` button.

There is no supported way for a plugin to remove another plugin's user-defined server, so this
step is manual and one-off. Installing this plugin *instead of* the LSP4IJ template is the
intended setup.

### Stop the banner that offers to create it again

The duplicate above normally starts with an LSP4IJ banner across the top of every `.go`
editor:

```
*.go files are supported by language servers (LSP4IJ)   Install Go Language Server   Install Harper   Dismiss
```

Clicking *Install Go Language Server* opens LSP4IJ's **New Language Server** dialog
pre-filled with `gopls -mode=stdio` - which is exactly the broken duplicate. Close that dialog
without saving and click **Dismiss** at the end of the banner instead. The link often sits
off the right edge: widen the editor or the window to reach it.

Dismissing writes `lsp.install.server.notification.disabled=true` into the application's
`PropertiesComponent` (`<config>/options/other.xml`) and the banner never returns - for any
language, not just Go, so it is worth knowing that is what the button does.

The banner appears even while this plugin's gopls is running because LSP4IJ only checks
*user-defined* servers when deciding whether a template is already covered: it compares each
definition's `templateId`, which only servers created from a template have. A server
contributed by a plugin - like this one - is invisible to that test, so the suggestion keeps
being offered.

Because that suggestion leads users straight into a broken duplicate, the plugin now dismisses
the banner for them: `GoStartupActivity` writes the same flag on opening a Go project. Two
things bound it.

It is written **once**. If the key already has a value - because the user dismissed the banner
themselves, or deliberately turned it back on - the plugin leaves it alone. Opening the next Go
project must not undo a choice the user made.

It is **opt-out**, from *Settings | Languages & Frameworks | Go*. Unticking it stops the plugin
writing the flag on future projects; it does not restore a banner already dismissed, which is
LSP4IJ's state to restore, not ours.

The flag is application wide, so this does also silence LSP4IJ's suggestions for other
languages. That is a deliberate trade: a duplicate Go server breaks Go support outright, while
the cost is a suggestion banner for languages the user can still configure by hand in LSP4IJ.

## Go files are coloured, but there is no completion or navigation

Check in this order:

1. **Settings | Languages & Frameworks | Go**. Does the *Detected gopls* line show a path?
   If not, install it from that panel or set the path explicitly.
2. **View | Tool Windows | LSP Consoles**. Is `gopls` listed and started? The *Log* tab
   carries the server's stderr.
3. Is the file inside a module? gopls needs a `go.mod` above the file, or a `go.work`.
   Opening a single stray `.go` file gives it very little to work with.
4. Add `-rpc.trace` to *Extra gopls arguments* and watch the traffic in the LSP console.

## gopls starts and then fails on everything

Almost always a `PATH` problem: gopls shells out to `go`, and an IDE started from a shortcut
may not have the shell's `PATH`. The plugin prepends the directory of the discovered `go` to
the server's `PATH`, so setting *go executable* explicitly in settings fixes this case. After
changing it, use *Tools | Go | Restart gopls Language Server*.

## Formatting does nothing

Formatting is `textDocument/formatting` handled by gopls. It reformats the whole file with
`gofmt` (or `gofumpt` when that option is on). If it does nothing, the file probably does not
parse, so look for red diagnostics first.

## Changing settings seems to have no effect

Settings are pushed with `workspace/didChangeConfiguration` when the dialog is applied, and
the server is restarted as well. If a specific gopls option seems ignored, check the spelling
against <https://github.com/golang/tools/blob/master/gopls/doc/settings.md>. Options set
through the **Advanced** JSON box are passed through verbatim and invalid JSON is ignored
with only a log warning.

## "Cannot snapshot output property 'instrumentedOutput'"

A second Gradle build (usually one started by the IDE's Gradle sync) is touching `build/` at
the same time. `./gradlew --stop`, then rebuild.

## The sandbox IDE complains about a licence

`runIde` starts whatever `platformLocalPath` points at. If that is a PyCharm *Pro* install
with an expired trial, the sandbox inherits that state. Either point `platformLocalPath` at a
free IDE, or clear it so Gradle downloads PyCharm Community (`platformType=PC`) instead.
