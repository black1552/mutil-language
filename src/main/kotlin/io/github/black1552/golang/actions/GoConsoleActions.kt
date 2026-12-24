package io.github.black1552.golang.actions

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.execution.process.OSProcessHandler
import com.intellij.execution.process.ProcessTerminatedListener
import com.intellij.execution.ui.RunContentDescriptor
import com.intellij.execution.ui.RunContentManager
import com.intellij.execution.filters.TextConsoleBuilderFactory
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import io.github.black1552.golang.lsp.GoNotifications
import io.github.black1552.golang.lsp.GoToolchain
import io.github.black1552.golang.run.guessModuleDirectory
import java.nio.charset.StandardCharsets

/**
 * 在当前模块目录中运行一个 `go` 子命令，并在 Run 工具窗口中显示输出，
 * 这与运行配置使用的是同一个界面。它替代了 GoLand 提供的“工具窗口”
 * 条目（go mod tidy、go generate、go work ...），无需为每个子命令
 * 新增一种配置类型。
 */
abstract class GoConsoleAction(
    private val actionText: String,
    private val args: List<String>,
) : AnAction(actionText, "Run go ${args.joinToString(" ")} for this module", null), DumbAware {

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabled = e.project != null && GoToolchain.findGo() != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val go = GoToolchain.findGo()
        if (go == null) {
            GoNotifications.error(
                project,
                "Go",
                "No go executable found. Install Go, or set its path in " +
                    "Settings | Languages & Frameworks | Go.",
            )
            return
        }
        val directory = guessModuleDirectory(project) ?: project.basePath ?: return

        val commandLine = GeneralCommandLine(go.toString())
            .withWorkDirectory(directory)
            .withCharset(StandardCharsets.UTF_8)
        commandLine.addParameters(args)
        commandLine.withEnvironment(GoToolchain.environment())

        val console = TextConsoleBuilderFactory.getInstance().createBuilder(project).console
        val handler = OSProcessHandler(commandLine)
        ProcessTerminatedListener.attach(handler)
        console.attachToProcess(handler)
        handler.startNotify()

        val title = "Go: ${args.joinToString(" ")}"
        val descriptor = RunContentDescriptor(console, handler, console.component, title)
        RunContentManager.getInstance(project)
            .showRunContent(DefaultRunExecutor.getRunExecutorInstance(), descriptor)
    }
}

/** 对当前模块执行 `go mod tidy`。 */
class GoModTidyAction : GoConsoleAction("go mod tidy", listOf("mod", "tidy"))

/** 对当前模块执行 `go generate ./...`。 */
class GoGenerateAction : GoConsoleAction("go generate ./...", listOf("generate", "./..."))

/** 从模块根目录执行 `go vet ./...`，无需创建运行配置。 */
class GoVetAction : GoConsoleAction("go vet ./...", listOf("vet", "./..."))
