package io.github.black1552.usage

import com.intellij.lang.ASTNode
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.TokenType
import com.intellij.psi.impl.source.tree.LeafPsiElement
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.PsiSearchHelper
import com.intellij.psi.search.UsageSearchContext
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiTreeUtil
import io.github.black1552.golang.editor.GoDeclarationKind
import io.github.black1552.golang.editor.GoDeclarations
import io.github.black1552.golang.lang.GoLanguage
import io.github.black1552.php.PhpLanguage
import io.github.black1552.php.PhpTokenTypes

/** Where the usage-count hint for one declaration should be rendered. */
enum class UsagePlacement {
    /** A clickable block hint on the line above the declaration. */
    BLOCK_ABOVE,

    /** An inline hint after the last character of the declaration line. */
    INLINE_AT_LINE_END,
}

/** The usage count of one declaration plus the placement requested for its kind. */
data class UsageHint(val count: Int, val placement: UsagePlacement)

/**
 * Computes usage counts for the declarations that get a hint:
 *
 *  - Go: functions/methods, `struct` type declarations and constants;
 *  - PHP: functions, class/interface/trait/enum declarations and constants.
 *
 * Variables and other declarations are ignored. The count is an occurrence count over the text
 * index (the plugin has no reference-resolving PSI): identifier leaves of the same spelling
 * inside the declaration's scope. The declaration itself is not counted. Results are cached per
 * file so the inlay pass does not re-index the project on every repaint.
 */
object UsageCounts {

    /** Only these Go declarations get a usage-count hint. */
    private val SHOWN_GO_KINDS = setOf(
        GoDeclarationKind.FUNCTION,
        GoDeclarationKind.METHOD,
        GoDeclarationKind.TYPE,
        GoDeclarationKind.CONSTANT,
    )

    /** PHP declaration keywords that get a hint (all rendered above the declaration line). */
    private val PHP_DECLARING_KEYWORDS = setOf(
        "function", "class", "interface", "trait", "enum", "const",
    )

    fun compute(file: PsiFile): Map<PsiElement, UsageHint> =
        CachedValuesManager.getCachedValue(file) {
            CachedValueProvider.Result.create(computeUncached(file), file)
        }

    private fun computeUncached(file: PsiFile): Map<PsiElement, UsageHint> = when (file.language) {
        GoLanguage -> goDeclarations(file)
        PhpLanguage -> phpDeclarations(file)
        else -> emptyMap()
    }

    // ---------------------------------------------------------------------------------------
    // Go
    // ---------------------------------------------------------------------------------------

    private fun goDeclarations(file: PsiFile): Map<PsiElement, UsageHint> {
        val project = file.project
        val declarationDir = file.virtualFile?.parent
        val result = LinkedHashMap<PsiElement, UsageHint>()
        for (leaf in leaves(file)) {
            if (leaf.node?.elementType != GoLanguage.tokens.IDENTIFIER) continue
            val kind = GoDeclarations.kindAt(leaf) ?: continue
            if (kind !in SHOWN_GO_KINDS) continue
            // "结构体仅限于 struct": other type declarations (interface, type alias, ...) are skipped.
            if (kind == GoDeclarationKind.TYPE && nextMeaningfulLeaf(leaf)?.text != "struct") continue
            val name = leaf.text
            val exported = name.firstOrNull()?.isUpperCase() == true
            val count = countInProject(project, name) { element ->
                if (isPackageClause(element)) return@countInProject false
                val virtualFile = element.containingFile?.virtualFile ?: return@countInProject false
                if (virtualFile.extension != "go") return@countInProject false
                exported || virtualFile.parent == declarationDir
            }
            result[leaf] = UsageHint((count - 1).coerceAtLeast(0), UsagePlacement.BLOCK_ABOVE)
        }
        return result
    }

    // ---------------------------------------------------------------------------------------
    // PHP
    // ---------------------------------------------------------------------------------------

    private fun phpDeclarations(file: PsiFile): Map<PsiElement, UsageHint> {
        val project = file.project
        val allLeaves = leaves(file)
        val result = LinkedHashMap<PsiElement, UsageHint>()
        for ((index, leaf) in allLeaves.withIndex()) {
            if (leaf.node?.elementType != PhpTokenTypes.IDENTIFIER) continue
            val keyword = previousMeaningful(allLeaves, index)?.text?.lowercase() ?: continue
            if (keyword !in PHP_DECLARING_KEYWORDS) continue
            val name = leaf.text
            val count = countInProject(project, name) { element ->
                val extension = element.containingFile?.virtualFile?.extension?.lowercase()
                extension == "php" || extension == "phtml"
            }
            result[leaf] = UsageHint((count - 1).coerceAtLeast(0), UsagePlacement.BLOCK_ABOVE)
        }
        return result
    }

    // ---------------------------------------------------------------------------------------
    // Counting
    // ---------------------------------------------------------------------------------------

    private fun countInProject(project: Project, name: String, accept: (PsiElement) -> Boolean): Int {
        if (DumbService.getInstance(project).isDumb) return 0
        var count = 0
        try {
            PsiSearchHelper.getInstance(project).processElementsWithWord(
                { element, _ ->
                    if (element.text == name && accept(element)) count++
                    true
                },
                GlobalSearchScope.projectScope(project),
                name,
                UsageSearchContext.IN_CODE,
                true,
            )
        } catch (_: Throwable) {
            // Index not ready or the word is not searchable: no count rather than a failed pass.
        }
        return count
    }

    // ---------------------------------------------------------------------------------------
    // PSI helpers
    // ---------------------------------------------------------------------------------------

    private fun isPackageClause(element: PsiElement): Boolean =
        (PsiTreeUtil.prevLeaf(element, true) as? LeafPsiElement)?.text == "package"

    private fun leaves(element: PsiElement): List<PsiElement> {
        val result = ArrayList<PsiElement>()
        fun visit(node: ASTNode) {
            var child = node.firstChildNode
            if (child == null) {
                node.psi?.let(result::add)
                return
            }
            while (child != null) {
                visit(child)
                child = child.treeNext
            }
        }
        element.node?.let(::visit)
        return result
    }

    private fun previousMeaningful(leaves: List<PsiElement>, index: Int): PsiElement? {
        var i = index - 1
        while (i >= 0) {
            if (!isIgnorable(leaves[i])) return leaves[i]
            i--
        }
        return null
    }

    private fun nextMeaningfulLeaf(element: PsiElement): PsiElement? {
        var next = PsiTreeUtil.nextLeaf(element, true)
        while (next != null) {
            if (!isIgnorable(next)) return next
            next = PsiTreeUtil.nextLeaf(next, true)
        }
        return null
    }

    private fun isIgnorable(leaf: PsiElement): Boolean {
        val tokenType = leaf.node?.elementType ?: return true
        if (tokenType == TokenType.WHITE_SPACE) return true
        return GoLanguage.tokens.COMMENTS.contains(tokenType) || PhpTokenTypes.COMMENTS.contains(tokenType)
    }
}
