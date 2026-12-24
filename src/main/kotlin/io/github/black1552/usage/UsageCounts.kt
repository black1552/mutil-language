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

/** 某个声明的用法计数提示应渲染在何处。 */
enum class UsagePlacement {
    /** 位于声明上方一行、可点击的块级提示。 */
    BLOCK_ABOVE,

    /** 位于声明行最后一个字符之后的内联提示。 */
    INLINE_AT_LINE_END,
}

/** 某个声明的用法计数，以及其类型所要求的放置位置。 */
data class UsageHint(val count: Int, val placement: UsagePlacement)

/**
 * 计算需要显示提示的声明的用法计数：
 *
 *  - Go：函数/方法、`struct` 类型声明和常量；
 *  - PHP：函数、类/接口/trait/enum 声明和常量。
 *
 * 变量和其他声明会被忽略。计数是基于文本索引的出现次数（本插件没有可解析引用的 PSI）：
 * 即声明作用域内拼写相同的标识符叶子节点。声明自身不计入。结果按文件缓存，
 * 这样内联提示绘制时不会在每次重绘时重新索引整个项目。
 */
object UsageCounts {

    /** 只有这些 Go 声明会显示用法计数提示。 */
    private val SHOWN_GO_KINDS = setOf(
        GoDeclarationKind.FUNCTION,
        GoDeclarationKind.METHOD,
        GoDeclarationKind.TYPE,
        GoDeclarationKind.CONSTANT,
    )

    /** 会显示提示的 PHP 声明关键字（全部渲染在声明行上方）。 */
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
            // "结构体仅限于 struct"：其他类型声明（interface、类型别名等）会被跳过。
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
    // 计数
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
            // 索引尚未就绪或该单词不可搜索：宁可返回无计数，也不让本轮处理失败。
        }
        return count
    }

    // ---------------------------------------------------------------------------------------
    // PSI 辅助函数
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
