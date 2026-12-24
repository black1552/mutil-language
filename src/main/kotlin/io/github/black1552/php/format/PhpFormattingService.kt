package io.github.black1552.php.format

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
import io.github.black1552.php.PhpLanguage

/**
 * 为 PHP 文件提供 **Reformat Code** 功能。
 *
 * 插件没有基于 PHP 解析器的格式化模型，因此重新格式化依赖于 [BraceIndentFormatter]
 * 的括号感知重缩进，并由 Settings | Editor | Code Style | PHP 的缩进选项驱动
 * （按 PSR-12 默认使用空格，若配置了制表符则使用制表符）。
 * 换行、字符串、注释以及缩进之后的所有内容都会保留。
 */
class PhpFormattingService : AbstractDocumentFormattingService() {

    override fun getFeatures(): Set<FormattingService.Feature> =
        setOf(FormattingService.Feature.AD_HOC_FORMATTING)

    override fun canFormat(file: PsiFile): Boolean {
        if (file.language == PhpLanguage) return true
        val extension = file.virtualFile?.extension?.lowercase()
        return extension == "php" || extension == "phtml"
    }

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
            LOG.warn("Could not read the PHP indent options", t)
            return
        }
        val original = document.text
        val formatted = try {
            PhpCodeFormatter.format(original, indentOptions)
        } catch (t: Throwable) {
            LOG.warn("PHP formatting failed", t)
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
        val LOG = logger<PhpFormattingService>()
    }
}

/** 纯格式化逻辑，置于服务之外，以便编辑器和测试共用。 */
object PhpCodeFormatter {

    fun format(text: String, indentOptions: CommonCodeStyleSettings.IndentOptions): String {
        if (text.isEmpty()) return text
        val unit = if (indentOptions.USE_TAB_CHARACTER) {
            "\t"
        } else {
            " ".repeat(indentOptions.INDENT_SIZE.coerceAtLeast(1))
        }
        return BraceIndentFormatter.reindent(
            text = text,
            unit = unit,
            lineCommentPrefixes = setOf("//", "#"),
        )
    }
}
