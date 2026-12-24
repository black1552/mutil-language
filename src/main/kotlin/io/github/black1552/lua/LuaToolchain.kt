package io.github.black1552.lua

import io.github.black1552.compat.PathScanner
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.util.SystemInfo
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * 定位 LuaLS（`lua-language-server`）。
 *
 * 搜索顺序：
 *  1. `LUA_LANGUAGE_SERVER` 环境变量（一个可执行文件，或包含
 *     `bin/lua-language-server` 的目录）；
 *  2. PATH；
 *  3. 常见安装位置，包括 [installDirectory] 使用的目录以及常见的 Windows 位置
 *     （`%LOCALAPPDATA%\Programs\lua-language-server\bin`、
 *     `D:\tools\lua-language-server\bin`、`C:\Program Files\lua-language-server\bin`）。
 *
 * 默认不做任何配置，因此由 [LuaServerInstaller]、包管理器或手动完成的安装
 * 无需修改项目设置即可被发现。
 */
object LuaToolchain {

    private val LOG = logger<LuaToolchain>()

    private const val LUA_LANGUAGE_SERVER = "lua-language-server"
    private const val ENV_OVERRIDE = "LUA_LANGUAGE_SERVER"

    fun executableName(): String =
        if (SystemInfo.isWindows) "$LUA_LANGUAGE_SERVER.exe" else LUA_LANGUAGE_SERVER

    /**
     * [LuaServerInstaller] 放置 LuaLS 的位置。Windows 使用
     * `%LOCALAPPDATA%\Programs\lua-language-server`；其他平台使用 XDG 数据目录
     * （`~/.local/share/lua-language-server`）。
     */
    fun installDirectory(): Path {
        if (SystemInfo.isWindows) {
            val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                ?: Paths.get(System.getProperty("user.home").orEmpty(), "AppData", "Local").toString()
            return Paths.get(localAppData, "Programs", LUA_LANGUAGE_SERVER)
        }
        val dataHome = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
            ?: Paths.get(System.getProperty("user.home").orEmpty(), ".local", "share").toString()
        return Paths.get(dataHome, LUA_LANGUAGE_SERVER)
    }

    /** LuaLS 可执行文件；找不到任何安装时返回 null。 */
    fun findServer(): Path? {
        System.getenv(ENV_OVERRIDE)?.takeIf { it.isNotBlank() }?.let { raw ->
            findServerAt(pathFrom(raw))?.let { candidate ->
                LOG.info("Using $ENV_OVERRIDE: $candidate")
                return candidate
            }
            LOG.warn("$ENV_OVERRIDE points at a missing LuaLS executable: $raw")
        }

        PathScanner.findFirst(LUA_LANGUAGE_SERVER)?.let { candidate ->
            if (isExecutableFile(candidate)) return candidate
        }
        if (SystemInfo.isWindows) {
            PathScanner.findFirst("$LUA_LANGUAGE_SERVER.exe")?.let { candidate ->
                if (isExecutableFile(candidate)) return candidate
            }
        }
        for (candidate in candidatePaths()) {
            if (isExecutableFile(candidate)) {
                LOG.info("Found lua-language-server outside the PATH: $candidate")
                return candidate
            }
        }
        return null
    }

    /**
     * LuaLS 进程的环境：把服务器所在目录放在最前面，这样启动时没有 shell PATH 的启动器
     * 仍然能找到同级文件。LuaLS 本身是自包含的。
     */
    fun environment(): Map<String, String> {
        val server = findServer() ?: return emptyMap()
        val dir = server.parent?.toString() ?: return emptyMap()
        val currentPath = System.getenv("PATH").orEmpty()
        if (currentPath.split(File.pathSeparator).any { it.equals(dir, ignoreCase = SystemInfo.isWindows) }) {
            return emptyMap()
        }
        return mapOf("PATH" to dir + File.pathSeparator + currentPath)
    }

    private fun findServerAt(candidate: Path): Path? {
        if (isExecutableFile(candidate)) return candidate
        if (!Files.isDirectory(candidate)) return null
        for (sub in listOf(candidate.resolve("bin").resolve(executableName()), candidate.resolve(executableName()))) {
            if (isExecutableFile(sub)) return sub
        }
        return null
    }

    private fun candidatePaths(): List<Path> {
        val paths = LinkedHashSet<Path>()
        val installDir = installDirectory()
        paths.add(installDir.resolve("bin").resolve(executableName()))
        paths.add(installDir.resolve(executableName()))

        if (SystemInfo.isWindows) {
            System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                ?.let { addWindowsInstall(paths, Paths.get(it, "Programs", LUA_LANGUAGE_SERVER)) }
            addWindowsInstall(paths, Paths.get("D:\\tools", LUA_LANGUAGE_SERVER))
            System.getenv("ProgramFiles")?.takeIf { it.isNotBlank() }
                ?.let { addWindowsInstall(paths, Paths.get(it, LUA_LANGUAGE_SERVER)) }
            System.getenv("ProgramFiles(x86)")?.takeIf { it.isNotBlank() }
                ?.let { addWindowsInstall(paths, Paths.get(it, LUA_LANGUAGE_SERVER)) }
            System.getProperty("user.home")?.let { home ->
                // Scoop 的 shim 指向当前版本的 bin 目录。
                addWindowsInstall(paths, Paths.get(home, "scoop", "apps", LUA_LANGUAGE_SERVER, "current"))
            }
            System.getenv("ProgramData")?.takeIf { it.isNotBlank() }
                ?.let { addWindowsInstall(paths, Paths.get(it, "chocolatey", "lib", LUA_LANGUAGE_SERVER, "tools")) }
        } else {
            System.getProperty("user.home")?.let { home ->
                paths.add(Paths.get(home, ".local", "bin", LUA_LANGUAGE_SERVER))
                paths.add(Paths.get(home, ".local", "share", LUA_LANGUAGE_SERVER, "bin", LUA_LANGUAGE_SERVER))
                paths.add(Paths.get(home, LUA_LANGUAGE_SERVER, "bin", LUA_LANGUAGE_SERVER))
            }
            paths.add(Paths.get("/usr/local/bin", LUA_LANGUAGE_SERVER))
            paths.add(Paths.get("/opt/homebrew/bin", LUA_LANGUAGE_SERVER))
            paths.add(Paths.get("/usr/bin", LUA_LANGUAGE_SERVER))
            paths.add(Paths.get("/opt", LUA_LANGUAGE_SERVER, "bin", LUA_LANGUAGE_SERVER))
            paths.add(Paths.get("/usr/local", LUA_LANGUAGE_SERVER, "bin", LUA_LANGUAGE_SERVER))
        }
        return paths.toList()
    }

    private fun addWindowsInstall(paths: MutableSet<Path>, root: Path) {
        paths.add(root.resolve("bin").resolve(executableName()))
        paths.add(root.resolve(executableName()))
    }

    private fun isExecutableFile(path: Path): Boolean =
        Files.isRegularFile(path) && Files.isReadable(path) && (SystemInfo.isWindows || Files.isExecutable(path))

    private fun pathFrom(raw: String): Path {
        val home = System.getProperty("user.home").orEmpty()
        val expanded = if (raw.startsWith("~") && home.isNotEmpty()) home + raw.substring(1) else raw
        return Paths.get(expanded)
    }
}
