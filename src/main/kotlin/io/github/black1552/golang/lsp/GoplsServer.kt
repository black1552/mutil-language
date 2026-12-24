package io.github.black1552.golang.lsp

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.util.execution.ParametersListUtil
import com.redhat.devtools.lsp4ij.LanguageServerEnablementSupport
import com.redhat.devtools.lsp4ij.LanguageServerFactory
import com.redhat.devtools.lsp4ij.LanguageServerManager
import com.redhat.devtools.lsp4ij.ServerStatus
import com.redhat.devtools.lsp4ij.client.LanguageClientImpl
import com.redhat.devtools.lsp4ij.server.CannotStartProcessException
import com.redhat.devtools.lsp4ij.server.OSProcessStreamConnectionProvider
import com.redhat.devtools.lsp4ij.server.StreamConnectionProvider
import io.github.black1552.golang.settings.GoSettings
import java.nio.charset.StandardCharsets

/** 本插件中的所有代码都通过这个 id 与 gopls 通信。 */
const val GOPLS_SERVER_ID: String = "gopls"

class GoplsServerFactory : LanguageServerFactory, LanguageServerEnablementSupport {

    override fun createConnectionProvider(project: Project): StreamConnectionProvider =
        GoplsConnectionProvider(project)

    override fun createLanguageClient(project: Project): LanguageClientImpl =
        GoplsLanguageClient(project)

    override fun isEnabled(project: Project): Boolean = GoSettings.getInstance().enabled

    override fun setEnabled(enabled: Boolean, project: Project) {
        GoSettings.getInstance().enabled = enabled
    }
}

/**
 * 在 stdio 上启动 `gopls`。可执行文件在启动时（而不是在注册时）解析，
 * 因此只要在 IDE 运行期间安装 gopls 就足够了。
 */
class GoplsConnectionProvider(private val project: Project) : OSProcessStreamConnectionProvider() {

    override fun start() {
        val settings = GoSettings.getInstance()
        val gopls = GoToolchain.findGopls()

        if (gopls == null) {
            GoNotifications.goplsNotFound(project)
            throw CannotStartProcessException(
                "gopls was not found. Install it with 'go install golang.org/x/tools/gopls@latest', " +
                    "or set its full path in Settings | Languages & Frameworks | Go.",
            )
        }

        val commandLine = GeneralCommandLine(gopls.toString())
            .withCharset(StandardCharsets.UTF_8)
        commandLine.addParameters(ParametersListUtil.parse(settings.goplsArguments))
        project.basePath?.let { commandLine.withWorkDirectory(it) }
        commandLine.withEnvironment(GoToolchain.environment())

        LOG.info("Starting gopls: " + commandLine.commandLineString)
        setCommandLine(commandLine)
        super.start()
    }

    private companion object {
        val LOG = logger<GoplsConnectionProvider>()
    }
}

class GoplsLanguageClient(project: Project) : LanguageClientImpl(project) {

    /** 响应 gopls 针对 "gopls" 部分发出的 `workspace/configuration` 请求。 */
    override fun createSettings(): Any = GoplsConfiguration.build(GoSettings.getInstance())

    override fun handleServerStatusChanged(serverStatus: ServerStatus) {
        if (serverStatus == ServerStatus.started) {
            triggerChangeConfiguration()
        }
    }
}

/** 将插件设置映射为 gopls 能识别的选项名。 */
object GoplsConfiguration {

    private val LOG = logger<GoplsConfiguration>()

    private val INLAY_HINTS = listOf(
        "assignVariableTypes",
        "compositeLiteralFields",
        "compositeLiteralTypes",
        "constantValues",
        "functionTypeParameters",
        "parameterNames",
        "rangeVariableTypes",
    )

    fun build(settings: GoSettings): JsonObject {
        val gopls = JsonObject().apply {
            addProperty("usePlaceholders", settings.usePlaceholders)
            addProperty("completeUnimported", settings.completeUnimported)
            addProperty("staticcheck", settings.staticcheck)
            addProperty("gofumpt", settings.gofumpt)
            addProperty("semanticTokens", settings.semanticTokens)
            add(
                "hints",
                JsonObject().apply {
                    INLAY_HINTS.forEach { addProperty(it, settings.inlayHints) }
                },
            )
        }

        mergeCustomSettings(gopls, settings.customSettingsJson)

        return JsonObject().apply { add("gopls", gopls) }
    }

    /** 用户提供的 JSON 优先于生成的值。 */
    private fun mergeCustomSettings(target: JsonObject, json: String) {
        val text = json.trim()
        if (text.isEmpty()) return
        runCatching {
            val parsed = JsonParser.parseString(text)
            if (parsed.isJsonObject) {
                parsed.asJsonObject.entrySet().forEach { (key, value) -> target.add(key, value) }
            }
        }.onFailure { LOG.warn("Ignoring invalid custom gopls settings: " + it.message) }
    }
}

/** LSP4IJ 服务器生命周期相关的小型辅助函数。 */
object GoplsService {

    fun restart(project: Project) {
        if (project.isDisposed) return
        val manager = LanguageServerManager.getInstance(project)
        manager.stop(GOPLS_SERVER_ID, LanguageServerManager.StopOptions().setWillDisable(false))
        manager.start(GOPLS_SERVER_ID)
    }

    fun restartAll() {
        ProjectManager.getInstance().openProjects.forEach { restart(it) }
    }
}
