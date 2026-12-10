package io.github.black1552.golang.editor

import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionPlaces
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
 * Restores "Go to Declaration **or Usages**" on a declaration.
 *
 * On a usage, gopls answers `textDocument/definition` and LSP4IJ navigates - that already
 * works. On the declaration itself gopls answers with the caret's own position, the platform
 * sees a target it is already on, and reports "Cannot find declaration to go to".
 *
 * IntelliJ would normally show usages instead, but it decides that from the PSI: it looks for
 * a named declaration under the caret. This plugin's PSI is a flat token stream with no such
 * node (see docs/parser.md), so the platform never takes that branch.
 *
 * The token stream is enough to answer the narrower question "is this identifier the name in a
 * declaration", which is a syntactic question - exactly the half this plugin owns. When it is,
 * a synthetic target is returned whose navigation opens Find Usages, which LSP4IJ answers over
 * `textDocument/references`.
 */
/** What kind of thing a declaration name declares, as the usages popup titles it. */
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
 * Classifies a declaration name from the token stream alone.
 *
 * Shared by the Ctrl+B handler and the usages popup title, so both agree on what counts as a
 * declaration and on what to call it.
 */
internal object GoDeclarations {

    private val DECLARING_KEYWORDS = mapOf(
        "type" to GoDeclarationKind.TYPE,
        "func" to GoDeclarationKind.FUNCTION,
        "var" to GoDeclarationKind.VARIABLE,
        "const" to GoDeclarationKind.CONSTANT,
    )

    /** A receiver list is a handful of tokens; anything longer is not one. */
    private const val MAX_RECEIVER_TOKENS = 64

    /**
     * The kind of declaration [element] names, or null when it names nothing.
     *
     * Covers `type T`, `func f`, `var v`, `const c`, `v := ...` and the name in
     * `func (r Receiver) Name(...)`. Struct fields and parameters are not covered: those need
     * to know which construct encloses them, and a miss costs nothing beyond the message
     * Ctrl+B gave before.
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
     * `func (r Receiver) Name(...)` - the name is preceded by the receiver's closing paren.
     *
     * Walking back over matched parens to the receiver's `(` and finding `func` in front of it
     * is exact rather than a guess: paren counting is not parsing, and the flat token stream
     * supports it. The walk is bounded because it runs on every Ctrl-hover.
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
        /** LSP4IJ's references action first; the platform's own as a fallback if it is gone. */
        val LSP_REFERENCE_ACTIONS = listOf("LSP.GotoReference", "ShowUsages", "FindUsages")
    }

    override fun getParent(): PsiElement = declaration

    override fun getName(): String = declaration.text

    override fun canNavigate(): Boolean = true

    override fun navigate(requestFocus: Boolean) {
        val project = declaration.project
        val editor = FileEditorManagerCompat.getInstance(project).selectedTextEditor ?: return
        val actions = ActionManager.getInstance()
        // LSP4IJ's own action asks gopls for references only, and renders them in the same
        // popup the platform uses. The platform's ShowUsages goes through LSP4IJ's usage
        // searcher instead, which folds implementations and type definitions in beside the
        // references - on an interface method that means every other implementer of the
        // method in the standard library, which is not what Ctrl+B means anywhere else.
        val action = LSP_REFERENCE_ACTIONS.firstNotNullOfOrNull { actions.getAction(it) } ?: return
        val dataContext = DataManager.getInstance().getDataContext(editor.contentComponent)
        ActionUtil.invokeAction(action, dataContext, ActionPlaces.UNKNOWN, null, null)
    }
}
