package io.github.black1552.compat

import com.intellij.openapi.util.SystemInfo
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * 在 `PATH` 中查找可执行文件。
 *
 * 它替代 `PathEnvironmentVariableUtil.findFirst`，后者在 2026.3 平台中被标记为
 * `@ApiStatus.Experimental`（旧的 `findInPath` / `findExecutableInPathOnAnyOS`
 * 方法也已弃用）。使用我们自己的小型扫描器，可使插件不依赖已弃用和实验性的平台 API，
 * 同时保持相同行为：按顺序搜索 `PATH`，在 Windows 上对不带扩展名的可执行文件名
 * 依次尝试 `PATHEXT` 中的扩展名（例如 `gopls` -> `gopls.exe`、`gopls.cmd` 等）。
 */
object PathScanner {

    private val WINDOWS_EXTENSIONS = listOf(".exe", ".cmd", ".bat", ".com")

    fun findFirst(name: String): Path? {
        if (name.isBlank()) return null
        // 显式给出的绝对路径（可能带有盘符或目录前缀）优先。
        runCatching { Paths.get(name) }.getOrNull()
            ?.takeIf { it.isAbsolute && isExecutableFile(it) }
            ?.let { return it }

        val candidates = candidateNames(name)
        val path = System.getenv("PATH").orEmpty()
        for (entry in path.split(File.pathSeparatorChar)) {
            val dir = entry.trim().trim('"')
            if (dir.isEmpty()) continue
            val base = runCatching { Paths.get(dir) }.getOrNull() ?: continue
            for (candidate in candidates) {
                val file = runCatching { base.resolve(candidate) }.getOrNull() ?: continue
                if (isExecutableFile(file)) return file.toAbsolutePath().normalize()
            }
        }
        return null
    }

    private fun isExecutableFile(path: Path): Boolean =
        if (SystemInfo.isWindows) Files.isRegularFile(path) else Files.isExecutable(path)

    private fun candidateNames(name: String): List<String> {
        if (!SystemInfo.isWindows) return listOf(name)
        val result = LinkedHashSet<String>()
        result.add(name)
        val lower = name.lowercase()
        if (WINDOWS_EXTENSIONS.none { lower.endsWith(it) }) {
            val fromEnv = System.getenv("PATHEXT").orEmpty()
                .split(';')
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
            val extensions = if (fromEnv.isNotEmpty()) fromEnv else WINDOWS_EXTENSIONS
            for (extension in extensions) result.add(name + extension)
        }
        return result.toList()
    }
}
