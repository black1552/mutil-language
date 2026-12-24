package io.github.black1552.golang.lsp

import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import io.github.black1552.golang.dap.GoDelveDap
import io.github.black1552.golang.deps.GoLibrariesService
import io.github.black1552.golang.settings.GoSettings

/**
 * 在打开 Go 项目时一次性告知用户 gopls 缺失，而不是让用户
 * 自己发现补全悄无声息地失效。
 */
class GoStartupActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        val settings = GoSettings.getInstance()
        if (!settings.enabled) return
        if (!looksLikeGoProject(project)) return

        if (settings.suppressLspServerSuggestions) {
            suppressServerSuggestionBanner()
        }
        GoErrorReporting.sendGoplsErrorsToLog(project)

        // 首次打开时向 LSP4IJ 贡献 Delve DAP 调试适配器，这样用户无需额外设置
        // 就能创建 "Debug Adapter Protocol > Go - Delve" 运行配置。
        GoDelveDap.ensureServerRegistered()

        // External Libraries（Go 模块 / PHP vendor）由 LanguageDetectActivity 为每个项目
        // 刷新；这里只注册 go.mod/go.sum 的变更监听器。
        registerDependencyRefresh(project)

        if (settings.suppressMissingGoplsWarning) return
        if (GoToolchain.findGopls() != null) return

        GoNotifications.goplsNotFound(project)
    }

    /**
     * 在每个 `.go` 文件上，LSP4IJ 都会提议根据它自己的模板创建一个 gopls 服务器。
     * 该服务器与本插件注册的服务器重复，并且是 `Cannot run program "gopls"` 的常见
     * 原因，因为模板只在 PATH 上解析 gopls。
     *
     * 这个标志是 LSP4IJ 自己的 "Dismiss" 状态，而且是应用级全局的：它还会让其他
     * 语言的建议不再显示。因此只写入一次，绝不再写——如果用户重新打开了横幅，
     * 打开下一个 Go 项目时绝不能把它撤销。
     */
    private fun suppressServerSuggestionBanner() {
        val properties = PropertiesComponent.getInstance()
        if (properties.getValue(LSP4IJ_SUGGESTION_DISABLED) != null) return
        properties.setValue(LSP4IJ_SUGGESTION_DISABLED, true)
        LOG.info("Dismissed LSP4IJ's language server suggestion banner; this plugin already provides gopls.")
    }

    /** 刻意保持浅层：这在每次打开项目时都会运行，必须保持低开销。 */
    private fun looksLikeGoProject(project: Project): Boolean {        val root = project.guessProjectDir() ?: return false
        if (containsGoFiles(root)) return true
        return root.children.orEmpty()
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .take(20)
            .any { containsGoFiles(it) }
    }

    private fun containsGoFiles(dir: VirtualFile): Boolean =
        dir.children.orEmpty().any { child ->
            !child.isDirectory && (child.name == "go.mod" || child.name == "go.work" || child.extension == "go")
        }

    /**
     * 在 `go.mod`/`go.sum` 保存时保持 External Libraries 条目同步，使在 IDE 中
     * 添加或通过 `go get` 拉取的依赖无需手动刷新即可出现。
     */
    private fun registerDependencyRefresh(project: Project) {
        project.messageBus.connect(project).subscribe(
            VirtualFileManager.VFS_CHANGES,
            object : BulkFileListener {
                override fun after(events: MutableList<out VFileEvent>) {
                    val moduleFileChanged = events.any { event ->
                        val name = event.file?.name
                        name == "go.mod" || name == "go.sum"
                    }
                    if (moduleFileChanged) GoLibrariesService.scheduleSync(project)
                }
            },
        )
    }

    private companion object {
        val LOG = logger<GoStartupActivity>()

        /** LSP4IJ 自己的键，由其建议横幅上的“关闭”链接设置。 */
        const val LSP4IJ_SUGGESTION_DISABLED = "lsp.install.server.notification.disabled"
    }
}
