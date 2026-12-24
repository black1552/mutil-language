package io.github.black1552.python

import io.github.black1552.compat.PathScanner
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.util.SystemInfo
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * 定位 Python 语言服务器工具链：Node.js、npm CLI 以及 basedpyright（优先）
 * 或 pyright（回退）的 JavaScript 入口点。
 *
 * 默认不做任何配置：先搜索 PATH，再搜索常见的安装目录，因为从桌面快捷方式
 * 启动的 IDE 往往看不到 shell 的 PATH。`BASEDPYRIGHT_SCRIPT`、`PYRIGHT_SCRIPT`、
 * `NODE_HOME`、`NPM_CLI_JS` 和 `NPM_CONFIG_PREFIX` 可以显式覆盖发现过程。
 *
 * Windows 上的 npm `.cmd` shim 无法被 Java 的进程启动器直接执行，因此
 * 提供者用 `node` 运行包的 `langserver.index.js`。直接发现脚本而不是
 * shim 在 macOS 和 Linux 上同样有效，而且不需要 `cmd /c` 包装器。
 */
object PythonToolchain {

    private val LOG = logger<PythonToolchain>()

    private const val NODE = "node"
    private const val NPM = "npm"
    private const val BASEDPYRIGHT = "basedpyright"
    private const val PYRIGHT = "pyright"
    private const val BASEDPYRIGHT_LANGSERVER = "basedpyright-langserver"
    private const val PYRIGHT_LANGSERVER = "pyright-langserver"

    /** 两个 npm 包（basedpyright 是 pyright 的分支）都使用这个入口文件。 */
    private const val SERVER_ENTRY = "langserver.index.js"

    /** [findServer] 解析出的是哪个服务器；用于日志消息和诊断。 */
    enum class ServerKind(val displayName: String) {
        BASEDPYRIGHT("basedpyright"),
        PYRIGHT("pyright"),
    }

    /**
     * 已解析服务器的命令前缀。[command] 已经包含 Node.js
     * 可执行文件和 JavaScript 入口（或在 Unix 上是独立的启动器）；
     * 连接提供者会追加 `--stdio`。
     */
    data class Server(val kind: ServerKind, val command: List<String>) {

        val description: String
            get() = command.joinToString(" ")
    }

    fun findNode(): Path? = findOnPathOrCommonDirs(NODE, nodeDirectories())

    fun findNpm(): Path? = findOnPathOrCommonDirs(NPM, emptyList())

    /**
     * 已安装的 basedpyright 包的 JavaScript 入口，未找到则为 null。
     * `BASEDPYRIGHT_SCRIPT` 可以指向入口文件或包目录。
     */
    fun findBasedPyrightScript(): Path? =
        findServerScript(BASEDPYRIGHT, BASEDPYRIGHT_LANGSERVER, "BASEDPYRIGHT_SCRIPT")

    /** pyright 包的 JavaScript 入口，仅在 basedpyright 缺失时使用。 */
    fun findPyrightScript(): Path? =
        findServerScript(PYRIGHT, PYRIGHT_LANGSERVER, "PYRIGHT_SCRIPT")

    /**
     * 解析首选服务器：先 basedpyright，再 pyright。在 Unix 上，PATH 中独立的
     * `basedpyright-langserver` / `pyright-langserver` 启动器可作为最后手段；
     * 在 Windows 上 npm shim 是 `.cmd` 文件，绝不会被直接运行。
     */
    fun findServer(): Server? {
        val node = findNode()
        if (node != null) {
            findBasedPyrightScript()?.let { script ->
                return Server(ServerKind.BASEDPYRIGHT, listOf(node.toString(), script.toString()))
            }
        }
        findStandaloneServer(BASEDPYRIGHT_LANGSERVER)?.let { executable ->
            return Server(ServerKind.BASEDPYRIGHT, listOf(executable.toString()))
        }
        if (node != null) {
            findPyrightScript()?.let { script ->
                return Server(ServerKind.PYRIGHT, listOf(node.toString(), script.toString()))
            }
        }
        findStandaloneServer(PYRIGHT_LANGSERVER)?.let { executable ->
            return Server(ServerKind.PYRIGHT, listOf(executable.toString()))
        }
        return null
    }

    /**
     * 语言服务器进程的环境：把 Node.js 目录放到最前面，这样由未继承
     * shell PATH 的启动器启动的服务器仍能找到其运行时。
     */
    fun environment(): Map<String, String> {
        val dirs = LinkedHashSet<String>()
        findNode()?.parent?.toString()?.let { dirs.add(it) }
        if (dirs.isEmpty()) return emptyMap()
        val currentPath = System.getenv("PATH").orEmpty()
        val missing = dirs.filter { dir ->
            currentPath.split(File.pathSeparator).none { existing ->
                existing.equals(dir, ignoreCase = SystemInfo.isWindows)
            }
        }
        if (missing.isEmpty()) return emptyMap()
        return mapOf("PATH" to missing.joinToString(File.pathSeparator) + File.pathSeparator + currentPath)
    }

    /**
     * 定位 npm CLI 的 JavaScript 入口（`npm-cli.js`），以便安装器在各平台上
     * 都能用 `node` 运行它。`NPM_CLI_JS` 可覆盖搜索。
     */
    fun findNpmCli(): Path? {
        System.getenv("NPM_CLI_JS")?.takeIf { it.isNotBlank() }?.let { raw ->
            val candidate = pathFrom(raw)
            if (Files.isRegularFile(candidate)) {
                LOG.info("Using NPM_CLI_JS: $candidate")
                return candidate
            }
            LOG.warn("NPM_CLI_JS points at a missing file: $raw")
        }

        val node = findNode() ?: return null
        val nodeBin = node.parent ?: return null
        val candidates = LinkedHashSet<Path>()
        // Windows：<node>\node_modules\npm\bin\npm-cli.js
        candidates.add(nodeBin.resolve("node_modules").resolve(NPM).resolve("bin").resolve("npm-cli.js"))
        // Unix（系统包、Homebrew、nvm）：<prefix>/lib/node_modules/npm/bin/npm-cli.js
        candidates.add(
            nodeBin.resolve("..").resolve("lib").resolve("node_modules")
                .resolve(NPM).resolve("bin").resolve("npm-cli.js").normalize(),
        )
        candidates.add(
            nodeBin.resolve("..").resolve("node_modules")
                .resolve(NPM).resolve("bin").resolve("npm-cli.js").normalize(),
        )
        PathScanner.findFirst(NPM)?.parent?.let { npmBin ->
            candidates.add(npmBin.resolve("node_modules").resolve(NPM).resolve("bin").resolve("npm-cli.js"))
            candidates.add(
                npmBin.resolve("..").resolve("lib").resolve("node_modules")
                    .resolve(NPM).resolve("bin").resolve("npm-cli.js").normalize(),
            )
        }
        System.getenv("APPDATA")?.takeIf { it.isNotBlank() }?.let { appData ->
            candidates.add(Paths.get(appData, "npm", "node_modules", NPM, "bin", "npm-cli.js"))
        }
        for (candidate in candidates) {
            if (Files.isRegularFile(candidate)) {
                LOG.info("Found npm CLI: $candidate")
                return candidate
            }
        }
        return null
    }

    private fun findServerScript(serverName: String, shimName: String, environmentOverride: String): Path? {
        System.getenv(environmentOverride)?.takeIf { it.isNotBlank() }?.let { raw ->
            val candidate = pathFrom(raw)
            if (Files.isRegularFile(candidate)) {
                LOG.info("Using $environmentOverride: $candidate")
                return candidate
            }
            val entry = candidate.resolve(SERVER_ENTRY)
            if (Files.isRegularFile(entry)) {
                LOG.info("Using $environmentOverride: $entry")
                return entry
            }
            LOG.warn("$environmentOverride points at a missing file: $raw")
        }

        for (root in npmGlobalNodeModulesRoots()) {
            val candidate = root.resolve(serverName).resolve(SERVER_ENTRY)
            if (Files.isRegularFile(candidate)) {
                LOG.info("Found $serverName: $candidate")
                return candidate
            }
        }

        // npm shim 位于 node_modules 旁边，或在 Unix 上相隔一层 lib 目录。
        // 这里也覆盖了不在上述列表中的自定义前缀。
        PathScanner.findFirst(shimName)?.parent?.let { bin ->
            val roots = listOf(
                bin.resolve("node_modules"),
                bin.resolve("..").resolve("lib").resolve("node_modules").normalize(),
            )
            for (root in roots) {
                val candidate = root.resolve(serverName).resolve(SERVER_ENTRY)
                if (Files.isRegularFile(candidate)) {
                    LOG.info("Found $serverName next to its shim: $candidate")
                    return candidate
                }
            }
        }
        return null
    }

    private fun findStandaloneServer(shimName: String): Path? {
        if (SystemInfo.isWindows) return null
        val candidate = PathScanner.findFirst(shimName) ?: return null
        return if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) candidate else null
    }

    private fun findOnPathOrCommonDirs(tool: String, extraDirs: List<Path>): Path? {
        // 在 Windows 上优先使用真正的 node.exe，而不是 node.cmd shim。
        if (SystemInfo.isWindows) {
            PathScanner.findFirst("$tool.exe")?.let { candidate ->
                if (isExecutableFile(candidate)) return candidate
            }
        }
        PathScanner.findFirst(tool)?.let { candidate ->
            if (isExecutableFile(candidate)) return candidate
        }
        for (dir in extraDirs) {
            for (name in candidateExecutableNames(tool)) {
                val candidate = dir.resolve(name)
                if (isExecutableFile(candidate)) {
                    LOG.info("Found '$tool' outside the PATH: $candidate")
                    return candidate
                }
            }
        }
        return null
    }

    private fun isExecutableFile(path: Path): Boolean = Files.isRegularFile(path) && Files.isReadable(path)

    private fun nodeDirectories(): List<Path> {
        val dirs = LinkedHashSet<Path>()
        System.getenv("NODE_HOME")?.takeIf { it.isNotBlank() }?.let { dirs.add(pathFrom(it)) }
        // nvm-windows 将 NVM_SYMLINK 指向当前活动的 Node.js 目录。
        System.getenv("NVM_SYMLINK")?.takeIf { it.isNotBlank() }?.let { dirs.add(pathFrom(it)) }
        System.getenv("ProgramFiles")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it, "nodejs")) }
        System.getenv("ProgramFiles(x86)")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it, "nodejs")) }
        System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
            ?.let { dirs.add(Paths.get(it, "Programs", "nodejs")) }
        dirs.add(Paths.get("D:\\nodejs"))
        if (!SystemInfo.isWindows) {
            dirs.add(Paths.get("/usr/local/bin"))
            dirs.add(Paths.get("/opt/homebrew/bin"))
            dirs.add(Paths.get("/usr/bin"))
        }
        return dirs.filter { Files.isDirectory(it) }
    }

    /** npm 在受支持的平台上将全局包安装在这些根目录下。 */
    private fun npmGlobalNodeModulesRoots(): List<Path> {
        val roots = LinkedHashSet<Path>()
        for (variable in listOf("NPM_CONFIG_PREFIX", "npm_config_prefix")) {
            System.getenv(variable)?.takeIf { it.isNotBlank() }?.let { prefix ->
                val base = pathFrom(prefix)
                roots.add(base.resolve("node_modules"))
                roots.add(base.resolve("lib").resolve("node_modules"))
            }
        }
        System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
            ?.let { roots.add(Paths.get(it, "npm", "node_modules")) }
        System.getenv("ProgramFiles")?.takeIf { it.isNotBlank() }
            ?.let { roots.add(Paths.get(it, "nodejs", "node_modules")) }
        System.getProperty("user.home")?.let { home ->
            roots.add(Paths.get(home, ".npm-global", "lib", "node_modules"))
            roots.add(Paths.get(home, ".local", "lib", "node_modules"))
        }
        roots.add(Paths.get("/usr/local/lib/node_modules"))
        roots.add(Paths.get("/usr/lib/node_modules"))
        roots.add(Paths.get("/opt/homebrew/lib/node_modules"))

        // 从 Node.js 二进制和 npm shim 推导全局根目录。这覆盖了 nvm、
        // Homebrew 以及上述固定列表不知道的自定义前缀。
        findNode()?.parent?.let { bin ->
            roots.add(bin.resolve("node_modules"))
            roots.add(bin.resolve("..").resolve("lib").resolve("node_modules").normalize())
            roots.add(bin.resolve("..").resolve("node_modules").normalize())
        }
        for (shim in listOf(BASEDPYRIGHT_LANGSERVER, PYRIGHT_LANGSERVER, NPM)) {
            PathScanner.findFirst(shim)?.parent?.let { bin ->
                roots.add(bin.resolve("node_modules"))
                roots.add(bin.resolve("..").resolve("lib").resolve("node_modules").normalize())
            }
        }
        return roots.toList()
    }

    private fun candidateExecutableNames(tool: String): List<String> =
        if (SystemInfo.isWindows) listOf("$tool.exe", "$tool.cmd", "$tool.bat", tool) else listOf(tool)

    private fun pathFrom(raw: String): Path {
        val home = System.getProperty("user.home").orEmpty()
        val expanded = if (raw.startsWith("~") && home.isNotEmpty()) home + raw.substring(1) else raw
        return Paths.get(expanded)
    }
}
