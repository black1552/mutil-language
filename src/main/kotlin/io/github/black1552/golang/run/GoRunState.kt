package io.github.black1552.golang.run

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.filters.RegexpFilter
import com.intellij.execution.process.KillableColoredProcessHandler
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessTerminatedListener
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.configurations.CommandLineState
import com.intellij.util.execution.ParametersListUtil
import io.github.black1552.golang.lsp.GoToolchain
import java.nio.charset.StandardCharsets

/**
 * 组装并启动 `go` 进程。工具链在启动时解析，方式与语言服务器解析它相同，
 * 因此 IDE 启动后才安装的 Go 仍然可用。
 */
class GoRunState(
    private val configuration: GoRunConfiguration,
    environment: ExecutionEnvironment,
) : CommandLineState(environment) {

    init {
        // 让 panic 和 `go test` 失败输出中的 file:line 可以点击。
        consoleBuilder.addFilter(
            RegexpFilter(
                environment.project,
                "${RegexpFilter.FILE_PATH_MACROS}:${RegexpFilter.LINE_MACROS}",
            ),
        )
    }

    override fun startProcess(): ProcessHandler {
        val go = GoToolchain.findGo() ?: throw ExecutionException(
            "No go executable found. Install Go, or set its path in " +
                "Settings | Languages & Frameworks | Go.",
        )

        val commandLine = GeneralCommandLine(go.toString())
            .withCharset(StandardCharsets.UTF_8)
            .withWorkDirectory(configuration.effectiveWorkingDirectory())

        commandLine.addParameter(configuration.command.subcommand)
        if (configuration.command.defaultFlags.isNotBlank()) {
            commandLine.addParameters(ParametersListUtil.parse(configuration.command.defaultFlags))
        }
        commandLine.addParameters(ParametersListUtil.parse(configuration.goFlags))
        commandLine.addParameter(configuration.target)
        if (configuration.command.takesProgramArguments) {
            commandLine.addParameters(ParametersListUtil.parse(configuration.programArguments))
        }

        // 把 go 目录放在最前面，这样即使 `go` 不在 IDE 的 PATH 上也仍能解析；
        // 用户自己的变量会覆盖它。
        val environmentVariables = LinkedHashMap<String, String>()
        environmentVariables.putAll(GoToolchain.environment())
        environmentVariables.putAll(configuration.envData.envs)
        commandLine.withEnvironment(environmentVariables)
        commandLine.withParentEnvironmentType(
            if (configuration.envData.isPassParentEnvs) {
                GeneralCommandLine.ParentEnvironmentType.CONSOLE
            } else {
                GeneralCommandLine.ParentEnvironmentType.NONE
            },
        )

        val handler = KillableColoredProcessHandler(commandLine)
        ProcessTerminatedListener.attach(handler)
        return handler
    }
}
