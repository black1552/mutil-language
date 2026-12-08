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
 * The server id under which LSP4IJ knows the PHP language server.
 *
 * Must match `<server id="php-language-server">` and the `serverId` of the PHP
 * `languageMapping` in plugin.xml.
 */
const val PHP_SERVER_ID: String = "php-language-server"

/**
 * Registered in plugin.xml as the factory of the `php-language-server` server:
 * `<server id="php-language-server" name="PHP Language Server"
 *  factoryClass="io.github.black1552.php.PhpLanguageServerFactory"/>`
 * and mapped to the PHP language with `languageId="php"`.
 */
class PhpLanguageServerFactory : LanguageServerFactory {

    override fun createConnectionProvider(project: Project): StreamConnectionProvider =
        PhpConnectionProvider(project)

    override fun createLanguageClient(project: Project): LanguageClientImpl =
        PhpLanguageClient(project)
}

/**
 * Starts the PHP language server on stdio.
 *
 * The supported servers, in order of preference:
 *
 *  1. **Intelephense** - `node .../intelephense/lib/intelephense.js --stdio`. Works on Windows
 *     as well, and is the recommended server: `npm install -g intelephense`.
 *  2. **phpactor** - `phpactor language-server`. Supported on macOS/Linux; the released phar
 *     requires PHP's `ext-posix`, which the Windows PHP builds do not ship.
 *
 * The executable is resolved at start time, so installing a server while the IDE runs is enough;
 * LSP4IJ restarts the server on the next request. A missing server produces a clear
 * [CannotStartProcessException] with install instructions instead of a silent failure.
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
 * Answers `workspace/configuration` and re-sends the settings when the server starts, the same
 * way the Go half of the plugin answers gopls.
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
 * Mirrors `GoplsConfiguration`: LSP4IJ hands the client's settings to the server for
 * `workspace/configuration` and `workspace/didChangeConfiguration`.
 *
 * Both Intelephense and phpactor are configured through their own files/settings (Intelephense's
 * `intelephense.*` options, `.phpactor.json`, `composer.json`). The JSON configured in LSP4IJ's
 * own PHP server settings is therefore passed through unchanged; an empty object is returned
 * when nothing is configured, because a configuration reply has to be JSON rather than null.
 */
object PhpConfiguration {

    fun build(configured: Any?): JsonObject = configured as? JsonObject ?: JsonObject()
}
