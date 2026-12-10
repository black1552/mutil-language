package io.github.black1552.detect

import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.fileEditor.FileEditorManager
import io.github.black1552.compat.FileEditorManagerCompat
import com.intellij.openapi.fileEditor.FileEditorManagerListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.vfs.VirtualFile
import io.github.black1552.golang.deps.GoLibrariesService

/**
 * Detects, once the plugin is loaded and files are opened, whether the opened file belongs to
 * Go or PHP and lets the matching language server take over.
 *
 * The actual connection is made by LSP4IJ through the `languageMapping` entries in plugin.xml;
 * this activity makes the decision visible in the log (and is where a future per-language
 * toolchain hint can be attached) so a mis-detected or unserved file is easy to diagnose.
 */
class LanguageDetectActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        val manager = FileEditorManagerCompat.getInstance(project)
        manager.openFiles.forEach(::logDetection)

        // External Libraries: Go modules + GOROOT (when a Go toolchain is present) and the
        // Composer vendor directory (when this is a PHP project). Runs for both languages.
        GoLibrariesService.scheduleStartupSync(project)

        project.messageBus.connect(project).subscribe(
            FileEditorManagerListener.FILE_EDITOR_MANAGER,
            object : FileEditorManagerListener {
                override fun fileOpened(source: FileEditorManager, file: VirtualFile) {
                    logDetection(file)
                }
            },
        )

        LOG.info("Multi Language loaded: Go (gopls) and PHP language servers active.")
    }

    private fun logDetection(file: VirtualFile) {
        val language = languageOf(file) ?: return
        val server = if (language == "Go") "gopls" else "php-language-server"
        LOG.info("LanguageDetect: ${file.path} -> $language, using language server '$server'.")
    }

    private fun languageOf(file: VirtualFile): String? {
        if (file.isDirectory) return null
        return when {
            file.extension == "go" || file.name == "go.mod" || file.name == "go.work" -> "Go"
            file.extension == "php" || file.extension == "phtml" -> "PHP"
            else -> null
        }
    }

    private companion object {
        val LOG = logger<LanguageDetectActivity>()
    }
}
