// The classic inlay-hints API (com.intellij.codeInsight.hints) is annotated @ApiStatus.Experimental
// as a package. The plugin intentionally uses it for the inline usage-count hints: it is the
// API available across all supported IDE versions (2025.1+).
@file:Suppress("UnstableApiUsage")

package io.github.black1552.usage

import com.intellij.codeInsight.hints.ChangeListener
import com.intellij.codeInsight.hints.ImmediateConfigurable
import com.intellij.codeInsight.hints.InlayHintsCollector
import com.intellij.codeInsight.hints.InlayHintsProvider
import com.intellij.codeInsight.hints.InlayHintsSink
import com.intellij.codeInsight.hints.NoSettings
import com.intellij.codeInsight.hints.SettingsKey
import com.intellij.codeInsight.hints.presentation.PresentationFactory
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import javax.swing.JComponent
import javax.swing.JPanel

/**
 * Shows the current usage count for Go/PHP declarations, formatted as `在用 N`.
 *
 * The placement depends on what is declared, as requested by the user:
 *
 *  - functions/methods and type/struct/class declarations: a **block hint above the line**;
 *  - variables and constants: an **inline hint at the end of the declaration line**;
 *  - PHP constants stay inline, PHP class/interface/trait/enum go above the line.
 *
 * Counts come from [UsageCounts]: a text/index based occurrence count over the declaration's
 * scope (project for exported Go names and PHP top-level symbols, package directory for
 * unexported Go names, the enclosing block for Go locals, the file for PHP variables).
 */
class UsageCountInlayProvider : InlayHintsProvider<NoSettings> {

    override fun getCollectorFor(
        file: PsiFile,
        editor: Editor,
        settings: NoSettings,
        sink: InlayHintsSink,
    ): InlayHintsCollector = UsageCountCollector(file, editor)

    override fun createSettings(): NoSettings = NoSettings()

    override val name: String get() = "Usage count"

    override val key: SettingsKey<NoSettings> get() = KEY

    override val previewText: String get() = "在用 3"

    override fun createConfigurable(settings: NoSettings): ImmediateConfigurable =
        object : ImmediateConfigurable {
            override fun createComponent(listener: ChangeListener): JComponent = JPanel()
            override val mainCheckboxText: String get() = "Show usage counts of declarations"
        }

    private companion object {
        val KEY = SettingsKey<NoSettings>("multiLanguage.usageCount")
    }
}

private class UsageCountCollector(
    private val file: PsiFile,
    private val editor: Editor,
) : InlayHintsCollector {

    private val factory = PresentationFactory(editor)
    private val hints: Map<PsiElement, UsageHint> by lazy { UsageCounts.compute(file) }
    private val linesWithHint = HashSet<Int>()

    override fun collect(element: PsiElement, editor: Editor, sink: InlayHintsSink): Boolean {
        val hint = hints[element] ?: return true
        val document = editor.document
        val line = document.getLineNumber(element.textRange.startOffset)
        // One hint per line: a line can declare several things, and two hints at the same
        // line position would overlap.
        if (!linesWithHint.add(line)) return true
        val text = "在用 ${hint.count}"
        when (hint.placement) {
            UsagePlacement.BLOCK_ABOVE -> {
                val lineStart = document.getLineStartOffset(line)
                sink.addBlockElement(lineStart, false, true, 0, factory.text(text))
            }
            UsagePlacement.INLINE_AT_LINE_END -> {
                val lineEnd = document.getLineEndOffset(line)
                sink.addInlineElement(lineEnd, true, factory.smallText(text), false)
            }
        }
        return true
    }
}
