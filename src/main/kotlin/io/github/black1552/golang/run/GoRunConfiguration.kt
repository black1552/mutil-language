package io.github.black1552.golang.run

import com.intellij.execution.Executor
import com.intellij.execution.configuration.EnvironmentVariablesData
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.LocatableConfigurationBase
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.JDOMExternalizerUtil
import io.github.black1552.golang.lsp.GoToolchain
import org.jdom.Element
import java.io.File

class GoRunConfiguration(
    project: Project,
    factory: ConfigurationFactory,
    name: String,
) : LocatableConfigurationBase<RunProfileState>(project, factory, name) {

    var command: GoCommand = GoCommand.RUN
    var target: String = "."
    var workingDirectory: String = ""
    var goFlags: String = ""
    var programArguments: String = ""
    var envData: EnvironmentVariablesData = EnvironmentVariablesData.DEFAULT

    override fun getConfigurationEditor(): SettingsEditor<out RunConfiguration> =
        GoRunConfigurationEditor()

    override fun getState(executor: Executor, environment: ExecutionEnvironment): RunProfileState =
        GoRunState(this, environment)

    /**
     * Where the `go` process is started. Empty means "work it out": the module directory if
     * one is obvious, otherwise the project root. Opening a repository whose `go.mod` sits in
     * a subdirectory is common enough to be worth handling.
     */
    fun effectiveWorkingDirectory(): String? =
        workingDirectory.trim().takeIf { it.isNotEmpty() } ?: guessModuleDirectory(project)

    override fun checkConfiguration() {
        if (GoToolchain.findGo() == null) {
            throw RuntimeConfigurationError(
                "No go executable found. Install Go, or set its path in " +
                    "Settings | Languages & Frameworks | Go.",
            )
        }
        if (target.isBlank()) {
            throw RuntimeConfigurationError("Specify a package or file for ${command.displayName}.")
        }
        val dir = effectiveWorkingDirectory()
            ?: throw RuntimeConfigurationError("Set a working directory: the project has no base path.")
        if (!File(dir).isDirectory) {
            throw RuntimeConfigurationError("Working directory does not exist: $dir")
        }
    }

    override fun writeExternal(element: Element) {
        super.writeExternal(element)
        JDOMExternalizerUtil.writeField(element, FIELD_COMMAND, command.name)
        JDOMExternalizerUtil.writeField(element, FIELD_TARGET, target)
        JDOMExternalizerUtil.writeField(element, FIELD_WORKING_DIRECTORY, workingDirectory)
        JDOMExternalizerUtil.writeField(element, FIELD_GO_FLAGS, goFlags)
        JDOMExternalizerUtil.writeField(element, FIELD_PROGRAM_ARGUMENTS, programArguments)
        envData.writeExternal(element)
    }

    override fun readExternal(element: Element) {
        super.readExternal(element)
        command = JDOMExternalizerUtil.readField(element, FIELD_COMMAND)
            ?.let { name -> GoCommand.entries.firstOrNull { it.name == name } }
            ?: GoCommand.RUN
        target = JDOMExternalizerUtil.readField(element, FIELD_TARGET) ?: "."
        workingDirectory = JDOMExternalizerUtil.readField(element, FIELD_WORKING_DIRECTORY).orEmpty()
        goFlags = JDOMExternalizerUtil.readField(element, FIELD_GO_FLAGS).orEmpty()
        programArguments = JDOMExternalizerUtil.readField(element, FIELD_PROGRAM_ARGUMENTS).orEmpty()
        envData = EnvironmentVariablesData.readExternal(element)
    }

    private companion object {
        const val FIELD_COMMAND = "command"
        const val FIELD_TARGET = "target"
        const val FIELD_WORKING_DIRECTORY = "workingDirectory"
        const val FIELD_GO_FLAGS = "goFlags"
        const val FIELD_PROGRAM_ARGUMENTS = "programArguments"
    }
}

/** Project root when it holds a `go.mod`/`go.work`, else the first child directory that does. */
internal fun guessModuleDirectory(project: Project): String? {
    val base = project.basePath ?: return null
    val root = File(base)
    if (holdsModuleFile(root)) return base
    val child = root.listFiles()
        ?.asSequence()
        ?.filter { it.isDirectory && !it.name.startsWith(".") }
        ?.sortedBy { it.name }
        ?.take(20)
        ?.firstOrNull { holdsModuleFile(it) }
    return child?.path ?: base
}

private fun holdsModuleFile(dir: File): Boolean =
    File(dir, "go.mod").isFile || File(dir, "go.work").isFile
