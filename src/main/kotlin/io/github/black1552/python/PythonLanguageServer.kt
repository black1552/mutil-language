package io.github.black1552.python

import com.google.gson.JsonObject
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.redhat.devtools.lsp4ij.LanguageServerFactory
import com.redhat.devtools.lsp4ij.ServerStatus
import com.redhat.devtools.lsp4ij.client.LanguageClientImpl
import com.redhat.devtools.lsp4ij.server.CannotStartProcessException
import com.redhat.devtools.lsp4ij.server.OSProcessStreamConnectionProvider
import com.redhat.devtools.lsp4ij.server.StreamConnectionProvider
import java.nio.charset.StandardCharsets

/**
 * LSP4IJ 用来识别 Python 语言服务器的服务器 id。
 *
 * 必须与 `<server id="python-language-server">` 以及 plugin.xml 中 Python
 * `languageMapping` 的 `serverId` 一致。
 */
const val PYTHON_SERVER_ID: String = "python-language-server"

/**
 * 在 plugin.xml 中注册为 `python-language-server` 服务器的工厂：
 * `<server id="python-language-server" name="Python Language Server"
 *  factoryClass="io.github.black1552.python.PythonLanguageServerFactory"/>`
 * 并通过 `languageId="python"` 映射到 Python 语言。
 */
class PythonLanguageServerFactory : LanguageServerFactory {

    override fun createConnectionProvider(project: Project): StreamConnectionProvider =
        PythonConnectionProvider(project)

    override fun createLanguageClient(project: Project): LanguageClientImpl =
        PythonLanguageClient(project)
}

/**
 * 通过 stdio 启动 Python 语言服务器。
 *
 * 支持的服务器按优先级排列：
 *
 *  1. **basedpyright** - `node .../basedpyright/langserver.index.js --stdio`。推荐：
 *     `npm install -g basedpyright`。
 *  2. **pyright** - `node .../pyright/langserver.index.js --stdio`，上游服务器，
 *     在未安装 basedpyright 时使用：`npm install -g pyright`。
 *
 * 可执行文件和脚本在启动时才解析，因此 IDE 运行期间安装服务器，
 * 下次启动服务器时即可生效。找不到服务器时会给出清晰的
 * [CannotStartProcessException] 并附带安装说明，而不是静默失败。
 */
class PythonConnectionProvider(private val project: Project) : OSProcessStreamConnectionProvider() {

    override fun start() {
        val commandLine = buildCommandLine()
            ?: throw CannotStartProcessException(MISSING_SERVER_MESSAGE)

        project.basePath?.let { commandLine.withWorkDirectory(it) }
        commandLine.withEnvironment(PythonToolchain.environment())
        commandLine.withCharset(StandardCharsets.UTF_8)

        LOG.info("Starting Python language server: " + commandLine.commandLineString)
        setCommandLine(commandLine)
        super.start()
    }

    private fun buildCommandLine(): GeneralCommandLine? {
        val server = PythonToolchain.findServer() ?: return null
        val first = server.command.firstOrNull() ?: return null
        val commandLine = GeneralCommandLine(first)
        for (argument in server.command.drop(1)) {
            commandLine.addParameter(argument)
        }
        commandLine.addParameter("--stdio")
        LOG.info("Resolved ${server.kind.displayName}: ${server.description}")
        return commandLine
    }

    private companion object {
        val LOG = logger<PythonConnectionProvider>()

        const val MISSING_SERVER_MESSAGE =
            "No Python language server was found. Install Node.js from https://nodejs.org/ and " +
                "then basedpyright (recommended) with 'npm install -g basedpyright', or install " +
                "pyright with 'npm install -g pyright' as a fallback. The plugin runs " +
                "basedpyright-langserver or pyright-langserver through Node.js; neither was found " +
                "on the PATH or in the npm global directories."
    }
}

/**
 * 响应 `workspace/configuration`，并在服务器启动时重新发送设置，
 * 与 [io.github.black1552.php.PhpLanguageClient] 响应 Intelephense 和 phpactor 的方式相同。
 */
class PythonLanguageClient(project: Project) : LanguageClientImpl(project) {

    override fun createSettings(): Any = PythonConfiguration.build(super.createSettings())

    override fun handleServerStatusChanged(serverStatus: ServerStatus) {
        if (serverStatus == ServerStatus.started) {
            triggerChangeConfiguration()
        }
    }
}

/**
 * 与 `PhpConfiguration` 对应：LSP4IJ 会把客户端的设置通过
 * `workspace/configuration` 和 `workspace/didChangeConfiguration` 交给服务器。
 *
 * basedpyright 和 pyright 主要通过 `pyrightconfig.json`、
 * `pyproject.toml`、`[tool.basedpyright]` 及其自身设置进行配置。LSP4IJ 的
 * Python 服务器设置中配置的 JSON 会原样传递；没有任何配置时返回空对象，
 * 因为配置响应必须是 JSON 而不能是 null。
 */
object PythonConfiguration {

    fun build(configured: Any?): JsonObject = configured as? JsonObject ?: JsonObject()
}
