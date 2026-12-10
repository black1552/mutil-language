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
 * Shows the current usage count at the end of the line that declares a Go/PHP symbol
 * (functions, methods, types/structs/classes, variables and constants), formatted as
 * `在用 N` - only the count, appended in the same line after the last character of the declaration line.
 *
 * The counts come from [UsageCounts]: a text/index based occurrence count over the declaration's
 * scope (project for exported Go names and PHP top-level symbols, package directory for
 * unexported Go names, the file for PHP variables). Registered for both the Go and PHP
 * languages through the platform's `codeInsight.inlayProvider` extension point.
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
    private val hints: Map<PsiElement, Int> by lazy { UsageCounts.compute(file) }
    private val linesWithHint = HashSet<Int>()

    override fun collect(element: PsiElement, editor: Editor, sink: InlayHintsSink): Boolean {
        val count = hints[element] ?: return true
        val document = editor.document
        val line = document.getLineNumber(element.textRange.startOffset)
        // One hint per line: a line can declare several things (e.g. two PHP variables), and
        // two identical hints at the same line-end offset would overlap.
        if (!linesWithHint.add(line)) return true
        val lineEndOffset = document.getLineEndOffset(line)
        sink.addInlineElement(lineEndOffset, true, factory.text("在用 $count"), false)
        return true
    }
}
