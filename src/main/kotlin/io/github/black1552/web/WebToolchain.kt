package io.github.black1552.web

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.util.SystemInfo
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * 定位 Node.js 工具链以及通过 npm 安装的 Web 语言服务器。
 *
 * IDE 中的 JavaScript/TypeScript 和 Vue 语言支持由各自的语言服务提供，
 * 因此本插件从不定义自己的语言或文件类型：
 * 它只为现有语言添加 LSP 服务器
 * （参见 [TypeScriptLanguageServerFactory] 和 [VueLanguageServerFactory]）。
 *
 * 查找方式沿用 `PhpToolchain`：先搜索 PATH，再搜索常见的 npm 和 Node.js 安装目录，
 * 因为从桌面快捷方式启动的 IDE 通常看不到 shell 的 PATH。
 * 默认不做任何配置；
 * 在 [TYPESCRIPT_SERVER_SCRIPT_ENV]、[VUE_SERVER_SCRIPT_ENV] 和 [VUE_TSDK_ENV]
 * 中说明的环境变量是应对非常规安装的备用手段。
 *
 * 在 Windows 上，服务器始终以 `node <server.js>` 启动（npm 则是 `node <npm-cli.js>`），
 * 从不经过 npm 在其旁边创建的 `.cmd` shim。
 * 这样进程树中不会出现中间的 `cmd.exe`，
 * 停止服务器时也就停止了真正的 Node 进程。
 */
object WebToolchain {

    private val LOG = logger<WebToolchain>()

    private const val NODE = "node"
    private const val NPM = "npm"
    private const val TYPESCRIPT_PACKAGE = "typescript"
    private const val TYPESCRIPT_LANGUAGE_SERVER = "typescript-language-server"
    private const val VUE_LANGUAGE_SERVER = "vue-language-server"
    private const val VUE_PACKAGE = "@vue/language-server"

    /**
     * `typescript-language-server/lib/cli.mjs` 的完整路径（旧版本为 `lib/cli.js`）。
     * 若已设置且指向存在的文件，则优先于自动查找。
     */
    const val TYPESCRIPT_SERVER_SCRIPT_ENV: String = "TYPESCRIPT_LANGUAGE_SERVER_SCRIPT"

    /**
     * `@vue/language-server/bin/vue-language-server.js` 的完整路径。
     *
     * 只接受 2.x 系列服务器：3.x 要求客户端把自定义的 `tsserver/request` 通知转发给 TypeScript
     * 服务器，而 LSP4IJ 没有实现这一点。
     * 参见 [VueLanguageServerInfo] 和 [findVueLanguageServer]。
     */
    const val VUE_SERVER_SCRIPT_ENV: String = "VUE_LANGUAGE_SERVER_SCRIPT"

    /**
     * TypeScript `lib` 目录的路径，即 VS Code 使用的 `typescript.tsdk` 值
     * （`<...>/node_modules/typescript/lib`）。`TYPESCRIPT_TSDK` 可作为同义词使用。
     * 两者都只是备用手段；默认使用与服务器安装在一起的 TypeScript。
     */
    const val VUE_TSDK_ENV: String = "VUE_TSDK"

    private const val TYPESCRIPT_TSDK_ENV: String = "TYPESCRIPT_TSDK"

    /**
     * 查找到的 `@vue/language-server` 入口点及其 `package.json` 中的版本。
     *
     * 2.2.10 版是经过 LSP4IJ 验证的系列：
     * 在给定 `typescript.tsdk` 时，它以“非混合”模式（`vue.hybridMode = false`）运行自己的 TypeScript 服务。
     * 3.x 版（测试过 3.4.4）要求编辑器把 `tsserver/request` 通知转发给 tsserver
     * （VS Code 客户端就是这样做的）；LSP4IJ 不会转发，
     * 因此文档符号之类的请求会超时。未知版本会被默认视为可用，
     * 以免仅因缺少 `package.json` 就拒绝自定义的覆盖配置。
     */
    data class VueLanguageServerInfo(val script: Path, val version: String?) {

        /** 仅当已知安装的是 3.x 或更高版本（在 LSP4IJ 下无法工作）时才为 `false`。 */
        val isCompatible: Boolean
            get() {
                val major = version?.substringBefore('.')?.toIntOrNull() ?: return true
                return major == 2
            }
    }

    fun findNode(): Path? = findOnPathOrCommonDirs(NODE, nodeDirectories())

    fun findNpm(): Path? = findOnPathOrCommonDirs(NPM, nodeDirectories())

    /**
     * `typescript-language-server` 的入口脚本。
     *
     * 该 npm 包的 `bin` 是 `lib/cli.mjs`（6.x）；旧版本使用 `lib/cli.js`。
     * 两者都接受。npm 的 `.cmd`/`.ps1` shim 有意被忽略：
     * 它们只是在同一个脚本上重新执行 `node`。
     */
    fun findTypeScriptLanguageServer(): Path? {
        System.getenv(TYPESCRIPT_SERVER_SCRIPT_ENV)?.takeIf { it.isNotBlank() }?.let { override ->
            val candidate = Paths.get(override)
            if (Files.isRegularFile(candidate)) {
                LOG.info("Using $TYPESCRIPT_SERVER_SCRIPT_ENV: $candidate")
                return candidate
            }
            LOG.warn("$TYPESCRIPT_SERVER_SCRIPT_ENV points at a missing file: $override")
        }

        val candidates = LinkedHashSet<Path>()
        for (root in npmGlobalNodeModulesRoots()) {
            val server = root.resolve(TYPESCRIPT_LANGUAGE_SERVER)
            candidates.add(server.resolve("lib").resolve("cli.mjs"))
            candidates.add(server.resolve("lib").resolve("cli.js"))
        }
        findOnPath(TYPESCRIPT_LANGUAGE_SERVER)?.let { shim ->
            val server = shim.parent?.resolve("node_modules")?.resolve(TYPESCRIPT_LANGUAGE_SERVER)
            if (server != null) {
                candidates.add(server.resolve("lib").resolve("cli.mjs"))
                candidates.add(server.resolve("lib").resolve("cli.js"))
            }
        }

        for (candidate in candidates) {
            if (Files.isRegularFile(candidate)) {
                LOG.info("Found typescript-language-server: $candidate")
                return candidate
            }
        }
        return null
    }

    /**
     * Vue 语言服务器的入口脚本，优先返回兼容的 2.x 版本。
     *
     * @param allowIncompatible 为 `true` 时，即使找到的 3.x 安装无法通过 LSP4IJ 驱动，
     *   也会返回它。连接提供器仅用它来说明问题所在，
     *   而不是报告服务器缺失。
     */
    fun findVueLanguageServer(allowIncompatible: Boolean = false): VueLanguageServerInfo? {
        System.getenv(VUE_SERVER_SCRIPT_ENV)?.takeIf { it.isNotBlank() }?.let { override ->
            val candidate = Paths.get(override)
            if (!Files.isRegularFile(candidate)) {
                LOG.warn("$VUE_SERVER_SCRIPT_ENV points at a missing file: $override")
            } else {
                val info = vueServerInfo(candidate)
                if (info.isCompatible) {
                    LOG.info("Using $VUE_SERVER_SCRIPT_ENV: ${info.script} (${info.version ?: "unknown version"})")
                    return info
                }
                LOG.warn("$VUE_SERVER_SCRIPT_ENV points at @vue/language-server ${info.version}; only 2.x works through LSP4IJ")
                return if (allowIncompatible) info else null
            }
        }

        val candidates = LinkedHashSet<Path>()
        for (root in npmGlobalNodeModulesRoots()) {
            candidates.add(root.resolve(VUE_PACKAGE).resolve("bin").resolve("vue-language-server.js"))
        }
        findOnPath(VUE_LANGUAGE_SERVER)?.let { shim ->
            shim.parent?.resolve("node_modules")?.resolve(VUE_PACKAGE)
                ?.resolve("bin")?.resolve("vue-language-server.js")?.let { candidates.add(it) }
        }

        val found = candidates.filter { Files.isRegularFile(it) }.map { vueServerInfo(it) }
        val compatible = found.firstOrNull { it.isCompatible }
        if (compatible != null) {
            LOG.info("Found @vue/language-server ${compatible.version ?: "?"}: ${compatible.script}")
            return compatible
        }
        val incompatible = found.firstOrNull() ?: return null
        LOG.warn(
            "Found @vue/language-server ${incompatible.version ?: "?"} at ${incompatible.script}, but only the 2.x line " +
                "can be driven by LSP4IJ; install @vue/language-server@2.2.10.",
        )
        return if (allowIncompatible) incompatible else null
    }

    /**
     * 作为 `typescript.tsdk` 交给 Vue 服务器的 TypeScript `lib` 目录。
     *
     * 优先使用全局安装的 TypeScript，因为本插件的安装器会把它放在服务器旁边，
     * 且这一组合经过验证。当只有项目里有 TypeScript 时，
     * 回退到项目本地的 `node_modules/typescript/lib`。
     * TypeScript 7 原生包不提供 `typescript.js`/`tsserver.js`，因此会被跳过，
     * 而不会交给需要 JavaScript 编译器 API 的 2.x Vue 服务器。
     */
    fun findTypeScriptLib(projectBasePath: String?): Path? {
        for (name in listOf(VUE_TSDK_ENV, TYPESCRIPT_TSDK_ENV)) {
            System.getenv(name)?.takeIf { it.isNotBlank() }?.let { override ->
                val candidate = Paths.get(override)
                if (isTypeScriptLib(candidate)) {
                    LOG.info("Using $name: $candidate")
                    return candidate
                }
                LOG.warn("$name does not point at a TypeScript lib directory (typescript.js/tsserver.js missing): $override")
            }
        }

        for (root in npmGlobalNodeModulesRoots()) {
            val candidate = root.resolve(TYPESCRIPT_PACKAGE).resolve("lib")
            if (isTypeScriptLib(candidate)) {
                LOG.info("Found TypeScript lib: $candidate")
                return candidate
            }
        }

        projectBasePath?.takeIf { it.isNotBlank() }?.let { base ->
            val candidate = Paths.get(base, "node_modules", TYPESCRIPT_PACKAGE, "lib")
            if (isTypeScriptLib(candidate)) {
                LOG.info("Found project TypeScript lib: $candidate")
                return candidate
            }
        }
        return null
    }

    /**
     * 服务器和 npm 进程的环境：把 Node.js 和 npm 全局 bin 目录放在 PATH 最前面，
     * 这样启动时没有 shell PATH 的启动器仍然能找到运行时
     * 和所需的辅助二进制文件。
     */
    fun environment(): Map<String, String> {
        val dirs = LinkedHashSet<String>()
        findNode()?.parent?.toString()?.let { dirs.add(it) }
        npmBinDirectories().forEach { dirs.add(it.toString()) }
        if (dirs.isEmpty()) return emptyMap()
        val currentPath = System.getenv("PATH").orEmpty()
        val missing = dirs.filter { dir ->
            currentPath.split(File.pathSeparator).none { it.equals(dir, ignoreCase = SystemInfo.isWindows) }
        }
        if (missing.isEmpty()) return emptyMap()
        return mapOf("PATH" to missing.joinToString(File.pathSeparator) + File.pathSeparator + currentPath)
    }

    /**
     * 可直接运行的 `npm install -g <packages>` 命令；当既找不到 Node.js/npm
     * 也找不到 npm CLI 脚本时返回 `null`。
     *
     * 优先使用 `node <npm-cli.js>`，原因与用 node 启动服务器相同。如果 CLI 脚本不在 Node.js 旁边
     * （Volta 以及某些包管理器的安装方式），则直接执行检测到的 `npm`/`npm.cmd`；
     * JBR 无需 `cmd.exe` 即可运行 `.cmd` shim。
     */
    fun npmCommandLine(packages: List<String>): GeneralCommandLine? {
        if (packages.isEmpty()) return null
        val args = listOf("install", "-g") + packages
        val node = findNode()
        val npmCli = findNpmCliScript()
        if (node != null && npmCli != null) {
            return GeneralCommandLine(node.toString()).apply {
                addParameter(npmCli.toString())
                addParameters(args)
            }
        }
        val npm = findNpm() ?: return null
        return GeneralCommandLine(npm.toString()).apply { addParameters(args) }
    }

    private fun vueServerInfo(script: Path): VueLanguageServerInfo {
        // 由 <root>/@vue/language-server/bin/vue-language-server.js 推导出 <root>/@vue/language-server/package.json
        val packageJson = script.parent?.parent?.resolve("package.json")
        val version = packageJson?.takeIf { Files.isRegularFile(it) }?.let { readVersion(it) }
        return VueLanguageServerInfo(script, version)
    }

    private fun readVersion(packageJson: Path): String? = runCatching {
        val text = Files.readString(packageJson)
        Regex("\"version\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.getOrNull(1)
    }.onFailure { LOG.warn("Could not read the version from $packageJson: ${it.message}") }.getOrNull()

    private fun isTypeScriptLib(lib: Path): Boolean =
        Files.isRegularFile(lib.resolve("typescript.js")) && Files.isRegularFile(lib.resolve("tsserver.js"))

    /**
     * 在当前 PATH 中查找可执行文件，不使用 `PathEnvironmentVariableUtil`：
     * 其 `findExecutableInPathOnAnyOS` 在 2026.3 中已弃用，
     * 而替代方案在 2025.1 基线版本中尚不可用。候选名称覆盖 Windows 上 PATHEXT 中的扩展名
     * （`node.exe`、`npm.cmd`、...）以及 Unix 上的裸名称。
     */
    private fun findOnPath(tool: String): Path? {
        val path = System.getenv("PATH")?.takeIf { it.isNotBlank() } ?: return null
        for (dir in path.split(File.pathSeparatorChar)) {
            if (dir.isBlank()) continue
            for (name in candidateExecutableNames(tool)) {
                val candidate = runCatching { Paths.get(dir, name) }.getOrNull() ?: continue
                if (Files.isRegularFile(candidate)) {
                    LOG.debug("Found '$tool' on the PATH: $candidate")
                    return candidate
                }
            }
        }
        return null
    }

    private fun findOnPathOrCommonDirs(tool: String, extraDirs: List<Path> = emptyList()): Path? {
        findOnPath(tool)?.let { return it }
        for (dir in extraDirs) {
            for (name in candidateExecutableNames(tool)) {
                val candidate = dir.resolve(name)
                if (Files.isRegularFile(candidate)) {
                    LOG.info("Found '$tool' outside the PATH: $candidate")
                    return candidate
                }
            }
        }
        return null
    }

    private fun nodeDirectories(): List<Path> {
        val dirs = LinkedHashSet<Path>()
        System.getenv("NODE_HOME")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it)) }
        System.getenv("NVM_SYMLINK")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it)) }
        System.getenv("VOLTA_HOME")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it, "bin")) }
        System.getenv("ProgramFiles")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it, "nodejs")) }
        System.getenv("ProgramFiles(x86)")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it, "nodejs")) }
        System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
            ?.let { dirs.add(Paths.get(it, "Programs", "nodejs")) }
        System.getenv("APPDATA")?.takeIf { it.isNotBlank() }?.let { appData ->
            // nvm-windows 把每个 Node.js 版本放在 %APPDATA%\nvm\v<version> 中。
            Paths.get(appData, "nvm").toFile().listFiles()?.filter { it.isDirectory }?.forEach { dirs.add(it.toPath()) }
        }
        System.getProperty("user.home")?.let { home ->
            dirs.add(Paths.get(home, ".volta", "bin"))
            dirs.add(Paths.get(home, "scoop", "apps", "nodejs", "current"))
            dirs.add(Paths.get(home, ".local", "bin"))
            // macOS/Linux 上的 nvm。
            Paths.get(home, ".nvm", "versions", "node").toFile().listFiles()?.filter { it.isDirectory }
                ?.forEach { dirs.add(it.toPath().resolve("bin")) }
        }
        if (SystemInfo.isWindows) {
            // 尽力而为，与 PhpToolchain 相同的回退：Node.js 安装在 D: 但未加入 PATH。
            dirs.add(Paths.get("D:\\nodejs"))
        } else {
            dirs.add(Paths.get("/usr/local/bin"))
            dirs.add(Paths.get("/opt/homebrew/bin"))
            dirs.add(Paths.get("/usr/bin"))
        }
        return dirs.filter { Files.isDirectory(it) }
    }

    /** 在受支持的平台上，npm 会把全局包安装在这些根目录下。 */
    private fun npmGlobalNodeModulesRoots(): List<Path> {
        val roots = LinkedHashSet<Path>()
        for (name in listOf("NPM_CONFIG_PREFIX", "npm_config_prefix")) {
            System.getenv(name)?.takeIf { it.isNotBlank() }?.let { roots.add(Paths.get(it, "node_modules")) }
        }
        System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
            ?.let { roots.add(Paths.get(it, "npm", "node_modules")) }
        System.getenv("ProgramFiles")?.takeIf { it.isNotBlank() }
            ?.let { roots.add(Paths.get(it, "nodejs", "node_modules")) }
        System.getenv("ProgramFiles(x86)")?.takeIf { it.isNotBlank() }
            ?.let { roots.add(Paths.get(it, "nodejs", "node_modules")) }
        System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
            ?.let { roots.add(Paths.get(it, "Programs", "nodejs", "node_modules")) }
        System.getProperty("user.home")?.let { home ->
            roots.add(Paths.get(home, ".npm-global", "lib", "node_modules"))
            roots.add(Paths.get(home, ".local", "lib", "node_modules"))
            roots.add(Paths.get(home, ".local", "share", "npm", "lib", "node_modules"))
            // macOS 和 Linux 上的 nvm / Volta：每个已安装的 Node.js 版本对应一个 node_modules。
            for (parent in listOf(
                Paths.get(home, ".nvm", "versions", "node"),
                Paths.get(home, ".volta", "tools", "image", "node"),
            )) {
                parent.toFile().listFiles()?.filter { it.isDirectory }
                    ?.forEach { roots.add(it.toPath().resolve("lib").resolve("node_modules")) }
            }
        }
        roots.add(Paths.get("/usr/local/lib/node_modules"))
        roots.add(Paths.get("/usr/lib/node_modules"))
        roots.add(Paths.get("/opt/homebrew/lib/node_modules"))
        // 也让通过 PATH 上的 npm shim 找到的 `--prefix` / `.npmrc` 前缀可见
        // （例如 C:\Tools\npm\npm.cmd -> C:\Tools\npm\node_modules）。
        findOnPath(NPM)?.parent?.resolve("node_modules")?.let { roots.add(it) }
        return roots.filter { Files.isDirectory(it) }
    }

    /**
     * npm 放置全局可执行文件的位置：Windows 上是 `%APPDATA%\npm`，用户级前缀对应
     * `~/.npm-global/bin`，此外还包括所配置 npm 前缀旁边的目录。
     */
    private fun npmBinDirectories(): List<Path> {
        val dirs = LinkedHashSet<Path>()
        System.getenv("APPDATA")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it, "npm")) }
        for (name in listOf("NPM_CONFIG_PREFIX", "npm_config_prefix")) {
            System.getenv(name)?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it)) }
        }
        System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
            ?.let { dirs.add(Paths.get(it, "Programs", "nodejs")) }
        System.getProperty("user.home")?.let { home ->
            dirs.add(Paths.get(home, ".npm-global", "bin"))
            dirs.add(Paths.get(home, ".local", "bin"))
        }
        return dirs.filter { Files.isDirectory(it) }
    }

    /**
     * 随 Node.js 一起提供的 npm CLI 脚本。使用它而非 `npm.cmd` shim，
     * 以便安装器运行 `node npm-cli.js install -g ...`。
     */
    private fun findNpmCliScript(): Path? {
        val candidates = LinkedHashSet<Path>()
        fun addForNodeDir(dir: Path?) {
            if (dir != null) {
                candidates.add(dir.resolve("node_modules").resolve(NPM).resolve("bin").resolve("npm-cli.js"))
            }
        }
        addForNodeDir(findNode()?.parent)
        nodeDirectories().forEach { addForNodeDir(it) }
        addForNodeDir(findNpm()?.parent)
        candidates.add(Paths.get("/usr/local/lib/node_modules/npm/bin/npm-cli.js"))
        candidates.add(Paths.get("/usr/lib/node_modules/npm/bin/npm-cli.js"))
        candidates.add(Paths.get("/opt/homebrew/lib/node_modules/npm/bin/npm-cli.js"))
        return candidates.firstOrNull { Files.isRegularFile(it) }
    }

    private fun candidateExecutableNames(tool: String): List<String> =
        if (SystemInfo.isWindows) listOf("$tool.exe", "$tool.cmd", "$tool.bat", tool) else listOf(tool)
}
