package io.github.black1552.golang.actions

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import io.github.black1552.golang.deps.GoLibrariesService
import io.github.black1552.golang.lsp.GoNotifications

/**
 * Rebuilds the "Go Modules"/"Go SDK" entries in the IDE's External Libraries from the current
 * `go.mod`. Normally the plugin does this automatically on project open and when `go.mod`
 * changes; the action is the manual escape hatch (e.g. after editing dependencies outside the
 * IDE, or when `go.sum` was changed by a terminal command).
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
