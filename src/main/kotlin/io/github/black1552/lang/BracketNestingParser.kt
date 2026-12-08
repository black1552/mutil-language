package io.github.black1552.lang

import com.intellij.lang.ASTNode
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.psi.tree.IElementType

/**
 * A parser that produces a **brace-nested PSI tree** instead of a single flat token list.
 *
 * The Go and PHP halves of the plugin have no grammar: completion, diagnostics and
 * navigation come from the language servers. A flat tree is enough for highlighting and
 * LSP, but it breaks third-party plugins that inspect the PSI structure. In particular
 * Rainbow Brackets Lite computes a bracket's nesting level from the PSI parents and needs
 * a node whose first child is the opening bracket and whose last child is the closing
 * bracket; a flat tree has no such nodes.
 *
 * This parser wraps every balanced pair of brackets into one composite node (of
 * [pairType]) built directly by [PsiBuilder], so:
 *
 * ```
 * {
 *     foo(a[b])
 * }
 * ```
 *
 * becomes a tree of `{...}` containing `(...)` containing `[...]`, while everything
 * inside (and between) the pairs stays in source order. Unbalanced brackets fall back to
 * plain leaves. The translation unit itself is still the single root node, so the existing
 * flat-tree assumptions of the plugin's own code keep working.
 */
class BracketNestingParser(
    private val openToClose: Map<IElementType, IElementType>,
    private val pairType: IElementType,
) : PsiParser {

    override fun parse(root: IElementType, builder: PsiBuilder): ASTNode {
        val rootMarker = builder.mark()
        parseSequence(builder, expectedClose = null, depth = 0)
        rootMarker.done(root)
        return builder.treeBuilt
    }

    private fun parseSequence(builder: PsiBuilder, expectedClose: IElementType?, depth: Int) {
        while (!builder.eof()) {
            val token: IElementType = builder.tokenType ?: break
            if (expectedClose != null && token == expectedClose) return

            val close = openToClose[token]
            if (close != null && depth < MAX_DEPTH) {
                val pairMarker = builder.mark()
                builder.advanceLexer() // the opening bracket
                parseSequence(builder, close, depth + 1)
                if (!builder.eof() && builder.tokenType == close) {
                    builder.advanceLexer() // the closing bracket
                    pairMarker.done(pairType)
                } else {
                    // Unbalanced: keep the token as a plain leaf instead of a broken node.
                    pairMarker.drop()
                }
            } else {
                builder.advanceLexer()
            }
        }
    }

    private companion object {
        /** Guards against pathological input while keeping a recursive parser simple. */
        const val MAX_DEPTH = 64
    }
}
