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
 * Tells the user once, on opening a Go project, when gopls is missing - rather than
 * letting them discover it as a silent lack of completion.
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

        // Contribute the Delve DAP debug adapter to LSP4IJ on first open, so the user can
        // create a "Debug Adapter Protocol > Go - Delve" run configuration without setup.
        GoDelveDap.ensureServerRegistered()

        // External Libraries (Go modules / PHP vendor) are refreshed by LanguageDetectActivity
        // for every project; here only the go.mod/go.sum change listener is registered.
        registerDependencyRefresh(project)

        if (settings.suppressMissingGoplsWarning) return
        if (GoToolchain.findGopls() != null) return

        GoNotifications.goplsNotFound(project)
    }

    /**
     * LSP4IJ offers to create a gopls server from its own template on every `.go` file. That
     * server duplicates the one this plugin registers and is the usual cause of
     * `Cannot run program "gopls"`, because the template resolves gopls on the PATH only.
     *
     * The flag is LSP4IJ's own "Dismiss" state, and it is application wide: it also silences
     * suggestions for other languages. So it is written exactly once, and never again - if the
     * user turns the banner back on, opening the next Go project must not undo that.
     */
    private fun suppressServerSuggestionBanner() {
        val properties = PropertiesComponent.getInstance()
        if (properties.getValue(LSP4IJ_SUGGESTION_DISABLED) != null) return
        properties.setValue(LSP4IJ_SUGGESTION_DISABLED, true)
        LOG.info("Dismissed LSP4IJ's language server suggestion banner; this plugin already provides gopls.")
    }

    /** Deliberately shallow: this runs on every project open and must stay cheap. */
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
     * Keeps the External Libraries entries in sync when `go.mod`/`go.sum` are saved, so a
     * dependency added in the IDE or pulled in by `go get` appears without a manual refresh.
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

        /** LSP4IJ's own key, set by the Dismiss link on its suggestion banner. */
        const val LSP4IJ_SUGGESTION_DISABLED = "lsp.install.server.notification.disabled"
    }
}
