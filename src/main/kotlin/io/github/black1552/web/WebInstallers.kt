package io.github.black1552.web

import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.text.StringUtil
import com.intellij.ui.EditorNotifications
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

private const val NOTIFICATION_GROUP = "Multi Language"

/**
 * 本插件可以安装的两个 npm 包，以及经过验证的确切版本。
 *
 * 版本采用固定写法而非浮动范围，
 * 这样从 IDE 发起的安装就不会拉到将来某个改变服务器协议预期的大版本：
 *
 *  * `typescript-language-server` 6.1.0 搭配 TypeScript 6.0.3，是其 README 要求的组合
 *    （`npm install -g typescript-language-server typescript@6`；Node.js >= 22.22.2）。
 *  * `@vue/language-server` 3.4.1 使用混合模式；本插件的 `web/vueBridge.mjs` 负责与
 *    `@vue/typescript-plugin` + tsserver 的桥接（参见 [VueLanguageServerInfo]）。
 *    3.4.1 依赖包内自带 `@vue/typescript-plugin`，无需单独安装；
 *    TypeScript 包会与它一起安装，作为没有项目本地 TypeScript 时的 tsdk。
 */
enum class WebServerKind(
    val serverId: String,
    val displayName: String,
    val packages: List<String>,
    val installCommand: String,
) {
    TYPESCRIPT(
        TYPESCRIPT_LANGUAGE_SERVER_ID,
        "TypeScript/JavaScript language server",
        listOf("typescript@6.0.3", "typescript-language-server@6.1.0"),
        "npm install -g typescript@6.0.3 typescript-language-server@6.1.0",
    ),

    VUE(
        VUE_LANGUAGE_SERVER_ID,
        "Vue language server",
        listOf("@vue/language-server@3.4.1", "typescript@6.0.3"),
        "npm install -g @vue/language-server@3.4.1 typescript@6.0.3",
    );

    /** 当前是否能通过 [WebToolchain] 找到此类型对应的服务器。 */
    fun isInstalled(project: Project?): Boolean = when (this) {
        TYPESCRIPT -> WebToolchain.findNode() != null && WebToolchain.findTypeScriptLanguageServer() != null
        VUE -> WebToolchain.findNode() != null &&
            WebToolchain.findVueLanguageServer() != null &&
            WebToolchain.findTypeScriptLib(project?.basePath) != null
    }
}

/** 插件 Web 部分的通知；通知组在 plugin.xml 中声明。 */
object WebNotifications {

    fun info(project: Project?, title: String, content: String) =
        notify(project, title, content, NotificationType.INFORMATION)

    fun error(project: Project?, title: String, content: String) =
        notify(project, title, content, NotificationType.ERROR)

    private fun notify(project: Project?, title: String, content: String, type: NotificationType) {
        NotificationGroupManager.getInstance()
            .getNotificationGroup(NOTIFICATION_GROUP)
            .createNotification(title, content, type)
            .notify(project)
    }
}

/**
 * 用于 TypeScript/JavaScript 和 Vue 语言服务器的后台 `npm install -g` 安装器。
 *
 * 两者都以普通对象的形式暴露，自身没有 UI 注册，因此可以从动作、启动活动或编辑器横幅中调用。
 * [WebSetupNotificationProvider] 就是使用它们的编辑器横幅；plugin.xml 的片段将两者连接起来。
 * npm 命令由 [WebToolchain.npmCommandLine] 构造，
 * 它优先使用 `node <npm-cli.js>` 而非 `.cmd` shim。
 */
object WebServerInstaller {

    private val LOG = logger<WebServerInstaller>()

    fun installTypeScript(project: Project?) = install(project, WebServerKind.TYPESCRIPT)

    fun installVue(project: Project?) = install(project, WebServerKind.VUE)

    /**
     * 为 [kind] 运行 `npm install -g`，作为可取消的后台任务执行，
     * 并在 "Multi Language" 通知组中报告结果。成功后会对 [project] 重启服务器，
     * 并刷新 Web 设置横幅。
     */
    fun install(project: Project?, kind: WebServerKind) {
        val npmCommand = WebToolchain.npmCommandLine(kind.packages)
        if (npmCommand == null) {
            WebNotifications.error(
                project,
                "npm was not found",
                "The ${kind.displayName} is installed with npm, but no Node.js/npm installation was found. " +
                    "Install Node.js 22.22.2 or newer from https://nodejs.org/, restart the IDE, then run " +
                    "'${kind.installCommand}' in a terminal (or use Install again).",
            )
            return
        }

        ProgressManager.getInstance().run(
            object : Task.Backgroundable(project, "Installing ${kind.displayName}", true) {
                override fun run(indicator: ProgressIndicator) {
                    indicator.isIndeterminate = true
                    indicator.text = kind.installCommand

                    val commandLine = npmCommand
                        .withCharset(StandardCharsets.UTF_8)
                        .withEnvironment(WebToolchain.environment())
                    project?.basePath?.let { commandLine.withWorkDirectory(it) }

                    LOG.info("Installing ${kind.displayName}: " + commandLine.commandLineString)
                    val output = runCatching {
                        CapturingProcessHandler(commandLine)
                            .runProcess(TimeUnit.MINUTES.toMillis(10).toInt())
                    }.getOrElse { error ->
                        WebNotifications.error(
                            project,
                            "Could not install ${kind.displayName}",
                            escape(error.message ?: error.toString()),
                        )
                        return
                    }

                    if (output.exitCode == 0 && kind.isInstalled(project)) {
                        WebNotifications.info(
                            project,
                            "${kind.displayName} installed",
                            "The ${kind.displayName} is ready and has been restarted for this project.",
                        )
                        project?.let { openProject ->
                            WebLanguageServers.restart(openProject, kind.serverId)
                            ApplicationManager.getApplication().invokeLater {
                                if (!openProject.isDisposed) {
                                    EditorNotifications.getInstance(openProject).updateAllNotifications()
                                }
                            }
                        }
                    } else {
                        val details = (output.stderr.ifBlank { output.stdout }).trim().takeLast(1500)
                        val reason = if (output.exitCode == 0) {
                            "npm reported success, but the ${kind.displayName} still cannot be found. " +
                                "Check the npm global prefix ('npm prefix -g') and whether it is writable."
                        } else {
                            "npm exited with code ${output.exitCode}."
                        }
                        LOG.warn("Could not install ${kind.displayName}: ${output.stderr.ifBlank { output.stdout }.takeLast(500)}")
                        WebNotifications.error(
                            project,
                            "Could not install ${kind.displayName}",
                            escape(reason) + "<br/><pre>" + escape(details) + "</pre>",
                        )
                    }
                }
            },
        )
    }

    private fun escape(text: String): String = StringUtil.escapeXmlEntities(text)
}
