package io.github.black1552.lua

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
 * LSP4IJ 识别 Lua 语言服务器所用的服务器 id。
 *
 * 必须与 plugin.xml 中的 `<server id="lua-language-server">` 以及 Lua
 * `languageMapping` 的 `serverId` 保持一致。
 */
const val LUA_SERVER_ID: String = "lua-language-server"

/**
 * 在 plugin.xml 中注册为 `lua-language-server` 服务器的工厂：
 * `<server id="lua-language-server" name="Lua Language Server"
 *  factoryClass="io.github.black1552.lua.LuaLanguageServerFactory"/>`
 * 并通过 `languageId="lua"` 映射到 Lua 语言。
 */
class LuaLanguageServerFactory : LanguageServerFactory {

    override fun createConnectionProvider(project: Project): StreamConnectionProvider =
        LuaConnectionProvider(project)

    override fun createLanguageClient(project: Project): LanguageClientImpl =
        LuaLanguageClient(project)
}

/**
 * 通过 stdio 启动 LuaLS。
 *
 * LuaLS 默认通过 stdio 使用 LSP。它没有 `--stdio` 开关：唯一的传输选项是
 * `--socket=<port>`，用于切换到 TCP。传入 `--stdio` 会被某些构建忽略或拒绝，
 * 而 `--socket` 又不能使用，因此这里直接启动可执行文件，以其 stdin / stdout 作为 LSP 通道。
 * 可执行文件在启动时解析，所以 IDE 运行期间安装 LuaLS 后，下次启动服务器即可生效。
 * 找不到服务器时会抛出带有安装说明的明确 [CannotStartProcessException]，
 * 而不是静默失败。
 */
class LuaConnectionProvider(private val project: Project) : OSProcessStreamConnectionProvider() {

    override fun start() {
        val server = LuaToolchain.findServer()
            ?: throw CannotStartProcessException(MISSING_SERVER_MESSAGE)

        val commandLine = GeneralCommandLine(server.toString())
        project.basePath?.let { commandLine.withWorkDirectory(it) }
        commandLine.withEnvironment(LuaToolchain.environment())
        commandLine.withCharset(StandardCharsets.UTF_8)

        LOG.info("Starting Lua language server: " + commandLine.commandLineString)
        setCommandLine(commandLine)
        super.start()
    }

    private companion object {
        val LOG = logger<LuaConnectionProvider>()

        const val MISSING_SERVER_MESSAGE =
            "No Lua language server (LuaLS) was found. Install LuaLS from " +
                "https://github.com/LuaLS/lua-language-server/releases (the Windows x64 zip " +
                "extracts to bin/lua-language-server.exe), or run the plugin's LuaLS installer. " +
                "The plugin looks for lua-language-server on the PATH, in " +
                "%LOCALAPPDATA%\\Programs\\lua-language-server\\bin, D:\\tools\\lua-language-server\\bin " +
                "and C:\\Program Files\\lua-language-server\\bin; LUA_LANGUAGE_SERVER can point at " +
                "an executable or its installation directory."
    }
}

/**
 * 响应 `workspace/configuration`，并在服务器启动时重新发送设置，
 * 与 [io.github.black1552.php.PhpLanguageClient] 响应 Intelephense 和 phpactor 的方式相同。
 */
class LuaLanguageClient(project: Project) : LanguageClientImpl(project) {

    override fun createSettings(): Any = LuaConfiguration.build(super.createSettings())

    override fun handleServerStatusChanged(serverStatus: ServerStatus) {
        if (serverStatus == ServerStatus.started) {
            triggerChangeConfiguration()
        }
    }
}

/**
 * 与 `PhpConfiguration` 对应：LSP4IJ 会把客户端的设置交给服务器，用于
 * `workspace/configuration` 和 `workspace/didChangeConfiguration`。
 *
 * LuaLS 通过 `.luarc.json`、`.luarc.jsonc` 以及 `LUA_LS`/`Lua.runtime.*` 形式的设置进行配置。
 * 在 LSP4IJ 的 Lua 服务器设置中配置的 JSON 会原样传递；
 * 未配置任何内容时返回空对象，
 * 因为配置响应必须是 JSON 而不是 null。
 */
object LuaConfiguration {

    fun build(configured: Any?): JsonObject = configured as? JsonObject ?: JsonObject()
}
