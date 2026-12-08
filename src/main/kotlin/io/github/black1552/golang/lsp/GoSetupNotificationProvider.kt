package io.github.black1552.golang.lsp

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotificationProvider
import com.intellij.ui.EditorNotifications
import io.github.black1552.golang.settings.GoConfigurable
import io.github.black1552.golang.settings.GoSettings
import java.util.function.Function
import javax.swing.JComponent

/**
 * A banner across the top of a Go file when, and only when, something is actually missing.
 *
 * The startup notification fires once per project open and is easy to miss or dismiss; a file
 * opened an hour later says nothing. This is the same information where the user is looking.
 *
 * Deliberately not LSP4IJ's "a language server is available for *.go" banner, which offers to
 * build a second gopls from a template and shows even when gopls is already running. This one
 * disappears the moment gopls can be found.
 */
class GoSetupNotificationProvider : EditorNotificationProvider {

    override fun collectNotificationData(
        project: Project,
        file: VirtualFile,
    ): Function<in FileEditor, out JComponent?>? {
        val settings = GoSettings.getInstance()
        if (!settings.enabled || settings.suppressMissingGoplsWarning) return null
        if (!isGoFile(file)) return null
        if (GoToolchain.findGopls() != null) return null

        val goFound = GoToolchain.findGo() != null
        return Function { editor -> banner(project, editor, goFound, settings) }
    }

    private fun banner(
        project: Project,
        editor: FileEditor,
        goFound: Boolean,
        settings: GoSettings,
    ): JComponent {
        val panel = EditorNotificationPanel(editor, EditorNotificationPanel.Status.Warning)
        panel.text = if (goFound) {
            "Go completion, navigation and diagnostics need the gopls language server."
        } else {
            "No Go toolchain found. gopls is installed with the go command."
        }

        if (goFound) {
            panel.createActionLabel("Install gopls") {
                GoplsInstaller.install(project)
            }
        } else {
            panel.createActionLabel("Install Go...") {
                BrowserUtil.browse("https://go.dev/dl/")
            }
        }
        panel.createActionLabel("Settings...") {
            ShowSettingsUtil.getInstance().showSettingsDialog(project, GoConfigurable::class.java)
        }
        panel.createActionLabel("Dismiss") {
            settings.suppressMissingGoplsWarning = true
            EditorNotifications.getInstance(project).updateAllNotifications()
        }
        return panel
    }

    private fun isGoFile(file: VirtualFile): Boolean =
        file.extension == "go" || file.name == "go.mod" || file.name == "go.work"
}
