package io.github.black1552.golang.format

import io.github.black1552.compat.PathScanner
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
 * 为 Go 文件提供 **Reformat Code** 功能。
 *
 * 本插件在 IDE 中并不自带原生 Go 格式化器。当用户保留 Go 的默认设置（制表符）
 * 且已安装 `gofmt` 时，文档会使用 `gofmt` 格式化，它是 Go 的规范格式化器。
 * 当配置为使用空格，或未安装 `gofmt` 时，则会使用能识别花括号的
 * [BraceIndentFormatter]，按照 Settings | Editor | Code Style | Go 中的缩进设置
 * 重新缩进文档。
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

/** 纯格式化逻辑，放在服务之外，以便编辑器和测试共用。 */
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

    /** 通过 stdin 运行 `gofmt` 并返回其 stdout；若 gofmt 缺失或运行失败则返回 null。 */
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
        PathScanner.findFirst("gofmt")?.toFile()?.let { return it }
        // gofmt 通常与 go 二进制文件位于同一目录（D:\Go\bin\gofmt.exe）。
        GoToolchain.findGo()?.parent?.resolve(GoToolchain.executableName("gofmt"))?.toFile()
            ?.takeIf { it.isFile }
            ?.let { return it }
        return null
    }

    private val LOG = logger<GoCodeFormatter>()
}
