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
 * 在插件加载并打开文件后，判断已打开文件属于哪种语言，并交由匹配的语言服务器接管。
 *
 * 实际连接由 LSP4IJ 通过 plugin.xml 中的 `languageMapping` 条目建立；本活动会把判断结果
 * 写入日志（今后也可在这里挂接按语言给出的工具链提示），从而便于诊断文件被误判或
 * 没有服务器接管的场景。
 */
class LanguageDetectActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        val manager = FileEditorManagerCompat.getInstance(project)
        manager.openFiles.forEach(::logDetection)

        // External Libraries：Go 模块 + GOROOT（存在 Go 工具链时），以及
        // Composer vendor 目录（PHP 项目时）。两种语言都会运行。
        GoLibrariesService.scheduleStartupSync(project)

        project.messageBus.connect(project).subscribe(
            FileEditorManagerListener.FILE_EDITOR_MANAGER,
            object : FileEditorManagerListener {
                override fun fileOpened(source: FileEditorManager, file: VirtualFile) {
                    logDetection(file)
                }
            },
        )

        LOG.info(
            "Multi Language loaded: Go (gopls), PHP (Intelephense), Python (basedpyright/pyright), " +
                "Lua (LuaLS), JavaScript/TypeScript (typescript-language-server) and Vue " +
                "(vue-language-server, mapped for *.vue) are active.",
        )
    }

    private fun logDetection(file: VirtualFile) {
        val language = languageOf(file) ?: return
        val server = serverOf(file) ?: return
        LOG.info("LanguageDetect: ${file.path} -> $language, using language server '$server'.")
    }

    private fun languageOf(file: VirtualFile): String? {
        if (file.isDirectory) return null
        val ext = file.extension?.lowercase()
        return when {
            ext == "go" || file.name == "go.mod" || file.name == "go.work" -> "Go"
            ext == "php" || ext == "phtml" -> "PHP"
            ext == "py" || ext == "pyi" || ext == "pyw" -> "Python (MultiPython)"
            ext == "lua" -> "Lua"
            ext == "ts" || ext == "tsx" || ext == "mts" || ext == "cts" || ext == "ats" -> "TypeScript"
            ext == "js" || ext == "jsx" || ext == "mjs" || ext == "cjs" || ext == "es6" -> "JavaScript"
            ext == "vue" -> "Vue (MultiVue)"
            else -> null
        }
    }

    private fun serverOf(file: VirtualFile): String? {
        val ext = file.extension?.lowercase()
        return when {
            ext == "go" || file.name == "go.mod" || file.name == "go.work" -> "gopls"
            ext == "php" || ext == "phtml" -> "php-language-server"
            ext == "py" || ext == "pyi" || ext == "pyw" -> "python-language-server"
            ext == "lua" -> "lua-language-server"
            ext == "ts" || ext == "tsx" || ext == "mts" || ext == "cts" || ext == "ats" ||
                ext == "js" || ext == "jsx" || ext == "mjs" || ext == "cjs" || ext == "es6" ->
                "typescript-language-server"
            // Vue 由本插件自带的 MultiVue 语言 + *.vue 文件名模式映射到 vue-language-server。
            ext == "vue" -> "vue-language-server"
            else -> null
        }
    }

    private companion object {
        val LOG = logger<LanguageDetectActivity>()
    }
}
