package io.github.black1552.golang.deps

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.openapi.diagnostic.logger
import io.github.black1552.golang.lsp.GoToolchain
import java.io.File
import java.nio.charset.StandardCharsets

/** One Go module as declared in `go.mod`: its module path, version and the directory it lives in. */
data class GoModule(
    val path: String,
    val version: String?,
    val dir: File,
) {
    /**
     * The name shown under External Libraries: exactly what `go.mod` requires, e.g.
     * `github.com/gogf/gf/v2@v2.10.5` (module path + `@` + version).
     */
    val libraryName: String
        get() = if (version.isNullOrBlank()) path else "$path@$version"
}

/** Everything the plugin publishes to the IDE's External Libraries for one project. */
data class GoDependencyLayout(
    /** One entry per downloaded Go module (the module cache, including `Replace` directories). */
    val modules: List<GoModule> = emptyList(),
    /** `$GOROOT/src`: the Go standard library sources. */
    val goRootSources: File? = null,
    /** `vendor/` of a Composer (PHP) project. */
    val phpVendorDirs: List<File> = emptyList(),
) {
    val isEmpty: Boolean
        get() = modules.isEmpty() && goRootSources == null && phpVendorDirs.isEmpty()
}

/**
 * Discovers the on-disk source trees that back the two supported languages:
 *
 *  - Go: `go list -m -json all` (module path, version and module-cache directory) and GOROOT/src
 *  - PHP: the project's Composer `vendor/` directory
 *
 * The modules are published as External Libraries by [GoLibrariesService], one library per
 * module, named exactly as in `go.mod` (`module/path@vX.Y.Z`).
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
        // For a `replace`d module the directory lives in the nested "Replace" object.
        val replaceIndex = objectText.indexOf("\"Replace\"")
        val dirText = if (replaceIndex >= 0) {
            stringField(objectText.substring(replaceIndex), "Dir")
        } else {
            null
        } ?: stringField(objectText, "Dir")
        val dir = dirText?.let(::File) ?: return null
        return GoModule(path, version, dir)
    }

    /** `go list -m -json all` prints concatenated JSON objects; split them on top-level braces. */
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
