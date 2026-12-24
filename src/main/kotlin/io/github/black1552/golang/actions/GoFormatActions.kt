package io.github.black1552.golang.actions

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.vfs.VirtualFile
import io.github.black1552.golang.lsp.GoNotifications
import io.github.black1552.golang.lsp.GoToolchain
import java.io.File

/**
 * 对当前 Go 文件运行格式化程序可执行文件（`gofmt`、`goimports`），并从磁盘重新加载该文件。
 * 此过程不依赖语言服务器，这一点在用户希望获得确定性的 `gofmt`/`goimports` 结果
 * （或 gopls 未运行）时很重要。
 */
abstract class GoFileFormatAction(
    actionText: String,
    private val executableName: String,
    private val description: String,
) : AnAction(actionText, description, null), DumbAware {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = goFile(e) != null && findExecutable() != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val file = goFile(e) ?: return
        val executable = findExecutable()
        if (executable == null) {
            GoNotifications.error(
                project,
                "Go",
                "Could not find $executableName. Install it with " +
                    "`go install golang.org/x/tools/cmd/goimports@latest` (or make sure it is on PATH), " +
                    "then run this action again.",
            )
            return
        }

        FileDocumentManager.getInstance().saveAllDocuments()
        val commandLine = GeneralCommandLine(executable.absolutePath)
            .withWorkDirectory(file.parent.path)
        commandLine.addParameter("-w")
        commandLine.addParameter(file.path)

        val result = try {
            CapturingProcessHandler(commandLine).runProcess(120_000)
        } catch (ex: Exception) {
            GoNotifications.error(project, executableName, "Failed to run $executableName: ${ex.message}")
            return
        }
        if (result.exitCode != 0) {
            val detail = (result.stderr + result.stdout).trim().ifEmpty { "exit code ${result.exitCode}" }
            GoNotifications.error(project, executableName, "$executableName failed: $detail")
            return
        }
        FileDocumentManager.getInstance().reloadFiles(file)
        GoNotifications.info(project, executableName, "Formatted ${file.name} with $executableName.")
    }

    private fun goFile(e: AnActionEvent): VirtualFile? =
        e.getData(CommonDataKeys.VIRTUAL_FILE)?.takeIf { it.extension == "go" && !it.isDirectory }

    /** 先查找已发现的 `go` 二进制文件旁边的格式化程序，然后查找 GOPATH/bin，最后查找 PATH。 */
    private fun findExecutable(): File? {
        val suffixes = if (System.getProperty("os.name").lowercase().contains("win")) {
            listOf("$executableName.exe", executableName)
        } else {
            listOf(executableName)
        }
        val go = GoToolchain.findGo()?.toFile()
        val candidates = ArrayList<File>()
        go?.parentFile?.let { dir -> suffixes.forEach { candidates.add(File(dir, it)) } }
        GoToolchain.environment()["GOPATH"]?.split(java.io.File.pathSeparatorChar)
            ?.filter { it.isNotBlank() }
            ?.forEach { gopath -> suffixes.forEach { candidates.add(File(File(gopath, "bin"), it)) } }
        val path = System.getenv("PATH").orEmpty()
        path.split(java.io.File.pathSeparatorChar)
            .filter { it.isNotBlank() }
            .forEach { dir -> suffixes.forEach { candidates.add(File(dir, it)) } }
        return candidates.firstOrNull { it.isFile }
    }
}

/** 对当前文件执行 `gofmt -w`。 */
class GoFmtAction : GoFileFormatAction(
    "gofmt",
    "gofmt",
    "Format the current Go file with gofmt",
)

/** 对当前文件执行 `goimports -w`：格式化并整理 import。 */
class GoImportsAction : GoFileFormatAction(
    "goimports",
    "goimports",
    "Format the current Go file and organize its imports with goimports",
)
