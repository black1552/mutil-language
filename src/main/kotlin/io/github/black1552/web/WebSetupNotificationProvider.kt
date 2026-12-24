package io.github.black1552.web

import com.intellij.ide.BrowserUtil
import com.intellij.lang.Language
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotificationProvider
import com.intellij.ui.EditorNotifications
import java.util.function.Function
import javax.swing.JComponent

/**
 * 当本应服务 JavaScript/TypeScript/Vue 文件的服务器缺失时，在这些文件上显示的横幅
 * （对于 Vue，也包括只安装了不兼容的 3.x 服务器的情况）。
 *
 * 它的存在是为了在不添加菜单动作的情况下也能调用 [WebServerInstaller] 中的后台安装器：
 * 横幅上有 "Install..." 链接，一旦能找到服务器就会消失。
 * 服务器存在时它有意不显示任何内容，也不会替换或禁用
 * JavaScript 插件自带的 TypeScript 服务或 Vue Lite 自带的语言服务器。
 *
 * "Dismiss" 是应用级设置，保存在 [PropertiesComponent] 中，会同时关闭两个横幅；
 * 如果以后添加了动作，安装器仍然可以从该动作调用。
 */
class WebSetupNotificationProvider : EditorNotificationProvider {

    override fun collectNotificationData(
        project: Project,
        file: VirtualFile,
    ): Function<in FileEditor, out JComponent?>? {
        if (PropertiesComponent.getInstance().getBoolean(SUPPRESS_KEY, false)) return null
        val kind = missingServer(project, file) ?: return null
        return Function { editor -> banner(project, editor, kind) }
    }

    private fun missingServer(project: Project, file: VirtualFile): WebServerKind? =
        when (file.extension?.lowercase()) {
            "js", "mjs", "cjs", "jsx", "ts", "mts", "cts", "tsx" ->
                if (WebServerKind.TYPESCRIPT.isInstalled(project)) null else WebServerKind.TYPESCRIPT

            "vue" -> if (WebServerKind.VUE.isInstalled(project)) null else WebServerKind.VUE

            else -> null
        }

    private fun banner(project: Project, editor: FileEditor, kind: WebServerKind): JComponent {
        val panel = EditorNotificationPanel(editor, EditorNotificationPanel.Status.Warning)
        panel.text = message(kind)

        if (WebToolchain.findNode() == null) {
            panel.createActionLabel("Download Node.js...") {
                BrowserUtil.browse("https://nodejs.org/")
            }
        } else {
            panel.createActionLabel("Install...") {
                WebServerInstaller.install(project, kind)
            }
        }
        panel.createActionLabel("Dismiss") {
            PropertiesComponent.getInstance().setValue(SUPPRESS_KEY, true)
            EditorNotifications.getInstance(project).updateAllNotifications()
        }
        return panel
    }

    private fun message(kind: WebServerKind): String = when (kind) {
        WebServerKind.TYPESCRIPT -> when {
            WebToolchain.findNode() == null ->
                "Node.js was not found. Multi Language's TypeScript/JavaScript language server needs " +
                    "Node.js 22.22.2 or newer."

            else ->
                "Multi Language's TypeScript/JavaScript language server is not installed. The IDE's built-in " +
                    "JavaScript and TypeScript support keeps working without it."
        }

        WebServerKind.VUE -> {
            val vue = WebToolchain.findVueLanguageServer()
            val incompatible = if (vue == null) WebToolchain.findVueLanguageServer(allowIncompatible = true) else null
            when {
                WebToolchain.findNode() == null ->
                    "Node.js was not found. Multi Language's Vue language server needs Node.js 22.22.2 or newer."

                incompatible != null ->
                    "@vue/language-server ${incompatible.version ?: "2.x"} is too old for the hybrid-mode bridge. " +
                        "Multi Language needs the 3.4.1 server."

                vue == null ->
                    "Multi Language's Vue language server is not installed."

                else ->
                    "TypeScript is required by Multi Language's Vue language server (tsdk), but was not found."
            }
        }
    }

    private companion object {
        const val SUPPRESS_KEY = "io.github.black1552.web.suppressMissingServerNotification"
    }
}
