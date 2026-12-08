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
 * Serves **Reformat Code** for PHP files.
 *
 * The plugin has no PHP parser-backed formatting model, so reformatting is the brace-aware
 * re-indentation from [BraceIndentFormatter], driven by the indent options of
 * Settings | Editor | Code Style | PHP (spaces by default per PSR-12, tabs if configured).
 * Line breaks, strings, comments and everything after the indentation are preserved.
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

/** Pure formatting logic, kept outside the service so the editor and tests can share it. */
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
