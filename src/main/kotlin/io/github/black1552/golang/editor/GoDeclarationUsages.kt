package io.github.black1552.golang.editor

import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.ActionUiKind
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.editor.Editor
import io.github.black1552.compat.FileEditorManagerCompat
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiWhiteSpace
import com.intellij.psi.impl.FakePsiElement
import com.intellij.psi.util.PsiTreeUtil
import io.github.black1552.golang.lang.GoLanguage

/**
 * 在声明上恢复“转到声明 **或用法**”功能。
 *
 * 在用法上，gopls 会响应 `textDocument/definition`，LSP4IJ 随之导航——这本来就能正常工作。
 * 而在声明自身上，gopls 返回的是光标所在位置，平台看到目标就是当前位置，
 * 于是报告“Cannot find declaration to go to”。
 *
 * IntelliJ 通常会改为显示用法，但它是根据 PSI 决定的：它会查找光标下的具名声明。
 * 本插件的 PSI 是扁平的 token 流，没有这样的节点（见 docs/parser.md），
 * 因此平台永远不会走这条分支。
 *
 * 仅凭 token 流就足以回答更窄的问题：“这个标识符是否是声明中的名称”。
 * 这是一个语法问题——正好是本插件负责的那一半。当答案为是时，
 * 会返回一个合成目标，其导航会打开 Find Usages，而 LSP4IJ 会通过
 * `textDocument/references` 来响应。
 */
/** 声明名称所声明的种类，用法弹窗即以此作为标题。 */
internal enum class GoDeclarationKind(val displayName: String) {
    TYPE("Type"),
    FUNCTION("Function"),
    METHOD("Method"),
    VARIABLE("Variable"),
    CONSTANT("Constant"),
}

class GoGotoDeclarationHandler : GotoDeclarationHandler {

    override fun getGotoDeclarationTargets(
        sourceElement: PsiElement?,
        offset: Int,
        editor: Editor?,
    ): Array<PsiElement>? {
        val element = sourceElement ?: return null
        if (element.language != GoLanguage) return null
        if (element.node?.elementType != GoLanguage.tokens.IDENTIFIER) return null
        if (GoDeclarations.kindAt(element) == null) return null
        return arrayOf(ShowUsagesTarget(element))
    }

}

/**
 * 仅根据 token 流对声明名称进行分类。
 *
 * 由 Ctrl+B 处理器和用法弹窗标题共用，因此二者对什么算声明以及如何称呼它
 * 保持一致。
 */
internal object GoDeclarations {

    private val DECLARING_KEYWORDS = mapOf(
        "type" to GoDeclarationKind.TYPE,
        "func" to GoDeclarationKind.FUNCTION,
        "var" to GoDeclarationKind.VARIABLE,
        "const" to GoDeclarationKind.CONSTANT,
    )

    /** 接收者列表只有寥寥几个 token；更长的不可能是接收者列表。 */
    private const val MAX_RECEIVER_TOKENS = 64

    /**
     * [element] 所命名的声明种类；若它没有命名任何声明则返回 null。
     *
     * 覆盖 `type T`、`func f`、`var v`、`const c`、`v := ...`，以及
     * `func (r Receiver) Name(...)` 中的名称。不包括结构体字段和参数：
     * 判断它们需要知道其外层结构；而漏判只会得到 Ctrl+B 之前给出的
     * 那条消息，别无其他代价。
     */
    fun kindAt(element: PsiElement): GoDeclarationKind? {
        if (element.language != GoLanguage) return null
        if (element.node?.elementType != GoLanguage.tokens.IDENTIFIER) return null

        val previous = previousMeaningful(element)
        if (previous != null && previous.node?.elementType == GoLanguage.tokens.KEYWORD) {
            DECLARING_KEYWORDS[previous.text]?.let { return it }
        }
        if (nextMeaningful(element)?.text == ":=") return GoDeclarationKind.VARIABLE
        return if (isMethodName(element)) GoDeclarationKind.METHOD else null
    }

    /**
     * `func (r Receiver) Name(...)`——名称前面是接收者的右括号。
     *
     * 越过配对的括号回溯到接收者的 `(`，并确认它前面是 `func`，这是一种精确判断
     * 而非猜测：括号计数不是解析，扁平的 token 流就足以支持这一做法。由于每次
     * Ctrl 悬停都会执行，该回溯过程设有长度上限。
     */
    private fun isMethodName(element: PsiElement): Boolean {
        if (nextMeaningful(element)?.node?.elementType != GoLanguage.tokens.LPAREN) return false

        var current = previousMeaningful(element)
        if (current?.node?.elementType != GoLanguage.tokens.RPAREN) return false

        var depth = 0
        var steps = 0
        while (current != null && steps++ < MAX_RECEIVER_TOKENS) {
            when (current.node?.elementType) {
                GoLanguage.tokens.RPAREN -> depth++
                GoLanguage.tokens.LPAREN -> {
                    depth--
                    if (depth == 0) {
                        val before = previousMeaningful(current)
                        return before?.node?.elementType == GoLanguage.tokens.KEYWORD &&
                            before.text == "func"
                    }
                }
            }
            current = previousMeaningful(current)
        }
        return false
    }

    private fun previousMeaningful(element: PsiElement): PsiElement? =
        generateSequence(PsiTreeUtil.prevLeaf(element, true)) { PsiTreeUtil.prevLeaf(it, true) }
            .firstOrNull { it !is PsiWhiteSpace && it !is PsiComment }

    private fun nextMeaningful(element: PsiElement): PsiElement? =
        generateSequence(PsiTreeUtil.nextLeaf(element, true)) { PsiTreeUtil.nextLeaf(it, true) }
            .firstOrNull { it !is PsiWhiteSpace && it !is PsiComment }
}

private class ShowUsagesTarget(private val declaration: PsiElement) : FakePsiElement() {

    private companion object {
        /** 优先使用 LSP4IJ 的引用动作；若其不存在，则回退到平台自带的动作。 */
        val LSP_REFERENCE_ACTIONS = listOf("LSP.GotoReference", "ShowUsages", "FindUsages")
    }

    override fun getParent(): PsiElement = declaration

    override fun getName(): String = declaration.text

    override fun canNavigate(): Boolean = true

    override fun navigate(requestFocus: Boolean) {
        val project = declaration.project
        val editor = FileEditorManagerCompat.getInstance(project).selectedTextEditor ?: return
        val actions = ActionManager.getInstance()
        // LSP4IJ 自带的动作只向 gopls 请求引用，并把它们渲染在与平台
        // 相同的弹窗中。平台的 ShowUsages 则走 LSP4IJ 的用法
        // 搜索器，它会把实现和类型定义一并归入引用结果——对于接口方法，
        // 这意味着标准库中该方法的每一个其他实现者都会出现，
        // 而这并非 Ctrl+B 在其他任何地方的含义。
        val action = LSP_REFERENCE_ACTIONS.firstNotNullOfOrNull { actions.getAction(it) } ?: return
        val dataContext = DataManager.getInstance().getDataContext(editor.contentComponent)
        // 与 `invokeAction` 过去为非弹窗位置构造的事件相同；`UNKNOWN` 不是弹窗
        // 位置，因此 UI 类型为 NONE。
        val event = AnActionEvent.createEvent(
            action,
            dataContext,
            null,
            ActionPlaces.UNKNOWN,
            ActionUiKind.NONE,
            null,
        )
        ActionUtil.performAction(action, event)
    }
}
