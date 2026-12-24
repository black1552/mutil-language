package io.github.black1552.lang

import com.intellij.lang.ASTNode
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.psi.tree.IElementType

/**
 * 一个生成 **按花括号嵌套的 PSI 树**（而非单一扁平 token 列表）的解析器。
 *
 * 本插件中 Go 和 PHP 两部分没有语法定义：补全、诊断和导航均由语言服务器提供。
 * 扁平树足以支持高亮和 LSP，但会破坏检查 PSI 结构的第三方插件。尤其是
 * Rainbow Brackets Lite，它根据 PSI 父节点计算括号的嵌套层级，需要一个
 * 首个子节点为左括号、最后一个子节点为右括号的节点；扁平树中没有这样的节点。
 *
 * 本解析器把每一对配对的括号包装成一个复合节点（类型为
 * [pairType]），直接由 [PsiBuilder] 构建，因此：
 *
 * ```
 * {
 *     foo(a[b])
 * }
 * ```
 *
 * 会变成 `{...}` 包含 `(...)`、再包含 `[...]` 的树，而括号对内（以及括号对之间）
 * 的全部内容仍保持源码顺序。不配对的括号会退化为普通叶子节点。翻译单元本身仍是
 * 唯一的根节点，因此插件自身代码既有的扁平树假设可以继续成立。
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
                builder.advanceLexer() // 左括号
                parseSequence(builder, close, depth + 1)
                if (!builder.eof() && builder.tokenType == close) {
                    builder.advanceLexer() // 右括号
                    pairMarker.done(pairType)
                } else {
                    // 不配对：将该 token 保留为普通叶子节点，而不是生成残缺节点。
                    pairMarker.drop()
                }
            } else {
                builder.advanceLexer()
            }
        }
    }

    private companion object {
        /** 防范病态输入，同时保持递归解析器简单。 */
        const val MAX_DEPTH = 64
    }
}
