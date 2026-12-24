package io.github.black1552.web

import com.google.gson.JsonObject
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.redhat.devtools.lsp4ij.LanguageServerFactory
import com.redhat.devtools.lsp4ij.LanguageServerManager
import com.redhat.devtools.lsp4ij.ServerStatus
import com.redhat.devtools.lsp4ij.client.LanguageClientImpl
import com.redhat.devtools.lsp4ij.server.CannotStartProcessException
import com.redhat.devtools.lsp4ij.server.OSProcessStreamConnectionProvider
import com.redhat.devtools.lsp4ij.server.StreamConnectionProvider
import java.nio.charset.StandardCharsets
import java.nio.file.Path

/**
 * JavaScript/TypeScript 语言服务器的 LSP4IJ 服务器 id。
 *
 * 必须与 `<server id="typescript-language-server">` 以及 JavaScript 和 TypeScript
 * `languageMapping` 条目的 `serverId` 保持一致。该服务器是 npm 包 `typescript-language-server`，
 * 以 `node .../typescript-language-server/lib/cli.mjs --stdio` 启动。
 *
 * 它映射到 JavaScript 插件中*现有*的语言，全部使用其真实 id：
 *
 *  * `ECMAScript 6` —— ES6+ `.js` 文件的语言（JavaScript 插件的
 *    `JSFileViewProviderFactory` 会把视图提供器的基语言切换为
 *    `ECMA6LanguageDialect`），也是 `.jsx` 文件的语言（`JSXFileType` 以
 *    `ECMA_SCRIPT_6` 构造）。LSP4IJ 读取 `PsiFile.viewProvider.baseLanguage`，
 *    因此正是这个条目让普通 `.js` 文件能够到达服务器。
 *    发送时 languageId 为 `javascript`：`typescript-language-server` 会根据文件名识别 `.jsx`，
 *    所以一个映射就能同时服务两者（已验证：以 `javascript` 发送的 `.jsx` 文件
 *    能产生符号和悬停信息，且没有 JSX 解析错误）。
 *  * `JavaScript` —— 基语言（较旧的语言级别，
 *    或插件未切换到方言的文件）。
 *  * `TypeScript` —— `.ts` 文件，languageId 为 `typescript`。
 *  * `TypeScript JSX` —— `.tsx` 文件，languageId 为 `typescriptreact`。这一项必不可少：
 *    以 `typescript` 发送的 `.tsx` 文件在探测中产生了 JSX 解析错误。
 *
 * 不存在 `JSX` 或 `TSX` 语言 id。`Flow JS` 有意不做映射：Flow 注解
 * 不是 TypeScript，服务器会把它们报告为错误。
 * 本包不注册任何语言、解析器或文件类型。
 *
 * 注意，JavaScript 插件自带 TypeScript 语言服务。本服务器是附加的，
 * 会重复其中部分功能（诊断、补全等）；
 * 它不会替换或禁用内置服务。
 */
const val TYPESCRIPT_LANGUAGE_SERVER_ID: String = "typescript-language-server"

/**
 * Vue 语言服务器的 LSP4IJ 服务器 id。
 *
 * 必须与 `<server id="vue-language-server">` 以及 `VueLite` / `Vue` `languageMapping` 条目的
 * `serverId` 保持一致。该服务器是 `@vue/language-server` 2.2.10，
 * 以 `node .../@vue/language-server/bin/vue-language-server.js --stdio` 启动。
 *
 * 映射目标是现有的 Vue 语言：第三方 Vue Lite 插件的 `VueLite`
 * （在官方 Vue 插件被禁用时生效）以及 JetBrains 官方 Vue 插件的 `Vue`。
 * LSP4IJ 会静默忽略语言 id 未知的映射，
 * 因此在只安装了 Vue Lite 的 IDE 中包含 `Vue` 是安全的。
 *
 * 注意，Vue Lite 已经通过平台 LSP API（`platform.lsp.integrationProvider`）运行其内置的
 * `@vue/language-server` 2.2.10，而官方 Vue 插件也有自己的 Vue 服务。
 * 因此把这些语言映射到本服务器会为 `.vue` 文件再运行第二个 Vue 语言服务器；
 * 关于如何选择不启用这一重复实例，请参见代码片段中的注释。
 */
const val VUE_LANGUAGE_SERVER_ID: String = "vue-language-server"

/**
 * 注册为 `<server id="typescript-language-server" name="TypeScript/JavaScript Language Server"
 * factoryClass="io.github.black1552.web.TypeScriptLanguageServerFactory"/>`。
 */
class TypeScriptLanguageServerFactory : LanguageServerFactory {

    override fun createConnectionProvider(project: Project): StreamConnectionProvider =
        TypeScriptConnectionProvider(project)

    override fun createLanguageClient(project: Project): LanguageClientImpl = WebLanguageClient(project)
}

/**
 * 注册为 `<server id="vue-language-server" name="Vue Language Server"
 * factoryClass="io.github.black1552.web.VueLanguageServerFactory"/>`。
 */
class VueLanguageServerFactory : LanguageServerFactory {

    override fun createConnectionProvider(project: Project): StreamConnectionProvider =
        VueConnectionProvider(project)

    override fun createLanguageClient(project: Project): LanguageClientImpl = WebLanguageClient(project)
}

/**
 * 在 Node.js 上启动 `typescript-language-server --stdio`。
 *
 * 可执行文件在启动时解析，因此只要 IDE 运行期间安装好服务器即可；
 * LSP4IJ 会在下一次请求时重启它。不发送任何初始化选项：
 * 服务器会从项目中读取 `tsconfig.json`/`jsconfig.json`，
 * 并通过 `workspace/configuration` 请求其设置。
 */
class TypeScriptConnectionProvider(private val project: Project) : OSProcessStreamConnectionProvider() {

    override fun start() {
        val node = WebToolchain.findNode()
        val server = WebToolchain.findTypeScriptLanguageServer()
        if (node == null || server == null) {
            throw CannotStartProcessException(missingMessage(node, server))
        }

        val commandLine = GeneralCommandLine(node.toString()).apply {
            addParameter(server.toString())
            addParameter("--stdio")
            withCharset(StandardCharsets.UTF_8)
        }
        project.basePath?.let { commandLine.withWorkDirectory(it) }
        commandLine.withEnvironment(WebToolchain.environment())

        LOG.info("Starting TypeScript language server: " + commandLine.commandLineString)
        setCommandLine(commandLine)
        super.start()
    }

    private fun missingMessage(node: Path?, server: Path?): String = when {
        node == null && server == null ->
            "Node.js and typescript-language-server were not found. Install Node.js 22.22.2 or newer from " +
                "https://nodejs.org/ and restart the IDE, then run " +
                "'npm install -g typescript@6.0.3 typescript-language-server@6.1.0'. " +
                "The IDE's built-in JavaScript and TypeScript support keeps working without this server."

        node == null ->
            "Node.js was not found, so the TypeScript language server cannot start. Install Node.js 22.22.2 or " +
                "newer from https://nodejs.org/, restart the IDE and run " +
                "'npm install -g typescript@6.0.3 typescript-language-server@6.1.0' (or set NODE_HOME). " +
                "The IDE's built-in JavaScript and TypeScript support keeps working without this server."

        else ->
            "typescript-language-server was not found. Install it with " +
                "'npm install -g typescript@6.0.3 typescript-language-server@6.1.0', then reopen the file. " +
                "If it is installed in a non-standard location, set ${WebToolchain.TYPESCRIPT_SERVER_SCRIPT_ENV} " +
                "to its lib/cli.mjs entry point. The IDE's built-in JavaScript and TypeScript support keeps " +
                "working without this server."
    }

    private companion object {
        val LOG = logger<TypeScriptConnectionProvider>()
    }
}

/**
 * 在 Node.js 上以非混合模式启动 `@vue/language-server` 2.2.10。
 *
 * 在 LSP4IJ 下运行它，有两处需要特别注意：
 *
 *  1. **仅支持 2.x。** 3.x（测试过 3.4.4）会向客户端发送自定义的 `tsserver/request` 通知，
 *     VS Code 会把它转发给自己的 TypeScript 服务器；LSP4IJ 没有实现这一桥接
 *     （它会记录 "Unsupported notification method: tsserver/request"），
 *     因此文档符号之类的功能会超时。2.2.10 配合 `vue.hybridMode = false` 会自行运行 TypeScript。
 *  2. **必须提供 TypeScript tsdk。** 服务器根据 `typescript.tsdk` 初始化选项
 *     解析 `typescript.js`；查找顺序参见 [WebToolchain.findTypeScriptLib]。
 *     初始化选项通过 [StreamConnectionProvider.getInitializationOptions] 提供，
 *     LSP4IJ 会在启动进程之前调用它，
 *     也就是在发送 `initialize` 之前。
 *
 * 项目应安装 `vue`，以获得准确的模板类型；没有它服务器仍能启动并提供符号，
 * 但模板绑定会被标注为 `any`。
 */
class VueConnectionProvider(private val project: Project) : OSProcessStreamConnectionProvider() {

    override fun start() {
        val node = WebToolchain.findNode()
        val vue = WebToolchain.findVueLanguageServer()
        // 仅用于区分“未安装”和“安装了不兼容的 3.x”。
        val incompatible = if (vue == null) WebToolchain.findVueLanguageServer(allowIncompatible = true) else null
        val tsdk = WebToolchain.findTypeScriptLib(project.basePath)
        if (node == null || vue == null || tsdk == null) {
            throw CannotStartProcessException(missingMessage(node, vue, incompatible, tsdk))
        }

        val commandLine = GeneralCommandLine(node.toString()).apply {
            addParameter(vue.script.toString())
            addParameter("--stdio")
            withCharset(StandardCharsets.UTF_8)
        }
        project.basePath?.let { commandLine.withWorkDirectory(it) }
        commandLine.withEnvironment(WebToolchain.environment())

        LOG.info(
            "Starting Vue language server ${vue.version ?: "?"} (non-hybrid, tsdk=$tsdk): " +
                commandLine.commandLineString,
        )
        setCommandLine(commandLine)
        super.start()

        // 与 TypeScript 语言服务一起启动：TS 与 JS 共用一个 typescript-language-server 实现，
        // Vue 项目通常也包含 .ts/.js 文件；这里在 Vue 服务器启动后一并启动 TS 服务器，
        // 这样用户打开 Vue 项目时能同时看到 Vue 与 TypeScript 两个语言服务。
        ApplicationManager.getApplication().invokeLater {
            if (!project.isDisposed) {
                runCatching {
                    LanguageServerManager.getInstance(project).start(TYPESCRIPT_LANGUAGE_SERVER_ID)
                }.onFailure { LOG.warn("Could not start TypeScript language server alongside Vue", it) }
            }
        }
    }

    /**
     * LSP4IJ 会在 `start()` 之前调用它，因此这里单独解析 tsdk。当 tsdk 缺失时，
     * `start()` 会在发送 `initialize` 之前以带说明的异常失败。
     */
    override fun getInitializationOptions(file: VirtualFile?): Any? {
        val tsdk = WebToolchain.findTypeScriptLib(project.basePath) ?: return null
        return WebVueConfiguration.initializationOptions(tsdk)
    }

    private fun missingMessage(
        node: Path?,
        vue: WebToolchain.VueLanguageServerInfo?,
        incompatible: WebToolchain.VueLanguageServerInfo?,
        tsdk: Path?,
    ): String = when {
        node == null ->
            "Node.js was not found, so the Vue language server cannot start. Install Node.js 22.22.2 or newer " +
                "from https://nodejs.org/, restart the IDE and run " +
                "'npm install -g @vue/language-server@2.2.10 typescript@6.0.3' (or set NODE_HOME)."

        vue == null && incompatible != null ->
            "Found @vue/language-server ${incompatible.version ?: "3.x"} at ${incompatible.script}, but only the " +
                "2.x line works behind LSP4IJ: 3.x expects the editor to forward tsserver/request notifications, " +
                "which LSP4IJ does not implement. Install the tested version with " +
                "'npm install -g @vue/language-server@2.2.10', or set ${WebToolchain.VUE_SERVER_SCRIPT_ENV} to " +
                "a 2.x bin/vue-language-server.js entry point."

        vue == null ->
            "The Vue language server was not found. Install it with " +
                "'npm install -g @vue/language-server@2.2.10 typescript@6.0.3', then reopen the .vue file. " +
                "If it is installed in a non-standard location, set ${WebToolchain.VUE_SERVER_SCRIPT_ENV} to its " +
                "bin/vue-language-server.js entry point. The server must be 2.x; 3.x is not compatible with LSP4IJ."

        else ->
            "TypeScript was not found, and the Vue language server needs it as its TypeScript service (tsdk). " +
                "Install it with 'npm install -g typescript@6.0.3', or set ${WebToolchain.VUE_TSDK_ENV} to the " +
                ".../typescript/lib directory."
    }

    private companion object {
        val LOG = logger<VueConnectionProvider>()
    }
}

/**
 * 2.2.10 版 Vue 语言服务器的 JSON-RPC 初始化选项。
 *
 * `vue.hybridMode = false` 使服务器能够自包含运行：在混合模式下它会等待编辑器响应
 * `tsserver/request`，而 LSP4IJ 永远不会响应。`typescript.tsdk` 指向 TypeScript 的 `lib` 目录；
 * 服务器会从那里加载 `typescript.js`。
 */
object WebVueConfiguration {

    fun initializationOptions(tsdk: Path): JsonObject = JsonObject().apply {
        add(
            "typescript",
            JsonObject().apply { addProperty("tsdk", tsdk.toString()) },
        )
        add(
            "vue",
            JsonObject().apply { addProperty("hybridMode", false) },
        )
    }
}

/**
 * 两个服务器共用的 LSP 客户端。
 *
 * 服务器从 `tsconfig.json`/`jsconfig.json`（TypeScript）或项目配置（Vue）读取设置。
 * 因此，LSP4IJ 中为该服务器配置的设置会原样传递；
 * 未配置任何内容时传入空 JSON 对象：`workspace/configuration` 的响应必须是 JSON 而不是 null，
 * 并且两个服务器都能处理空的设置对象。
 */
class WebLanguageClient(project: Project) : LanguageClientImpl(project) {

    override fun createSettings(): Any = super.createSettings() as? JsonObject ?: JsonObject()

    override fun handleServerStatusChanged(serverStatus: ServerStatus) {
        if (serverStatus == ServerStatus.started) {
            triggerChangeConfiguration()
        }
    }
}

/**
 * 围绕 LSP4IJ 服务器生命周期的小型辅助工具，与 `GoplsService` 对应。
 *
 * 在安装器完成后使用，使启动失败的服务器立即重试，
 * 而不必等待下一次功能请求。
 */
object WebLanguageServers {

    private val LOG = logger<WebLanguageServers>()

    fun restart(project: Project, serverId: String) {
        if (project.isDisposed) return
        runCatching {
            val manager = LanguageServerManager.getInstance(project)
            manager.stop(serverId, LanguageServerManager.StopOptions().setWillDisable(false))
            manager.start(serverId)
        }.onFailure { LOG.warn("Could not restart $serverId", it) }
    }
}
