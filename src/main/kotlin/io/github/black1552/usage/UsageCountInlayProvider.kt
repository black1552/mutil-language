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
import com.intellij.codeInsight.hints.InlayPresentationFactory
import com.intellij.codeInsight.hints.NoSettings
import com.intellij.codeInsight.hints.SettingsKey
import com.intellij.codeInsight.hints.presentation.InlayPresentation
import com.intellij.codeInsight.hints.presentation.PresentationFactory
import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import java.awt.Point
import java.awt.event.MouseEvent
import javax.swing.JComponent
import javax.swing.JPanel

/**
 * Shows the usage count for the declarations that ask for it (see [UsageCounts]).
 *
 * The hint is placed on the line above the declaration and reads `在用 N`. Clicking the hint
 * puts the caret on the declaration and invokes the usages action (LSP4IJ's `LSP.GotoReference`
 * with the platform's Show Usages as a fallback), so the list of call sites is shown.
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
        // One hint per line: two hints at the same line would overlap.
        if (!linesWithHint.add(line)) return true
        val text = "在用 ${hint.count}"
        when (hint.placement) {
            UsagePlacement.BLOCK_ABOVE -> {
                val lineStart = document.getLineStartOffset(line)
                sink.addBlockElement(lineStart, false, true, 0, clickable(text, element))
            }
            UsagePlacement.INLINE_AT_LINE_END -> {
                val lineEnd = document.getLineEndOffset(line)
                sink.addInlineElement(lineEnd, true, clickable(text, element), false)
            }
        }
        return true
    }

    /** Wraps the text so a click on the hint shows the usages of [element]. */
    private fun clickable(text: String, element: PsiElement): InlayPresentation {
        val base = factory.text(text)
        return factory.mouseHandling(
            base,
            object : InlayPresentationFactory.ClickListener {
                override fun onClick(event: MouseEvent, point: Point) {
                    showUsages(element)
                }
            },
            createHoverListener(),
        )
    }

    private fun createHoverListener(): InlayPresentationFactory.HoverListener =
        object : InlayPresentationFactory.HoverListener {
            override fun onHover(event: MouseEvent, point: Point) = Unit
            override fun onHoverFinished() = Unit
        }

    private fun showUsages(element: PsiElement) {
        editor.caretModel.moveToOffset(element.textRange.startOffset)
        val actions = ActionManager.getInstance()
        val action = USAGE_ACTIONS.firstNotNullOfOrNull { actions.getAction(it) } ?: return
        val dataContext = DataManager.getInstance().getDataContext(editor.contentComponent)
        ActionUtil.invokeAction(action, dataContext, ActionPlaces.UNKNOWN, null, null)
    }

    private companion object {
        /** LSP4IJ's references action first; the platform's own as a fallback. */
        val USAGE_ACTIONS = listOf("LSP.GotoReference", "ShowUsages", "FindUsages")
    }
}
