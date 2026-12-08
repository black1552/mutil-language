package io.github.black1552.golang.format

import com.intellij.execution.configurations.PathEnvironmentVariableUtil
import com.intellij.formatting.FormattingContext
import com.intellij.formatting.service.AbstractDocumentFormattingService
import com.intellij.formatting.service.FormattingService
import com.intellij.lang.ImportOptimizer
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.editor.Document
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile
import com.intellij.psi.codeStyle.CommonCodeStyleSettings
import io.github.black1552.format.BraceIndentFormatter
import io.github.black1552.golang.lang.GoLanguage
import io.github.black1552.golang.lsp.GoToolchain
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Serves **Reformat Code** for Go files.
 *
 * The IDE has no native Go formatter in this plugin. When the user keeps the Go default (tabs)
 * and `gofmt` is installed, the document is formatted with `gofmt`, which is the canonical Go
 * formatter. When spaces are configured, or `gofmt` is not installed, the brace-aware
 * [BraceIndentFormatter] re-indents the document with the indentation from
 * Settings | Editor | Code Style | Go.
 */
class GoFormattingService : AbstractDocumentFormattingService() {

    override fun getFeatures(): Set<FormattingService.Feature> =
        setOf(FormattingService.Feature.AD_HOC_FORMATTING)

    override fun canFormat(file: PsiFile): Boolean =
        file.language == GoLanguage || file.virtualFile?.extension.equals("go", ignoreCase = true)

    override fun formatDocument(
        document: Document,
        ranges: List<TextRange>,
        context: FormattingContext,
        quick: Boolean,
        stopOnErrors: Boolean,
    ) {
        val file = context.containingFile ?: return
        val indentOptions = try {
            context.codeStyleSettings.getIndentOptionsByFile(file) ?: context.codeStyleSettings.getIndentOptions()
        } catch (t: Throwable) {
            LOG.warn("Could not read the Go indent options", t)
            return
        }
        val original = document.text
        val formatted = try {
            GoCodeFormatter.format(original, indentOptions)
        } catch (t: Throwable) {
            LOG.warn("Go formatting failed", t)
            return
        }
        if (formatted != original) replaceText(document, formatted)
    }

    override fun getImportOptimizers(file: PsiFile): Set<ImportOptimizer> = emptySet()

    private fun replaceText(document: Document, text: String) {
        val application = ApplicationManager.getApplication()
        if (application.isWriteAccessAllowed) {
            document.setText(text)
        } else {
            application.runWriteAction { document.setText(text) }
        }
    }

    private companion object {
        val LOG = logger<GoFormattingService>()
    }
}

/** Pure formatting logic, kept outside the service so the editor and tests can share it. */
object GoCodeFormatter {

    fun format(text: String, indentOptions: CommonCodeStyleSettings.IndentOptions): String {
        if (text.isEmpty()) return text
        val useTabs = indentOptions.USE_TAB_CHARACTER
        if (useTabs) {
            gofmt(text)?.let { return it }
        }
        val unit = if (useTabs) "\t" else " ".repeat(indentOptions.INDENT_SIZE.coerceAtLeast(1))
        return BraceIndentFormatter.reindent(
            text = text,
            unit = unit,
            lineCommentPrefixes = setOf("//"),
            rawStringDelimiter = '`',
        )
    }

    /** Runs `gofmt` over stdin and returns its stdout, or null when gofmt is missing or fails. */
    private fun gofmt(text: String): String? {
        val executable = findGofmt() ?: return null
        return try {
            val process = ProcessBuilder(executable.absolutePath)
                .redirectErrorStream(true)
                .start()
            process.outputStream.use { stdin -> stdin.write(text.toByteArray(StandardCharsets.UTF_8)) }
            val output = process.inputStream.readBytes().toString(StandardCharsets.UTF_8)
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                null
            } else if (process.exitValue() == 0) {
                output
            } else {
                null
            }
        } catch (t: Throwable) {
            LOG.warn("Could not run gofmt", t)
            null
        }
    }

    private fun findGofmt(): File? {
        PathEnvironmentVariableUtil.findExecutableInPathOnAnyOS("gofmt")?.let { return it }
        // gofmt usually lives next to the go binary (D:\Go\bin\gofmt.exe).
        GoToolchain.findGo()?.parent?.resolve(GoToolchain.executableName("gofmt"))?.toFile()
            ?.takeIf { it.isFile }
            ?.let { return it }
        return null
    }

    private val LOG = logger<GoCodeFormatter>()
}
