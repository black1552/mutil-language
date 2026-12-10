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
 * Shows the current usage count next to Go/PHP declarations (functions, methods, types/structs,
 * variables and constants) - just the number, as an inline inlay hint after the declared name.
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

    override val previewText: String get() = "3"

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
    editor: Editor,
) : InlayHintsCollector {

    private val factory = PresentationFactory(editor)
    private val hints: Map<PsiElement, Int> by lazy { UsageCounts.compute(file) }

    override fun collect(element: PsiElement, editor: Editor, sink: InlayHintsSink): Boolean {
        val count = hints[element] ?: return true
        sink.addInlineElement(element.textRange.endOffset, true, factory.text(count.toString()), false)
        return true
    }
}
