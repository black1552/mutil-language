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
 * 仅当确实缺少某些东西时，才在 Go 文件顶部显示一条横幅。
 *
 * 启动通知在每次打开项目时只触发一次，很容易被忽略或关闭；一小时后再打开的
 * 文件则什么提示也没有。这里把同样的信息放在用户正在看的地方。
 *
 * 刻意不使用 LSP4IJ 的“*.go 有可用的语言服务器”横幅：该横幅会提议根据模板
 * 再构建一个 gopls，而且即使 gopls 已在运行也仍会显示。本横幅一旦能找到 gopls
 * 就立即消失。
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
