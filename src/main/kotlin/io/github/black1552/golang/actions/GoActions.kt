package io.github.black1552.golang.actions

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import io.github.black1552.golang.lsp.GoNotifications
import io.github.black1552.golang.lsp.GoToolchain
import io.github.black1552.golang.lsp.GoplsInstaller
import io.github.black1552.golang.lsp.GoplsService

class InstallGoplsAction : AnAction(), DumbAware {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        GoplsInstaller.install(e.project)
    }
}

class RestartGoplsAction : AnAction(), DumbAware {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.project != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        GoToolchain.dropCaches()
        GoplsService.restart(project)
        GoNotifications.info(project, "gopls", "Restarting the Go language server.")
    }
}
