package io.github.black1552.golang.deps

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.openapi.diagnostic.logger
import io.github.black1552.golang.lsp.GoToolchain
import java.io.File
import java.nio.charset.StandardCharsets

/** Everything the plugin publishes to the IDE's External Libraries for one project. */
data class GoDependencyLayout(
    /** One directory per downloaded Go module (the module cache). */
    val moduleSourceDirs: List<File> = emptyList(),
    /** `$GOROOT/src`: the Go standard library sources. */
    val goRootSources: File? = null,
    /** `vendor/` of a Composer (PHP) project. */
    val phpVendorDirs: List<File> = emptyList(),
) {
    val isEmpty: Boolean
        get() = moduleSourceDirs.isEmpty() && goRootSources == null && phpVendorDirs.isEmpty()
}

/**
 * Discovers the on-disk source trees that back the two supported languages:
 *
 *  - Go: `go list -m -json all` (module cache, including `Replace` directories) and GOROOT/src
 *  - PHP: the project's Composer `vendor/` directory
 *
 * The directories are published as External Libraries by [GoLibrariesService].
 */
object GoDependencies {

    private val LOG = logger<GoDependencies>()

    fun load(go: File?, moduleDir: File): GoDependencyLayout {
        val moduleDirs = if (go == null) {
            emptyList()
        } else {
            val listJson = run(go, moduleDir, listOf("list", "-m", "-json", "all"))
            listJson?.let(::parseModuleDirs)
                ?.map(::File)
                ?.filter { it.isDirectory }
                ?.filter { it.absolutePath != moduleDir.absolutePath }
                ?.distinctBy { it.absolutePath }
                ?: emptyList()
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
            "Dependencies discovered for ${moduleDir.path}: ${moduleDirs.size} Go module directories, " +
                (goRootSrc?.let { "GOROOT sources $it" } ?: "no GOROOT sources") +
                ", ${phpVendor.size} PHP vendor directories",
        )
        return GoDependencyLayout(moduleDirs, goRootSrc, phpVendor)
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

    /** `go list -m -json all` prints one JSON object per module; only the `Dir` fields matter. */
    private val DIR_LINE = Regex("\"Dir\"\\s*:\\s*\"(.*?)\"\\s*,?\\s*$")

    private fun parseModuleDirs(json: String): List<String> =
        json.lineSequence()
            .mapNotNull { line -> DIR_LINE.find(line.trim())?.groupValues?.get(1)?.let(::unescapeJson) }
            .toList()

    private fun unescapeJson(value: String): String =
        value.replace("\\\\", "\\").replace("\\/", "/").replace("\\\"", "\"")
}
