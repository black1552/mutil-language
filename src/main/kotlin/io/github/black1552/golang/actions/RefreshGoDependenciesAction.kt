package io.github.black1552.golang.actions

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import io.github.black1552.golang.deps.GoLibrariesService
import io.github.black1552.golang.lsp.GoNotifications

/**
 * 根据当前的 `go.mod`，重建 IDE 中 External Libraries 下的
 * “Go Modules”/“Go SDK”条目。通常插件会在打开项目时以及 `go.mod` 变化时
 * 自动完成此操作；本动作是手动备用途径（例如在 IDE 外部编辑依赖之后，
 * 或 `go.sum` 被终端命令修改之后）。
 */
class RefreshGoDependenciesAction : AnAction(
    "Refresh Go Dependencies",
    "Rebuild the External Libraries entries for the Go module cache and GOROOT",
    null,
), DumbAware {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.project != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        GoLibrariesService.scheduleSync(project)
        GoNotifications.info(
            project,
            "Go",
            "Refreshing Go dependencies; the External Libraries view updates in a moment.",
        )
    }
}
