package io.github.black1552.php

import io.github.black1552.compat.PathScanner
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.util.SystemInfo
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * 定位 PHP 工具链：`php`、Node.js 运行时以及支持的某种语言服务器
 * （优先 Intelephense；在 PHP 具备 ext-posix 的 macOS/Linux 上支持 phpactor）。
 *
 * 默认不做任何配置：先搜索 PATH，再搜索常见的安装目录，因为从桌面快捷方式
 * 启动的 IDE 往往看不到 shell 的 PATH。`INTELEPHENSE_SCRIPT` 和 `NODE_HOME`
 * 可以显式覆盖这一发现过程。
 */
object PhpToolchain {

    private val LOG = logger<PhpToolchain>()

    private const val PHP = "php"
    private const val NODE = "node"
    private const val PHPACTOR = "phpactor"
    private const val INTELEPHENSE = "intelephense"

    fun executableName(base: String): String = if (SystemInfo.isWindows) "$base.exe" else base

    fun findPhp(): Path? = findOnPathOrCommonDirs(PHP)

    /** Intelephense 运行在 Node.js 上，因此其启动器需要 node 可执行文件和 JS 入口文件。 */
    fun findNode(): Path? = findOnPathOrCommonDirs(NODE, nodeDirectories())

    fun findPhpactor(): Path? = findOnPathOrCommonDirs(PHPACTOR, composerBinDirectories())

    /**
     * Intelephense 入口脚本（`intelephense.js`）。直接发现脚本（而不是 npm 的
     * `.cmd` shim）可以让命令行在 Windows 上无需 `cmd /c` 包装即可执行，
     * 并且在 macOS/Linux 上行为一致。
     */
    fun findIntelephenseScript(): Path? {
        System.getenv("INTELEPHENSE_SCRIPT")?.takeIf { it.isNotBlank() }?.let { override ->
            val candidate = Paths.get(override)
            if (Files.isRegularFile(candidate)) {
                LOG.info("Using INTELEPHENSE_SCRIPT: $candidate")
                return candidate
            }
            LOG.warn("INTELEPHENSE_SCRIPT points at a missing file: $override")
        }
        for (root in npmGlobalNodeModulesRoots()) {
            val candidate = root.resolve(INTELEPHENSE).resolve("lib").resolve("intelephense.js")
            if (Files.isRegularFile(candidate)) {
                LOG.info("Found Intelephense: $candidate")
                return candidate
            }
        }
        // npm shim 位于 node_modules 旁边；根据 shim 所在目录推导脚本位置。
        PathScanner.findFirst(INTELEPHENSE)?.let { shim ->
            val root = shim.parent?.resolve("node_modules")
            val candidate = root?.resolve(INTELEPHENSE)?.resolve("lib")?.resolve("intelephense.js")
            if (candidate != null && Files.isRegularFile(candidate)) {
                LOG.info("Found Intelephense next to its shim: $candidate")
                return candidate
            }
        }
        return null
    }

    /**
     * 语言服务器进程的环境：把 node 和 PHP 所在目录放到最前面，
     * 这样由未继承 shell PATH 的启动器启动的服务器仍能找到其运行时。
     */
    fun environment(): Map<String, String> {
        val dirs = LinkedHashSet<String>()
        findNode()?.parent?.toString()?.let { dirs.add(it) }
        findPhp()?.parent?.toString()?.let { dirs.add(it) }
        if (dirs.isEmpty()) return emptyMap()
        val currentPath = System.getenv("PATH").orEmpty()
        val missing = dirs.filter { dir -> currentPath.split(File.pathSeparator).none { it.equals(dir, ignoreCase = true) } }
        if (missing.isEmpty()) return emptyMap()
        return mapOf("PATH" to missing.joinToString(File.pathSeparator) + File.pathSeparator + currentPath)
    }

    private fun findOnPathOrCommonDirs(tool: String, extraDirs: List<Path> = emptyList()): Path? {
        PathScanner.findFirst(tool)?.let { return it }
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
        System.getenv("ProgramFiles")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it, "nodejs")) }
        System.getenv("ProgramFiles(x86)")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it, "nodejs")) }
        System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
            ?.let { dirs.add(Paths.get(it, "Programs", "nodejs")) }
        dirs.add(Paths.get("D:\\nodejs"))
        return dirs.filter { Files.isDirectory(it) }
    }

    /** npm 在受支持的平台上将全局包安装在这些根目录下。 */
    private fun npmGlobalNodeModulesRoots(): List<Path> {
        val roots = LinkedHashSet<Path>()
        System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
            ?.let { roots.add(Paths.get(it, "npm", "node_modules")) }
        System.getenv("ProgramFiles")?.takeIf { it.isNotBlank() }
            ?.let { roots.add(Paths.get(it, "nodejs", "node_modules")) }
        System.getProperty("user.home")?.let { home ->
            roots.add(Paths.get(home, ".npm-global", "lib", "node_modules"))
            roots.add(Paths.get(home, ".nvm", "versions", "node")) // 尽力而为；版本目录还需要再深一层
        }
        roots.add(Paths.get("/usr/local/lib/node_modules"))
        roots.add(Paths.get("/usr/lib/node_modules"))
        return roots.toList()
    }

    /** Composer 会把 `phpactor` 安装到其全局 vendor bin 目录，通常不在 PATH 中。 */
    private fun composerBinDirectories(): List<Path> {
        val dirs = LinkedHashSet<Path>()
        System.getenv("COMPOSER_HOME")?.takeIf { it.isNotBlank() }
            ?.let { dirs.add(Paths.get(it, "vendor", "bin")) }
        System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
            ?.let { dirs.add(Paths.get(it, "Composer", "vendor", "bin")) }
        System.getProperty("user.home")?.let { home ->
            dirs.add(Paths.get(home, ".composer", "vendor", "bin"))
            dirs.add(Paths.get(home, ".config", "composer", "vendor", "bin"))
        }
        return dirs.toList()
    }

    private fun candidateExecutableNames(tool: String): List<String> =
        if (SystemInfo.isWindows) listOf("$tool.bat", "$tool.cmd", "$tool.exe", tool) else listOf(tool)
}
