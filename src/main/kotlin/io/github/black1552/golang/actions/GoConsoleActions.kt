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
 * Runs one `go` subcommand in the module directory and shows it in the Run tool window,
 * the same surface a run configuration uses. This is the replacement for the "tool
 * window" entries GoLand offers (go mod tidy, go generate, go work ...) without adding a
 * configuration type per subcommand.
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

/** `go mod tidy` for the current module. */
class GoModTidyAction : GoConsoleAction("go mod tidy", listOf("mod", "tidy"))

/** `go generate ./...` for the current module. */
class GoGenerateAction : GoConsoleAction("go generate ./...", listOf("generate", "./..."))

/** `go vet ./...` from the module root, without creating a run configuration. */
class GoVetAction : GoConsoleAction("go vet ./...", listOf("vet", "./..."))
