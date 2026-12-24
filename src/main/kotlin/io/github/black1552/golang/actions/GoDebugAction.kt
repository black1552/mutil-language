package io.github.black1552.golang.actions

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.project.DumbAware
import io.github.black1552.golang.dap.GoDelveDap
import io.github.black1552.golang.lsp.GoNotifications
import java.io.File

/**
 * 为当前 Go 文件创建一个可直接使用的 Debug Adapter Protocol 运行配置，由 LSP4IJ
 * 通过 Delve（`dlv dap`）提供支持，并选中该配置。用户只需按下 Debug。
 */
class GoDebugAction : AnAction(
    "Debug with Delve (DAP)",
    "Create and select a Delve DAP debug configuration for the current Go file",
    null,
), DumbAware {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = currentGoFile(e) != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val file = currentGoFile(e) ?: return
        val configuration = GoDelveDap.createRunConfiguration(project, File(file.path))
        if (configuration == null) {
            GoNotifications.error(
                project,
                "Go",
                "Could not create a Delve DAP configuration. Make sure LSP4IJ's Debug Adapter " +
                    "Protocol support is available and that `dlv` is installed.",
            )
        } else {
            GoNotifications.info(
                project,
                "Go",
                "Created and selected run configuration '${configuration.name}'. Press Debug to start Delve.",
            )
        }
    }

    private fun currentGoFile(e: AnActionEvent) =
        e.getData(CommonDataKeys.VIRTUAL_FILE)?.takeIf { it.extension == "go" && !it.isDirectory }
}
