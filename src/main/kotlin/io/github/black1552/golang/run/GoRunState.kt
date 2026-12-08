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
 * Assembles and starts the `go` process. The toolchain is resolved at launch, the same way
 * the language server resolves it, so a Go installed after the IDE started still works.
 */
class GoRunState(
    private val configuration: GoRunConfiguration,
    environment: ExecutionEnvironment,
) : CommandLineState(environment) {

    init {
        // Makes file:line in panics and `go test` failures clickable.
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

        // The go directory first, so a `go` that is not on the IDE's PATH still resolves;
        // the user's own variables win over it.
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
