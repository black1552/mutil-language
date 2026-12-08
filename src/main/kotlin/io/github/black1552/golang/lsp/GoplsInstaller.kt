package io.github.black1552.golang.lsp

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import io.github.black1552.golang.settings.GoConfigurable
import io.github.black1552.golang.settings.GoSettings
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

private const val NOTIFICATION_GROUP = "Multi Language"

object GoNotifications {

    fun info(project: Project?, title: String, content: String) =
        notify(project, title, content, NotificationType.INFORMATION)

    fun error(project: Project?, title: String, content: String) =
        notify(project, title, content, NotificationType.ERROR)

    /** Shown when a Go file is opened but no gopls binary can be found. */
    fun goplsNotFound(project: Project?) {
        val settings = GoSettings.getInstance()
        if (settings.suppressMissingGoplsWarning) return

        val notification = NotificationGroupManager.getInstance()
            .getNotificationGroup(NOTIFICATION_GROUP)
            .createNotification(
                "gopls was not found",
                "Go code intelligence needs the gopls language server. " +
                    "Install it, or point the plugin at an existing binary.",
                NotificationType.WARNING,
            )

        notification.addAction(NotificationAction.createSimple("Install gopls") {
            notification.expire()
            GoplsInstaller.install(project)
        })
        notification.addAction(NotificationAction.createSimple("Settings...") {
            ShowSettingsUtil.getInstance().showSettingsDialog(project, GoConfigurable::class.java)
        })
        notification.addAction(NotificationAction.createSimple("Do not show again") {
            settings.suppressMissingGoplsWarning = true
            notification.expire()
        })
        notification.notify(project)
    }

    private fun notify(project: Project?, title: String, content: String, type: NotificationType) {
        NotificationGroupManager.getInstance()
            .getNotificationGroup(NOTIFICATION_GROUP)
            .createNotification(title, content, type)
            .notify(project)
    }
}

/** Runs `go install golang.org/x/tools/gopls@latest` in the background. */
object GoplsInstaller {

    private const val GOPLS_MODULE = "golang.org/x/tools/gopls@latest"

    fun install(project: Project?) {
        val go = GoToolchain.findGo()
        if (go == null) {
            GoNotifications.error(
                project,
                "Go toolchain not found",
                "gopls is installed with the go command, but no go binary was found on the PATH. " +
                    "Install Go from https://go.dev/dl/ first, or set the go path in Settings | Languages & Frameworks | Go.",
            )
            return
        }

        ProgressManager.getInstance().run(object : Task.Backgroundable(project, "Installing gopls", true) {
            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                indicator.text = "go install $GOPLS_MODULE"

                val commandLine = GeneralCommandLine(go.toString(), "install", GOPLS_MODULE)
                    .withCharset(StandardCharsets.UTF_8)
                project?.basePath?.let { commandLine.withWorkDirectory(it) }

                val output = runCatching {
                    CapturingProcessHandler(commandLine)
                        .runProcess(TimeUnit.MINUTES.toMillis(10).toInt())
                }.getOrElse {
                    GoNotifications.error(project, "Could not install gopls", it.message ?: it.toString())
                    return
                }

                GoToolchain.dropCaches()

                if (output.exitCode == 0 && GoToolchain.findGopls() != null) {
                    GoSettings.getInstance().suppressMissingGoplsWarning = false
                    GoNotifications.info(project, "gopls installed", "The Go language server is ready.")
                    project?.let { GoplsService.restart(it) }
                } else {
                    val details = (output.stderr.ifBlank { output.stdout }).trim().takeLast(1500)
                    GoNotifications.error(
                        project,
                        "Could not install gopls",
                        "go install exited with code ${output.exitCode}.<br/><pre>$details</pre>",
                    )
                }
            }
        })
    }
}
