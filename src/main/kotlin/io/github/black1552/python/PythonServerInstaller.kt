package io.github.black1552.python

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

private const val PYTHON_NOTIFICATION_GROUP = "Multi Language"

/** 关于 Python 工具链的通知，显示在插件共享的 "Multi Language" 气泡上。 */
object PythonNotifications {

    fun info(project: Project?, title: String, content: String) =
        notify(project, title, content, NotificationType.INFORMATION)

    fun error(project: Project?, title: String, content: String) =
        notify(project, title, content, NotificationType.ERROR)

    private fun notify(project: Project?, title: String, content: String, type: NotificationType) {
        NotificationGroupManager.getInstance()
            .getNotificationGroup(PYTHON_NOTIFICATION_GROUP)
            .createNotification(title, content, type)
            .notify(project)
    }
}

/**
 * 使用 npm 全局安装 basedpyright：`npm install -g basedpyright`。
 *
 * npm CLI 以 `node .../npm-cli.js install -g basedpyright` 的方式运行，
 * 不涉及 shell 或 `.cmd` 包装器。工作在后台任务中进行，并带有可取消的
 * 进度指示器；结果（失败时还有 npm 输出的末尾部分）会显示在通知中。
 * 安装完成后会重新执行发现流程，因此新安装的服务器会在下次启动时
 * 被采用，无需重启 IDE。
 */
object PythonServerInstaller {

    private const val PACKAGE = "basedpyright"
    private const val INSTALL_TIMEOUT_MS = 10 * 60 * 1000

    fun install(project: Project?) {
        val node = PythonToolchain.findNode()
        val npmCli = PythonToolchain.findNpmCli()
        if (node == null || npmCli == null) {
            PythonNotifications.error(
                project,
                "Node.js / npm not found",
                "basedpyright is installed with npm, but Node.js or its npm CLI could not be found. " +
                    "Install Node.js (which includes npm) from https://nodejs.org/ and try again, " +
                    "or run 'npm install -g basedpyright' in a terminal.",
            )
            return
        }

        ProgressManager.getInstance().run(object : Task.Backgroundable(project, "Installing basedpyright", true) {
            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                indicator.text = "npm install -g $PACKAGE"

                val commandLine = GeneralCommandLine(node.toString(), npmCli.toString(), "install", "-g", PACKAGE)
                    .withCharset(StandardCharsets.UTF_8)
                commandLine.withEnvironment(PythonToolchain.environment())
                project?.basePath?.let { commandLine.withWorkDirectory(it) }

                val output = runCatching {
                    CapturingProcessHandler(commandLine).runProcess(INSTALL_TIMEOUT_MS)
                }.getOrElse {
                    PythonNotifications.error(project, "Could not install basedpyright", it.message ?: it.toString())
                    return
                }

                if (output.exitCode == 0 && PythonToolchain.findServer() != null) {
                    PythonNotifications.info(
                        project,
                        "basedpyright installed",
                        "The Python language server is ready. If a Python file was already open, restart " +
                            "the language server or reopen the file so the new installation is used.",
                    )
                } else {
                    val details = (output.stderr.ifBlank { output.stdout }).trim().takeLast(1500)
                    PythonNotifications.error(
                        project,
                        "Could not install basedpyright",
                        "npm exited with code ${output.exitCode}.<br/><pre>$details</pre>",
                    )
                }
            }
        })
    }
}
