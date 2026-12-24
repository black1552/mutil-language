package io.github.black1552.web

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorManagerEvent
import com.intellij.openapi.fileEditor.FileEditorManagerListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.StatusBar
import com.intellij.openapi.wm.StatusBarWidget
import com.intellij.openapi.wm.StatusBarWidgetFactory
import com.intellij.ui.components.JBLabel
import com.intellij.util.Consumer
import com.intellij.util.ui.JBUI
import com.redhat.devtools.lsp4ij.LanguageServerManager
import com.redhat.devtools.lsp4ij.ServerStatus
import io.github.black1552.compat.FileEditorManagerCompat
import kotlinx.coroutines.CoroutineScope
import java.awt.BorderLayout
import java.awt.Component
import java.awt.event.MouseEvent
import javax.swing.JPanel

/**
 * 状态栏里的语言服务提示，对应 WebStorm 状态栏右下角的“当前文件上运行的语言服务”弹窗。
 *
 * 例如打开 `.vue` 文件并启动成功后，状态栏会显示：
 *
 *     Vue 3.4.1 + TS 5.6.3
 *
 * 点击后弹出当前文件上运行的服务清单，例如：
 *
 *     当前文件上运行的语言服务：
 *     - Vue 3.4.1 + TypeScript 5.6.3（Volar 混合模式 + 项目 TypeScript）
 *     - TypeScript 6.1.0 语言服务（JS 与 TS 共用）
 *
 * 状态从 LSP4IJ 的 [LanguageServerManager.getServerStatus] 实时读取；服务器启动成功后，
 * [WebLanguageClient.handleServerStatusChanged] 会通过 [WebServiceEvents] 触发刷新。
 */
class WebLanguageStatusBarWidgetFactory : StatusBarWidgetFactory {

    override fun getId(): String = WEB_WIDGET_ID

    override fun getDisplayName(): String = "Multi Language: Running Language Services"

    override fun isAvailable(project: Project): Boolean = !project.isDisposed

    override fun isEnabledByDefault(): Boolean = true

    override fun canBeEnabledOn(statusBar: StatusBar): Boolean = true

    /** 2026.3 的 StatusBarWidgetsManager 会调用这个重载。 */
    override fun createWidget(project: Project, scope: CoroutineScope): StatusBarWidget =
        WebLanguageStatusBarWidget(project)

    /** 兼容较早的 IDE（2025.1 基线）：它们调用单参数重载。 */
    override fun createWidget(project: Project): StatusBarWidget = WebLanguageStatusBarWidget(project)
}

private const val WEB_WIDGET_ID: String = "io.github.black1552.web.languageServices"

private class WebLanguageStatusBarWidget(private val project: Project) :
    StatusBarWidget, StatusBarWidget.TextPresentation {

    private var statusBar: StatusBar? = null
    private var disposed = false

    @Volatile
    private var shortText: String = ""

    @Volatile
    private var serviceLines: List<String> = emptyList()

    override fun ID(): String = WIDGET_ID

    override fun getPresentation(): StatusBarWidget.WidgetPresentation = this

    override fun install(statusBar: StatusBar) {
        this.statusBar = statusBar
        val connection = project.messageBus.connect(this)
        connection.subscribe(
            FileEditorManagerListener.FILE_EDITOR_MANAGER,
            object : FileEditorManagerListener {
                override fun selectionChanged(event: FileEditorManagerEvent) {
                    refresh()
                }

                override fun fileOpened(source: FileEditorManager, file: VirtualFile) {
                    refresh()
                }

                override fun fileClosed(source: FileEditorManager, file: VirtualFile) {
                    refresh()
                }
            },
        )
        connection.subscribe(WebServiceEvents.TOPIC, WebServiceListener { refresh() })
        refresh()
    }

    override fun dispose() {
        disposed = true
        statusBar = null
    }

    override fun getText(): String = shortText

    override fun getAlignment(): Float = Component.CENTER_ALIGNMENT

    override fun getTooltipText(): String =
        if (serviceLines.isEmpty()) "Multi Language 语言服务" else "点击查看当前文件上运行的语言服务"

    override fun getClickConsumer(): Consumer<MouseEvent> = Consumer { event -> showPopup(event?.component) }

    private fun refresh() {
        if (disposed) return
        val display = computeDisplay()
        shortText = display.short
        serviceLines = display.lines
        ApplicationManager.getApplication().invokeLater {
            if (!disposed && !project.isDisposed) statusBar?.updateWidget(WIDGET_ID)
        }
    }

    private data class Display(val short: String, val lines: List<String>)

    private fun computeDisplay(): Display {
        val file = currentFile() ?: return Display("", emptyList())
        val extension = file.extension?.lowercase() ?: ""
        val manager = LanguageServerManager.getInstance(project)
        val lines = ArrayList<String>()
        var short = ""

        fun statusOf(serverId: String): ServerStatus? = runCatching { manager.getServerStatus(serverId) }.getOrNull()
        fun suffix(status: ServerStatus?): String = when (status) {
            ServerStatus.started -> ""
            ServerStatus.starting -> " · 启动中…"
            ServerStatus.stopping -> " · 停止中…"
            else -> " · 未启动"
        }
        fun isActive(status: ServerStatus?): Boolean =
            status == ServerStatus.started || status == ServerStatus.starting

        val isVue = extension == "vue"
        val isTypeScriptOrJavaScript = extension in setOf("ts", "tsx", "mts", "cts", "js", "jsx", "mjs", "cjs")

        if (isVue) {
            val vue = WebToolchain.findVueLanguageServer()
            val vueStatus = statusOf(VUE_LANGUAGE_SERVER_ID)
            val tsdk = WebToolchain.findTypeScriptLib(project.basePath)
            val tsVersion = tsdk?.let { WebToolchain.typeScriptVersion(it) }
            val vueVersion = vue?.version ?: "?"
            val vuePart = buildString {
                append("Vue $vueVersion")
                if (tsVersion != null) append(" + TypeScript $tsVersion")
                append(suffix(vueStatus))
            }
            lines.add(vuePart)
            short = buildString {
                append("Vue $vueVersion")
                if (tsVersion != null) append(" + TS $tsVersion")
                append(suffix(vueStatus))
            }

            val tsStatus = statusOf(TYPESCRIPT_LANGUAGE_SERVER_ID)
            if (isActive(tsStatus)) {
                val tsServer = WebToolchain.findTypeScriptLanguageServer()
                    ?.let { WebToolchain.versionOfScript(it) }
                val name = if (tsServer != null) "TypeScript $tsServer 语言服务" else "TypeScript/JavaScript 语言服务"
                lines.add("$name（JS 与 TS 共用）" + suffix(tsStatus))
            }
        } else if (isTypeScriptOrJavaScript) {
            val tsStatus = statusOf(TYPESCRIPT_LANGUAGE_SERVER_ID)
            val tsServer = WebToolchain.findTypeScriptLanguageServer()
                ?.let { WebToolchain.versionOfScript(it) }
            val tsVersion = WebToolchain.findTypeScriptLib(project.basePath)
                ?.let { WebToolchain.typeScriptVersion(it) }
            val serverName = if (tsServer != null) "TypeScript $tsServer" else "TypeScript/JavaScript 语言服务"
            lines.add(
                serverName + (if (tsVersion != null) " + TypeScript $tsVersion" else "") +
                    "（JS 与 TS 共用）" + suffix(tsStatus),
            )
            short = serverName + suffix(tsStatus)
        } else {
            // 其它由本插件提供语言服务的文件：仅在其服务已启动时显示，避免无关文件出现空提示。
            val name = file.name.lowercase()
            val other = when {
                extension == "go" || name == "go.mod" || name == "go.work" -> "Go gopls" to "gopls"
                extension == "php" -> "PHP Intelephense" to "php-language-server"
                extension == "py" || extension == "pyi" -> "Python basedpyright" to "python-language-server"
                extension == "lua" -> "Lua LuaLS" to "lua-language-server"
                else -> null
            }
            if (other != null) {
                val status = statusOf(other.second)
                if (isActive(status)) {
                    lines.add(other.first + suffix(status))
                    short = other.first + suffix(status)
                }
            }
        }
        return Display(short, lines)
    }

    private fun currentFile(): VirtualFile? {
        val manager = FileEditorManagerCompat.getInstance(project)
        return manager.selectedFiles.firstOrNull() ?: manager.selectedTextEditor?.virtualFile
    }

    private fun showPopup(anchor: Component?) {
        val target = anchor ?: statusBar?.component ?: return
        if (disposed) return
        val html = buildString {
            append("<html><b>当前文件上运行的语言服务：</b>")
            if (serviceLines.isEmpty()) {
                append("<br/>（当前文件没有已启动的语言服务）")
            } else {
                for (line in serviceLines) {
                    append("<br/>- ")
                    append(escapeHtml(line))
                }
            }
            append("</html>")
        }
        val panel = JPanel(BorderLayout()).apply {
            border = JBUI.Borders.empty(10, 12)
            add(JBLabel(html), BorderLayout.CENTER)
        }
        val popup = JBPopupFactory.getInstance()
            .createComponentPopupBuilder(panel, null)
            .setResizable(false)
            .setMovable(false)
            .setRequestFocus(true)
            .setTitle("Multi Language")
            .createPopup()
        popup.showUnderneathOf(target)
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private companion object {
        const val WIDGET_ID: String = WEB_WIDGET_ID
    }
}
