package io.github.black1552.golang.lsp

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.configurations.PathEnvironmentVariableUtil
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.util.SystemInfo
import io.github.black1552.golang.settings.GoSettings
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Locates the Go toolchain. Nothing here is configured by default: the plugin looks
 * in the same places a terminal would, and only falls back to the explicit paths
 * from [GoSettings] when they are set.
 */
object GoToolchain {

    private val LOG = logger<GoToolchain>()

    private const val GOPLS = "gopls"
    private const val GO = "go"

    /** Cached result of `go env GOPATH` / `go env GOBIN`; discovery is not free. */
    @Volatile
    private var cachedGoBinDir: Path? = null

    fun executableName(base: String): String = if (SystemInfo.isWindows) "$base.exe" else base

    fun findGopls(): Path? = find(GOPLS, GoSettings.getInstance().goplsPath)

    fun findGo(): Path? = find(GO, GoSettings.getInstance().goPath)

    fun dropCaches() {
        cachedGoBinDir = null
    }

    private fun find(tool: String, configuredPath: String): Path? {
        configuredPath.trim().takeIf { it.isNotEmpty() }?.let { raw ->
            val path = Paths.get(expandUserHome(raw))
            return if (isExecutable(path)) path else null
        }

        val name = executableName(tool)

        PathEnvironmentVariableUtil.findInPath(name)?.let { return it.toPath() }
        PathEnvironmentVariableUtil.findInPath(tool)?.let { return it.toPath() }

        for (dir in candidateBinDirs()) {
            val candidate = dir.resolve(name)
            if (isExecutable(candidate)) return candidate
        }
        return null
    }

    private fun candidateBinDirs(): List<Path> {
        val dirs = LinkedHashSet<Path>()

        System.getenv("GOBIN")?.takeIf { it.isNotBlank() }?.let { dirs.add(Paths.get(it)) }
        System.getenv("GOPATH")?.takeIf { it.isNotBlank() }?.let { gopath ->
            gopath.split(File.pathSeparator)
                .filter { it.isNotBlank() }
                .forEach { dirs.add(Paths.get(it, "bin")) }
        }
        System.getProperty("user.home")?.let { dirs.add(Paths.get(it, "go", "bin")) }
        goEnvBinDir()?.let { dirs.add(it) }

        // Common installation locations for the go distribution itself.
        if (SystemInfo.isWindows) {
            dirs.add(Paths.get("C:\\Program Files\\Go\\bin"))
            System.getenv("LOCALAPPDATA")?.let { dirs.add(Paths.get(it, "Programs", "Go", "bin")) }
        } else {
            dirs.add(Paths.get("/usr/local/go/bin"))
            dirs.add(Paths.get("/opt/homebrew/bin"))
            dirs.add(Paths.get("/usr/local/bin"))
        }
        return dirs.toList()
    }

    /** Asks the go binary where it installs tools. Result is cached for the session. */
    private fun goEnvBinDir(): Path? {
        cachedGoBinDir?.let { return it }

        val go = PathEnvironmentVariableUtil.findInPath(executableName(GO))
            ?: PathEnvironmentVariableUtil.findInPath(GO)
            ?: return null

        val output = runCatching {
            val commandLine = GeneralCommandLine(go.absolutePath, "env", "GOBIN", "GOPATH")
                .withCharset(StandardCharsets.UTF_8)
            CapturingProcessHandler(commandLine).runProcess(5_000)
        }.getOrElse {
            LOG.info("Unable to run 'go env': " + it.message)
            return null
        }

        if (output.exitCode != 0) return null

        val lines = output.stdout.lines().map { it.trim().trim('"') }.filter { it.isNotEmpty() }
        val gobin = lines.getOrNull(0)
        val gopath = lines.getOrNull(1)

        val result = when {
            !gobin.isNullOrBlank() -> Paths.get(gobin)
            !gopath.isNullOrBlank() -> Paths.get(gopath.split(File.pathSeparator).first(), "bin")
            else -> null
        }
        cachedGoBinDir = result
        return result
    }

    /** Accepts paths such as ~/go/bin/gopls that a user typed into the settings. */
    private fun expandUserHome(path: String): String =
        if (path.startsWith("~")) System.getProperty("user.home") + path.substring(1) else path

    private fun isExecutable(path: Path): Boolean = Files.isRegularFile(path) && Files.isReadable(path)

    /**
     * Environment for the gopls process: the IDE is often started from a launcher that
     * does not see the user's shell PATH, so the go directory is prepended explicitly.
     */
    fun environment(): Map<String, String> {
        val go = findGo() ?: return emptyMap()
        val goDir = go.parent?.toString() ?: return emptyMap()
        val currentPath = System.getenv("PATH").orEmpty()
        if (currentPath.split(File.pathSeparator).any { it.equals(goDir, ignoreCase = true) }) {
            return emptyMap()
        }
        return mapOf("PATH" to goDir + File.pathSeparator + currentPath)
    }
}
