package io.github.black1552.golang.settings

import com.intellij.openapi.options.BoundSearchableConfigurable
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.components.JBLabel
import com.intellij.ui.dsl.builder.Align
import com.intellij.ui.dsl.builder.COLUMNS_LARGE
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.columns
import com.intellij.ui.dsl.builder.panel
import io.github.black1552.golang.lsp.GoToolchain
import io.github.black1552.golang.lsp.GoplsInstaller
import io.github.black1552.golang.lsp.GoplsService

class GoConfigurable : BoundSearchableConfigurable(
    "Go",
    "io.github.black1552.golang.settings",
    "io.github.black1552.golang.settings",
) {

    private val settings = GoSettings.getInstance()
    private val detectedLabel = JBLabel()

    override fun createPanel(): DialogPanel {
        refreshDetectedLabel()

        return panel {
            row {
                checkBox("Enable the gopls language server")
                    .bindSelected(settings::enabled)
                    .comment("Requires the LSP4IJ plugin. Go features are provided by gopls over LSP.")
            }

            row {
                checkBox("Report gopls errors in the LSP console instead of notifications")
                    .bindSelected(settings::reportGoplsErrorsInLog)
                    .comment(
                        "gopls has no package metadata for the standard library's " +
                            "<code>builtin.go</code>, so opening it - where go to definition on " +
                            "<code>string</code> or <code>len</code> lands - otherwise raises a " +
                            "balloon per request. Read them in <b>View | Tool Windows | LSP " +
                            "Consoles</b>. Applied once, on opening a Go project.",
                    )
            }

            row {
                checkBox("Hide LSP4IJ's \"install a language server\" banner in Go files")
                    .bindSelected(settings::suppressLspServerSuggestions)
                    .comment(
                        "That banner offers to build a second gopls server from an LSP4IJ template, " +
                            "which conflicts with the one this plugin runs. Applied once, on opening a " +
                            "Go project; clearing this does not bring the banner back - use LSP4IJ's own " +
                            "settings for that.",
                    )
            }

            group("Toolchain") {
                row("gopls executable:") {
                    textField()
                        .bindText(settings::goplsPath)
                        .columns(COLUMNS_LARGE)
                }.rowComment("Leave empty to look on the PATH, then in GOBIN and GOPATH/bin.")

                row("go executable:") {
                    textField()
                        .bindText(settings::goPath)
                        .columns(COLUMNS_LARGE)
                }.rowComment("Used to install gopls and to put the Go toolchain on the server's PATH.")

                row("Extra gopls arguments:") {
                    textField()
                        .bindText(settings::goplsArguments)
                        .columns(COLUMNS_LARGE)
                }.rowComment("For example: -rpc.trace -logfile=auto")

                row {
                    cell(detectedLabel)
                }
                row {
                    button("Install or Update gopls") {
                        GoplsInstaller.install(ProjectManager.getInstance().openProjects.firstOrNull())
                    }
                    button("Re-detect") {
                        GoToolchain.dropCaches()
                        refreshDetectedLabel()
                    }
                }
            }

            group("gopls options") {
                row {
                    checkBox("Complete unimported packages")
                        .bindSelected(settings::completeUnimported)
                }
                row {
                    checkBox("Fill function arguments on completion (usePlaceholders)")
                        .bindSelected(settings::usePlaceholders)
                }
                row {
                    checkBox("Run staticcheck analyses")
                        .bindSelected(settings::staticcheck)
                }
                row {
                    checkBox("Format with gofumpt")
                        .bindSelected(settings::gofumpt)
                }
                row {
                    checkBox("Semantic highlighting")
                        .bindSelected(settings::semanticTokens)
                }
                row {
                    checkBox("Inlay hints (parameter names, inferred types, ...)")
                        .bindSelected(settings::inlayHints)
                }
            }

            collapsibleGroup("Advanced") {
                row {
                    textArea()
                        .bindText(settings::customSettingsJson)
                        .align(Align.FILL)
                        .applyToComponent { rows = 8 }
                }.rowComment(
                    "Raw JSON merged into the gopls settings, overriding the options above. " +
                        "See https://github.com/golang/tools/blob/master/gopls/doc/settings.md",
                )
            }
        }
    }

    override fun apply() {
        super.apply()
        GoToolchain.dropCaches()
        refreshDetectedLabel()
        GoplsService.restartAll()
    }

    private fun refreshDetectedLabel() {
        val gopls = GoToolchain.findGopls()?.toString() ?: "not found"
        val go = GoToolchain.findGo()?.toString() ?: "not found"
        detectedLabel.text = "<html>Detected gopls: <b>$gopls</b><br/>Detected go: <b>$go</b></html>"
    }
}
