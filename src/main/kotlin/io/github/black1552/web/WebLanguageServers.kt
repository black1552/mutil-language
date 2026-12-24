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
import com.redhat.devtools.lsp4ij.client.features.LSPClientFeatures
import com.redhat.devtools.lsp4ij.client.features.LSPSemanticTokensFeature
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
 * `serverId` 保持一致。该服务器是 `@vue/language-server` 3.4.1（混合模式），
 * 由 `web/vueBridge.mjs` 启动，并与装有 `@vue/typescript-plugin` 的 tsserver 桥接。
 *
 * 映射目标是现有的 Vue 语言：第三方 Vue Lite 插件的 `VueLite`
 * （在官方 Vue 插件被禁用时生效）以及 JetBrains 官方 Vue 插件的 `Vue`。
 * LSP4IJ 会静默忽略语言 id 未知的映射，
 * 因此在只安装了 Vue Lite 的 IDE 中包含 `Vue` 是安全的。
 *
 * 注意，Vue Lite 已经通过平台 LSP API（`platform.lsp.integrationProvider`）运行其内置的
 * `@vue/language-server`。官方 Vue 插件也有自己的 Vue 服务。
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

    /**
     * Vue 服务器同时注册了 `MultiVue` 语言映射和 `*.vue` 文件名模式映射；
     * LSP4IJ 默认会因为存在文件名模式关联而把 `augmentsSyntaxTokens` 设为 null，
     * 导致 Volar 少发语义 token。这里显式声明我们的 Vue 语法高亮器是“基础高亮”，
     * Volar 的语义 token 是叠加在其上的完整信息，从而确保组件/函数/变量 token 都能收到。
     */
    override fun createClientFeatures(): LSPClientFeatures =
        LSPClientFeatures().setSemanticTokensFeature(object : LSPSemanticTokensFeature() {
            override fun getAugmentsSyntaxTokens(): Boolean = true
        })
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
 * 通过 `web/vueBridge.mjs` 启动 `@vue/language-server` 3.4.1 的混合模式。
 *
 * 桥接脚本同时启动 Volar 与带 `@vue/typescript-plugin` 的 tsserver，并转发
 * `tsserver/request` / `tsserver/response`。这样，LSP4IJ 也能获得完整能力：
 * 组件属性与事件的类型信息、模板内补全与悬停、组件元数据、语义 token，
 * 以及基于项目 `tsconfig.json`/`jsconfig.json` 的 TypeScript 分析。
 *
 * 必须提供 TypeScript tsdk：桥接脚本用同一个 tsdk 启动 Volar 和 tsserver。
 * 查找顺序参见 [WebToolchain.findTypeScriptLib]（优先项目本地 TypeScript，其次全局安装）。
 * 初始化选项通过 [StreamConnectionProvider.getInitializationOptions] 提供。
 *
 * 项目应安装 `vue`，以获得准确的模板类型；没有它服务器仍能启动并提供符号，
 * 但模板绑定会被标注为 `any`。
 */
class VueConnectionProvider(private val project: Project) : OSProcessStreamConnectionProvider() {

    override fun start() {
        val node = WebToolchain.findNode()
        val vue = WebToolchain.findVueLanguageServer()
        // 仅用于区分“未安装”和“安装了不兼容的 2.x”。
        val incompatible = if (vue == null) WebToolchain.findVueLanguageServer(allowIncompatible = true) else null
        val tsdk = WebToolchain.findTypeScriptLib(project.basePath)
        val bridge = if (node != null && vue != null && tsdk != null) WebToolchain.ensureVueBridgeScript() else null
        if (node == null || vue == null || tsdk == null || bridge == null) {
            throw CannotStartProcessException(missingMessage(node, vue, incompatible, tsdk, bridge))
        }

        val pluginProbe = WebToolchain.vueTypeScriptPluginProbeLocations(vue)
        val commandLine = GeneralCommandLine(node.toString()).apply {
            addParameter(bridge.toString())
            addParameter("--tsdk")
            addParameter(tsdk.toString())
            addParameter("--vue-server")
            addParameter(vue.script.toString())
            addParameter("--plugin-probe")
            addParameter(pluginProbe)
            project.basePath?.takeIf { it.isNotBlank() }?.let { root ->
                addParameter("--root")
                addParameter(root)
            }
            withCharset(StandardCharsets.UTF_8)
        }
        project.basePath?.let { commandLine.withWorkDirectory(it) }
        commandLine.withEnvironment(WebToolchain.environment())

        LOG.info(
            "Starting Vue language server ${vue.version ?: "?"} (hybrid via tsserver bridge, tsdk=$tsdk): " +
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
        bridge: Path?,
    ): String = when {
        node == null ->
            "Node.js was not found, so the Vue language server cannot start. Install Node.js 22.22.2 or newer " +
                "from https://nodejs.org/, restart the IDE and run " +
                "'npm install -g @vue/language-server@3.4.1 typescript@5.6.3' (or set NODE_HOME)."

        vue == null && incompatible != null ->
            "Found @vue/language-server ${incompatible.version ?: "2.x"} at ${incompatible.script}, but the " +
                "hybrid-mode bridge needs @vue/language-server@3.4.1 or newer. Install it with " +
                "'npm install -g @vue/language-server@3.4.1', or set ${WebToolchain.VUE_SERVER_SCRIPT_ENV} to " +
                "a 3.x bin/vue-language-server.js entry point."

        vue == null ->
            "The Vue language server was not found. Install it with " +
                "'npm install -g @vue/language-server@3.4.1 typescript@5.6.3', then reopen the .vue file. " +
                "If it is installed in a non-standard location, set ${WebToolchain.VUE_SERVER_SCRIPT_ENV} to its " +
                "bin/vue-language-server.js entry point. The server must be 3.x; 2.x lacks the hybrid-mode bridge."

        bridge == null ->
            "The Vue bridge script could not be extracted from the plugin. Check the IDE log for details and " +
                "restart the IDE."

        else ->
            "TypeScript was not found, and the Vue language server needs it as its TypeScript service (tsdk). " +
                "Install it in the project (npm install -D typescript) or globally with " +
                "'npm install -g typescript@6.0.3', or set ${WebToolchain.VUE_TSDK_ENV} to the .../typescript/lib directory."
    }

    private companion object {
        val LOG = logger<VueConnectionProvider>()
    }
}

/**
 * Volar 3.4.1 混合模式服务器的 JSON-RPC 初始化选项。
 *
 * `vue.hybridMode = true` 表示使用混合模式：由 `web/vueBridge.mjs` 把 `tsserver/request`
 * 转发给带 `@vue/typescript-plugin` 的 tsserver。`typescript.tsdk` 指向 TypeScript 的
 * `lib` 目录；服务器与桥接脚本都从那里加载/启动 TypeScript。
 */
object WebVueConfiguration {

    fun initializationOptions(tsdk: Path): JsonObject = JsonObject().apply {
        add(
            "typescript",
            JsonObject().apply { addProperty("tsdk", tsdk.toString()) },
        )
        add(
            "vue",
            JsonObject().apply { addProperty("hybridMode", true) },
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
        // 启动/停止/异常后刷新状态栏上的“当前文件上运行的语言服务”。
        WebServiceEvents.fire(project)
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
