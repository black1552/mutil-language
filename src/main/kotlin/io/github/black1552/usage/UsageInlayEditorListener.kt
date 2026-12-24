package io.github.black1552.usage

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorCustomElementRenderer
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.editor.event.EditorFactoryListener
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseListener
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.util.Alarm
import com.intellij.util.ui.UIUtil
import io.github.black1552.golang.lang.GoLanguage
import io.github.black1552.php.PhpLanguage
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Font
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 为 Go 和 PHP 编辑器渲染可点击的 `在用 N` 用法计数提示。
 *
 * 这些提示直接通过稳定的 [com.intellij.openapi.editor.InlayModel] 添加
 * （声明行上方的块级 inlay、行尾的内联 inlay），而不是使用实验性的经典或声明式
 * inlay-hints API。这样既能保证插件的 Plugin Verifier 报告不含已弃用和实验性 API 用法，
 * 又能保留原有行为：计数显示在声明上方，点击计数会打开用法弹窗，
 * 并在文档变化或编辑器重新获得焦点时刷新计数。
 */
class UsageInlayEditorListener : EditorFactoryListener {

    private val states = WeakHashMap<Editor, EditorUsageInlays>()

    override fun editorCreated(event: EditorFactoryEvent) {
        val editor = event.editor
        if (editor.isDisposed || editor.isViewer) return
        if (editor.editorKind != com.intellij.openapi.editor.EditorKind.MAIN_EDITOR) return
        val file = FileDocumentManager.getInstance().getFile(editor.document) ?: return
        val extension = file.extension?.lowercase() ?: return
        if (extension != "go" && extension != "php" && extension != "phtml") return
        if (states.containsKey(editor)) return
        states[editor] = EditorUsageInlays(editor)
    }

    override fun editorReleased(event: EditorFactoryEvent) {
        states.remove(event.editor)?.dispose()
    }
}

/**
 * 每个编辑器的状态：当前 inlay、文档/焦点/鼠标监听器，以及防抖定时器
 * （在后台重新计算 [UsageCounts]，并在 EDT 上替换 inlay）。
 */
private class EditorUsageInlays(private val editor: Editor) : Disposable {

    private val alarm = Alarm(Alarm.ThreadToUse.SWING_THREAD, this)
    private val generation = AtomicInteger()
    @Volatile
    private var disposed = false
    private var current: List<Inlay<*>> = emptyList()

    private val documentListener = object : DocumentListener {
        override fun documentChanged(event: DocumentEvent) = schedule()
    }

    private val focusListener = object : FocusAdapter() {
        override fun focusGained(e: FocusEvent) = schedule()
    }

    private val mouseListener = object : EditorMouseListener {
        override fun mouseClicked(event: EditorMouseEvent) {
            if (event.isConsumed) return
            val inlay = event.inlay ?: return
            val renderer = inlay.renderer as? UsageTextRenderer ?: return
            event.consume()
            UsageActions.showUsages(editor, renderer.declarationOffset)
        }
    }

    init {
        editor.document.addDocumentListener(documentListener, this)
        editor.addEditorMouseListener(mouseListener, this)
        editor.contentComponent.addFocusListener(focusListener)
        schedule(initial = true)
    }

    private fun schedule(initial: Boolean = false) {
        if (disposed || editor.isDisposed) return
        alarm.cancelAllRequests()
        // 少量防抖可避免每次按键都重新计算。
        alarm.addRequest({ refresh() }, if (initial) 120 else 500)
    }

    private fun refresh() {
        if (disposed || editor.isDisposed) return
        val project = editor.project ?: return
        if (project.isDisposed) return
        val file = PsiDocumentManager.getInstance(project).getPsiFile(editor.document) ?: return
        if (file.language != GoLanguage && file.language != PhpLanguage) return
        val requestId = generation.incrementAndGet()
        ApplicationManager.getApplication().executeOnPooledThread {
            if (disposed || editor.isDisposed || project.isDisposed) return@executeOnPooledThread
            val hints: Map<PsiElement, UsageHint> = try {
                ReadAction.nonBlocking<Map<PsiElement, UsageHint>> { UsageCounts.compute(file) }
                    .executeSynchronously()
            } catch (_: Throwable) {
                // 索引未就绪、文件已失效或读取被取消：跳过本轮；
                // 之后的文档/焦点/PSI 事件会再调度一轮。
                return@executeOnPooledThread
            }
            ApplicationManager.getApplication().invokeLater(
                {
                    if (requestId != generation.get() || disposed || editor.isDisposed) return@invokeLater
                    if (project.isDisposed || !file.isValid) return@invokeLater
                    apply(hints)
                    if (DumbService.getInstance(project).isDumb) {
                        DumbService.getInstance(project).runWhenSmart { schedule() }
                    }
                },
                ModalityState.any(),
            )
        }
    }

    private fun apply(hints: Map<PsiElement, UsageHint>) {
        for (inlay in current) {
            if (inlay.isValid) inlay.dispose()
        }
        current = emptyList()
        val newInlays = ArrayList<Inlay<*>>()
        val document = editor.document
        val linesWithHint = HashSet<Int>()
        val model = editor.inlayModel
        for ((element, hint) in hints) {
            if (!element.isValid) continue
            val line = document.getLineNumber(element.textRange.startOffset)
            // 每行最多一个提示：同一行若有两个行上方提示会互相重叠。
            if (!linesWithHint.add(line)) continue
            val renderer = UsageTextRenderer("在用 ${hint.count}", element.textRange.startOffset)
            val inlay: Inlay<*>? = when (hint.placement) {
                UsagePlacement.BLOCK_ABOVE -> model.addBlockElement(
                    document.getLineStartOffset(line),
                    false,
                    true,
                    0,
                    renderer,
                )
                UsagePlacement.INLINE_AT_LINE_END -> model.addInlineElement(
                    document.getLineEndOffset(line),
                    true,
                    renderer,
                )
            }
            if (inlay != null) newInlays.add(inlay)
        }
        current = newInlays
    }

    override fun dispose() {
        disposed = true
        generation.incrementAndGet()
        alarm.cancelAllRequests()
        for (inlay in current) {
            if (inlay.isValid) inlay.dispose()
        }
        current = emptyList()
        if (!editor.isDisposed) {
            editor.document.removeDocumentListener(documentListener)
            editor.removeEditorMouseListener(mouseListener)
            editor.contentComponent.removeFocusListener(focusListener)
        }
    }
}

/**
 * 绘制一个 `在用 N` 提示，并记录声明偏移量供点击处理使用。
 */
private class UsageTextRenderer(
    private val text: String,
    val declarationOffset: Int,
) : EditorCustomElementRenderer {

    /**
     * 编辑器字体通常不含中文字形，直接使用会把“在用”画成方框；
     * UIUtil.getFontWithFallbackIfNeeded 会按文本补上 CJK 回退字体。
     */
    private fun fontFor(inlay: Inlay<*>): Font {
        val base = inlay.editor.colorsScheme.getFont(EditorFontType.PLAIN)
        return UIUtil.getFontWithFallbackIfNeeded(base, text)
    }

    override fun calcWidthInPixels(inlay: Inlay<*>): Int {
        val editor = inlay.editor
        return editor.component.getFontMetrics(fontFor(inlay)).stringWidth(text) + HORIZONTAL_PADDING * 2
    }

    override fun calcHeightInPixels(inlay: Inlay<*>): Int = inlay.editor.lineHeight

    override fun paint(inlay: Inlay<*>, g: Graphics, targetRegion: Rectangle, textAttributes: TextAttributes) {
        val editor = inlay.editor
        val scheme = editor.colorsScheme
        val g2 = g.create() as Graphics2D
        try {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g2.font = fontFor(inlay)
            g2.color = textAttributes.foregroundColor ?: scheme.defaultForeground
            val metrics = g2.fontMetrics
            val baseline = targetRegion.y + (targetRegion.height - metrics.height) / 2 + metrics.ascent
            g2.drawString(text, targetRegion.x + HORIZONTAL_PADDING, baseline)
        } finally {
            g2.dispose()
        }
    }

    private companion object {
        const val HORIZONTAL_PADDING: Int = 2
    }
}
