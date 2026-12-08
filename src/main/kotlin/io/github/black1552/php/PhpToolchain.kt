package io.github.black1552.php

import com.intellij.execution.configurations.PathEnvironmentVariableUtil
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.util.SystemInfo
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Locates the PHP toolchain: `php`, a Node.js runtime and one of the supported language servers
 * (Intelephense is preferred; phpactor is supported on macOS/Linux where PHP has ext-posix).
 *
 * Nothing is configured by default: the PATH is searched first, then the common installation
 * directories, because an IDE started from a desktop shortcut often does not see the shell's
 * PATH. `INTELEPHENSE_SCRIPT` and `NODE_HOME` can override the discovery explicitly.
 */
object PhpToolchain {

    private val LOG = logger<PhpToolchain>()

    private const val PHP = "php"
    private const val NODE = "node"
    private const val PHPACTOR = "phpactor"
    private const val INTELEPHENSE = "intelephense"

    fun executableName(base: String): String = if (SystemInfo.isWindows) "$base.exe" else base

    fun findPhp(): Path? = findOnPathOrCommonDirs(PHP)

    /** Intelephense runs on Node.js, so its launcher needs a node executable and its JS entry. */
    fun findNode(): Path? = findOnPathOrCommonDirs(NODE, nodeDirectories())

    fun findPhpactor(): Path? = findOnPathOrCommonDirs(PHPACTOR, composerBinDirectories())

    /**
     * The Intelephense entry script (`intelephense.js`). Discovering the script (instead of the
     * npm `.cmd` shim) keeps the command line process-executable on Windows without a `cmd /c`
     * wrapper, and works the same way on macOS/Linux.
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
        // npm shims live next to node_modules; derive the script from the shim's directory.
        PathEnvironmentVariableUtil.findExecutableInPathOnAnyOS(INTELEPHENSE)?.let { shim ->
            val root = shim.toPath().parent?.resolve("node_modules")
            val candidate = root?.resolve(INTELEPHENSE)?.resolve("lib")?.resolve("intelephense.js")
            if (candidate != null && Files.isRegularFile(candidate)) {
                LOG.info("Found Intelephense next to its shim: $candidate")
                return candidate
            }
        }
        return null
    }

    /**
     * Environment for the language server process: put the node and PHP directories first so a
     * server started by a launcher without the shell PATH can still find its runtime.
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
        PathEnvironmentVariableUtil.findExecutableInPathOnAnyOS(tool)?.let { return it.toPath() }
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

    /** npm installs global packages under these roots on the supported platforms. */
    private fun npmGlobalNodeModulesRoots(): List<Path> {
        val roots = LinkedHashSet<Path>()
        System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
            ?.let { roots.add(Paths.get(it, "npm", "node_modules")) }
        System.getenv("ProgramFiles")?.takeIf { it.isNotBlank() }
            ?.let { roots.add(Paths.get(it, "nodejs", "node_modules")) }
        System.getProperty("user.home")?.let { home ->
            roots.add(Paths.get(home, ".npm-global", "lib", "node_modules"))
            roots.add(Paths.get(home, ".nvm", "versions", "node")) // best effort; version dirs need another level
        }
        roots.add(Paths.get("/usr/local/lib/node_modules"))
        roots.add(Paths.get("/usr/lib/node_modules"))
        return roots.toList()
    }

    /** Composer installs `phpactor` into its global vendor bin directory, often off-PATH. */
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
