package io.github.black1552.golang.deps

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.openapi.diagnostic.logger
import io.github.black1552.golang.lsp.GoToolchain
import java.io.File
import java.nio.charset.StandardCharsets

/** `go.mod` 中声明的一个 Go 模块：其模块路径、版本以及所在目录。 */
data class GoModule(
    val path: String,
    val version: String?,
    val dir: File,
) {
    /**
     * 在 External Libraries 下显示的名称：与 `go.mod` 中要求的完全一致，例如
     * `github.com/gogf/gf/v2@v2.10.5`（模块路径 + `@` + 版本）。
     */
    val libraryName: String
        get() = if (version.isNullOrBlank()) path else "$path@$version"
}

/** 插件为一个项目发布到 IDE 的 External Libraries 的全部内容。 */
data class GoDependencyLayout(
    /** 每个已下载的 Go 模块对应一个条目（来自模块缓存，包括 `Replace` 指定的目录）。 */
    val modules: List<GoModule> = emptyList(),
    /** `$GOROOT/src`：Go 标准库源码。 */
    val goRootSources: File? = null,
    /** Composer（PHP）项目的 `vendor/` 目录。 */
    val phpVendorDirs: List<File> = emptyList(),
) {
    val isEmpty: Boolean
        get() = modules.isEmpty() && goRootSources == null && phpVendorDirs.isEmpty()
}

/**
 * 发现为这两种受支持语言提供支撑的磁盘源码目录树：
 *
 *  - Go：`go list -m -json all`（模块路径、版本和模块缓存目录）以及 GOROOT/src
 *  - PHP：项目中的 Composer `vendor/` 目录
 *
 * 这些模块由 [GoLibrariesService] 发布为 External Libraries，每个模块对应一个库，
 * 名称与 `go.mod` 中完全一致（`module/path@vX.Y.Z`）。
 */
object GoDependencies {

    private val LOG = logger<GoDependencies>()

    fun load(go: File?, moduleDir: File): GoDependencyLayout {
        val modules = if (go == null) {
            emptyList()
        } else {
            val listJson = run(go, moduleDir, listOf("list", "-m", "-json", "all"))
            listJson?.let { parseModules(it, moduleDir) } ?: emptyList()
        }
        val goRootSrc = if (go == null) {
            null
        } else {
            run(go, moduleDir, listOf("env", "GOROOT"))
                ?.lineSequence()
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
                ?.let { File(it, "src") }
                ?.takeIf { it.isDirectory }
        }
        val phpVendor = File(moduleDir, "vendor").takeIf { it.isDirectory }?.let(::listOf) ?: emptyList()

        LOG.info(
            "Dependencies discovered for ${moduleDir.path}: ${modules.size} Go modules, " +
                (goRootSrc?.let { "GOROOT sources $it" } ?: "no GOROOT sources") +
                ", ${phpVendor.size} PHP vendor directories" +
                (modules.take(3).joinToString("") { "; sample: ${it.libraryName} -> ${it.dir}" }),
        )
        return GoDependencyLayout(modules, goRootSrc, phpVendor)
    }

    private fun run(go: File, directory: File, args: List<String>): String? = try {
        val commandLine = GeneralCommandLine(go.absolutePath)
            .withWorkDirectory(directory.absolutePath)
            .withCharset(StandardCharsets.UTF_8)
        commandLine.addParameters(args)
        commandLine.withEnvironment(GoToolchain.environment())
        val result = CapturingProcessHandler(commandLine).runProcess(120_000)
        if (result.exitCode == 0) {
            result.stdout
        } else {
            LOG.warn("go ${args.joinToString(" ")} failed with ${result.exitCode}: ${result.stderr}")
            null
        }
    } catch (t: Throwable) {
        LOG.warn("Could not run go ${args.joinToString(" ")}", t)
        null
    }

    private fun parseModules(json: String, projectDir: File): List<GoModule> {
        val projectPath = projectDir.absolutePath
        return splitJsonObjects(json)
            .mapNotNull { objectText -> parseModule(objectText) }
            .filter { it.dir.isDirectory }
            .filter { it.dir.absolutePath != projectPath }
            .distinctBy { it.libraryName to it.dir.absolutePath }
            .sortedBy { it.libraryName.lowercase() }
    }

    private fun parseModule(objectText: String): GoModule? {
        val path = stringField(objectText, "Path") ?: return null
        val version = stringField(objectText, "Version")
        // 对于被 `replace` 的模块，目录位于嵌套的 "Replace" 对象中。
        val replaceIndex = objectText.indexOf("\"Replace\"")
        val dirText = if (replaceIndex >= 0) {
            stringField(objectText.substring(replaceIndex), "Dir")
        } else {
            null
        } ?: stringField(objectText, "Dir")
        val dir = dirText?.let(::File) ?: return null
        return GoModule(path, version, dir)
    }

    /** `go list -m -json all` 会输出首尾相接的多个 JSON 对象；按顶层花括号将它们拆分。 */
    private fun splitJsonObjects(json: String): List<String> {
        val objects = ArrayList<String>()
        var depth = 0
        var inString = false
        var escaped = false
        var start = -1
        for (index in json.indices) {
            val c = json[index]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> {
                    if (depth == 0) start = index
                    depth++
                }
                '}' -> {
                    depth--
                    if (depth == 0 && start >= 0) {
                        objects.add(json.substring(start, index + 1))
                        start = -1
                    }
                }
            }
        }
        return objects
    }

    private fun stringField(objectText: String, name: String): String? {
        val match = Regex("\"$name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(objectText) ?: return null
        return unescapeJson(match.groupValues[1])
    }

    private fun unescapeJson(value: String): String {
        if (!value.contains('\\')) return value
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    '\\', '"', '/' -> out.append(next)
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'r' -> out.append('\r')
                    else -> out.append(next)
                }
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }
}
