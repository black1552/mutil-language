package io.github.black1552.php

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
 * LSP4IJ 用来识别 PHP 语言服务器的服务器 id。
 *
 * 必须与 `<server id="php-language-server">` 以及 plugin.xml 中 PHP
 * `languageMapping` 的 `serverId` 一致。
 */
const val PHP_SERVER_ID: String = "php-language-server"

/**
 * 在 plugin.xml 中注册为 `php-language-server` 服务器的工厂：
 * `<server id="php-language-server" name="PHP Language Server"
 *  factoryClass="io.github.black1552.php.PhpLanguageServerFactory"/>`
 * 并通过 `languageId="php"` 映射到 PHP 语言。
 */
class PhpLanguageServerFactory : LanguageServerFactory {

    override fun createConnectionProvider(project: Project): StreamConnectionProvider =
        PhpConnectionProvider(project)

    override fun createLanguageClient(project: Project): LanguageClientImpl =
        PhpLanguageClient(project)
}

/**
 * 通过 stdio 启动 PHP 语言服务器。
 *
 * 支持的服务器按优先级排列：
 *
 *  1. **Intelephense** - `node .../intelephense/lib/intelephense.js --stdio`。同样可在 Windows
 *     上运行，是推荐的服务器：`npm install -g intelephense`。
 *  2. **phpactor** - `phpactor language-server`。支持 macOS/Linux；已发布的 phar
 *     需要 PHP 的 `ext-posix`，而 Windows 的 PHP 构建不包含它。
 *
 * 可执行文件在启动时才解析，因此 IDE 运行期间安装服务器就足够了；
 * LSP4IJ 会在下一次请求时重启服务器。找不到服务器时会给出清晰的
 * [CannotStartProcessException] 并附带安装说明，而不是静默失败。
 */
class PhpConnectionProvider(private val project: Project) : OSProcessStreamConnectionProvider() {

    override fun start() {
        val commandLine = buildCommandLine()
            ?: throw CannotStartProcessException(MISSING_SERVER_MESSAGE)

        project.basePath?.let { commandLine.withWorkDirectory(it) }
        commandLine.withEnvironment(PhpToolchain.environment())
        commandLine.withCharset(StandardCharsets.UTF_8)

        LOG.info("Starting PHP language server: " + commandLine.commandLineString)
        setCommandLine(commandLine)
        super.start()
    }

    private fun buildCommandLine(): GeneralCommandLine? {
        val intelephense = PhpToolchain.findIntelephenseScript()
        val node = PhpToolchain.findNode()
        if (intelephense != null && node != null) {
            val commandLine = GeneralCommandLine(node.toString())
            commandLine.addParameter(intelephense.toString())
            commandLine.addParameter("--stdio")
            return commandLine
        }

        val phpactor = PhpToolchain.findPhpactor()
        if (phpactor != null) {
            val commandLine = GeneralCommandLine(phpactor.toString())
            commandLine.addParameter("language-server")
            return commandLine
        }
        return null
    }

    private companion object {
        val LOG = logger<PhpConnectionProvider>()

        const val MISSING_SERVER_MESSAGE =
            "No PHP language server was found. Install Intelephense (recommended, works on all " +
                "platforms): 'npm install -g intelephense'. On macOS/Linux you can use phpactor " +
                "instead: 'composer global require phpactor/phpactor'."
    }
}

/**
 * 响应 `workspace/configuration`，并在服务器启动时重新发送设置，
 * 与插件中 Go 部分的 gopls 处理方式相同。
 */
class PhpLanguageClient(project: Project) : LanguageClientImpl(project) {

    override fun createSettings(): Any = PhpConfiguration.build(super.createSettings())

    override fun handleServerStatusChanged(serverStatus: ServerStatus) {
        if (serverStatus == ServerStatus.started) {
            triggerChangeConfiguration()
        }
    }
}

/**
 * 与 `GoplsConfiguration` 对应：LSP4IJ 会把客户端的设置通过
 * `workspace/configuration` 和 `workspace/didChangeConfiguration` 交给服务器。
 *
 * Intelephense 和 phpactor 都通过各自的文件/设置进行配置（Intelephense 的
 * `intelephense.*` 选项、`.phpactor.json`、`composer.json`）。因此 LSP4IJ 自身
 * PHP 服务器设置中配置的 JSON 会原样传递；没有任何配置时返回空对象，
 * 因为配置响应必须是 JSON 而不能是 null。
 */
object PhpConfiguration {

    fun build(configured: Any?): JsonObject = configured as? JsonObject ?: JsonObject()
}
