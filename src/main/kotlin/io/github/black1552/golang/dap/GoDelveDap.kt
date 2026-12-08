package io.github.black1552.golang.dap

import com.intellij.execution.RunManager
import com.intellij.execution.configurations.ConfigurationType
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.redhat.devtools.lsp4ij.dap.DebugAdapterManager
import com.redhat.devtools.lsp4ij.dap.DebugMode
import com.redhat.devtools.lsp4ij.dap.LaunchConfiguration
import com.redhat.devtools.lsp4ij.dap.configurations.DAPConfigurationFactory
import com.redhat.devtools.lsp4ij.dap.configurations.DAPRunConfiguration
import com.redhat.devtools.lsp4ij.dap.definitions.userdefined.UserDefinedDebugAdapterServerDefinition
import com.redhat.devtools.lsp4ij.templates.ServerMappingSettings
import java.io.File

/**
 * Contributes the Go debugger through LSP4IJ's Debug Adapter Protocol support.
 *
 * The adapter is Delve in DAP mode (`dlv dap`); LSP4IJ owns the DAP client, breakpoints and the
 * debugger UI, so no VS Code, no second IDE, and no debugger code in this plugin is needed.
 * The server definition is registered as a user-defined LSP4IJ DAP server, which makes it
 * selectable in `Run > Edit Configurations > Debug Adapter Protocol`.
 */
object GoDelveDap {

    const val SERVER_ID: String = "go-delve-language-helper"
    private const val SERVER_NAME: String = "Go - Delve"
    private const val COMMAND: String = "dlv dap"
    private const val CONNECT_TIMEOUT_MS: Int = 15_000

    /** Delve prints this to stderr once the DAP listener is up. */
    private const val READY_PATTERN: String = "DAP server listening at: \${address}:\${port}"

    private const val LAUNCH_JSON: String =
        "{\"type\":\"go\",\"request\":\"launch\",\"program\":\"\${file}\",\"cwd\":\"\${workspaceFolder}\"}"

    private val LOG = logger<GoDelveDap>()

    /** Registers the Delve DAP server once per IDE run; safe to call on every project open. */
    fun ensureServerRegistered() {
        try {
            val manager = DebugAdapterManager.getInstance()
            if (manager.getDebugAdapterServerById(SERVER_ID) != null) return
            val definition = UserDefinedDebugAdapterServerDefinition(
                SERVER_ID,
                SERVER_NAME,
                COMMAND,
                emptyList(),
                listOf(ServerMappingSettings.createFileTypeMappingSettings("Go", "go")),
            )
            definition.debugServerReadyPattern = READY_PATTERN
            definition.connectTimeout = CONNECT_TIMEOUT_MS
            definition.launchConfigurations = listOf(
                LaunchConfiguration("launch", "Launch Go file", LAUNCH_JSON, DebugMode.LAUNCH),
            )
            manager.addDebugAdapterServer(definition)
            LOG.info("Registered Go Delve DAP server '$SERVER_ID' ($COMMAND).")
        } catch (t: Throwable) {
            LOG.warn("Could not register the Go Delve DAP server", t)
        }
    }

    /**
     * Creates (but does not start) a Debug Adapter Protocol run configuration for [file] that
     * targets the Delve server above, and selects it in the Run widget. The user presses Debug.
     */
    fun createRunConfiguration(project: Project, file: File): DAPRunConfiguration? {
        ensureServerRegistered()
        return try {
            // DAPConfigurationType is package-private in LSP4IJ; its public singleton is reachable
            // through reflection only, and its public factory accepts any ConfigurationType.
            val type = Class.forName("com.redhat.devtools.lsp4ij.dap.configurations.DAPConfigurationType")
                .getMethod("getInstance")
                .invoke(null) as ConfigurationType
            val factory = DAPConfigurationFactory(type)
            val runManager = RunManager.getInstance(project)
            val settings = runManager.createConfiguration(
                "Go Debug: ${file.nameWithoutExtension}",
                factory,
            )
            val configuration = settings.configuration as DAPRunConfiguration
            configuration.name = settings.name
            configuration.serverId = SERVER_ID
            configuration.serverName = SERVER_NAME
            configuration.command = COMMAND
            configuration.connectTimeout = CONNECT_TIMEOUT_MS
            configuration.file = file.absolutePath
            configuration.workingDirectory = file.parentFile?.absolutePath ?: project.basePath.orEmpty()
            configuration.debugMode = DebugMode.LAUNCH
            runManager.addConfiguration(settings)
            runManager.selectedConfiguration = settings
            LOG.info("Created Delve DAP run configuration '${settings.name}' for ${file.absolutePath}.")
            configuration
        } catch (t: Throwable) {
            LOG.warn("Could not create the Delve DAP run configuration", t)
            null
        }
    }
}
