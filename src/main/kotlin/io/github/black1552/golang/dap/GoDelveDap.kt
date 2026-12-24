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
 * 通过 LSP4IJ 的 Debug Adapter Protocol 支持提供 Go 调试器。
 *
 * 适配器是运行在 DAP 模式下的 Delve（`dlv dap`）；LSP4IJ 负责 DAP 客户端、断点和
 * 调试器 UI，因此不需要 VS Code、不需要第二个 IDE，本插件也无需包含任何调试器代码。
 * 服务器定义会注册为用户自定义的 LSP4IJ DAP 服务器，从而可以在
 * `Run > Edit Configurations > Debug Adapter Protocol` 中选择。
 */
object GoDelveDap {

    const val SERVER_ID: String = "go-delve-language-helper"
    private const val SERVER_NAME: String = "Go - Delve"
    private const val COMMAND: String = "dlv dap"
    private const val CONNECT_TIMEOUT_MS: Int = 15_000

    /** DAP 监听器就绪后，Delve 会向 stderr 打印此内容。 */
    private const val READY_PATTERN: String = "DAP server listening at: \${address}:\${port}"

    private const val LAUNCH_JSON: String =
        "{\"type\":\"go\",\"request\":\"launch\",\"program\":\"\${file}\",\"cwd\":\"\${workspaceFolder}\"}"

    private val LOG = logger<GoDelveDap>()

    /** 每次 IDE 运行只注册一次 Delve DAP 服务器；在每次打开项目时调用都是安全的。 */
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
     * 为 [file] 创建一个（但不启动）面向上述 Delve 服务器的 Debug Adapter Protocol 运行配置，
     * 并在 Run 小部件中选中它。用户随后按下 Debug 即可。
     */
    fun createRunConfiguration(project: Project, file: File): DAPRunConfiguration? {
        ensureServerRegistered()
        return try {
            // DAPConfigurationType 在 LSP4IJ 中是包级私有的；其公开单例只能通过反射获取，
            // 而其公开工厂可接受任意 ConfigurationType。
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
