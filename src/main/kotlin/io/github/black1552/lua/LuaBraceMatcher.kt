package io.github.black1552.lua

import com.intellij.lang.BracePair
import com.intellij.lang.PairedBraceMatcher
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType

/**
 * Lua 的括号匹配：`()`、`{}` 和 `[]`。
 *
 * 这些词法单元类型来自 [LuaTokenTypes]，与解析器定义使用的是同一批实例，
 * 正因如此，平台才能在输入时配对括号并高亮与之匹配的括号。
 * 花括号是结构性的（表构造器和函数体）；圆括号和方括号则不是。
 * 长字符串和长注释都是单个词法单元，
 * 因此其中的括号永远不会被当作代码进行匹配。
 */
class LuaBraceMatcher : PairedBraceMatcher {

    private val pairs: Array<BracePair> = arrayOf(
        BracePair(LuaTokenTypes.LBRACE, LuaTokenTypes.RBRACE, true),
        BracePair(LuaTokenTypes.LPAREN, LuaTokenTypes.RPAREN, false),
        BracePair(LuaTokenTypes.LBRACKET, LuaTokenTypes.RBRACKET, false),
    )

    override fun getPairs(): Array<BracePair> = pairs

    override fun isPairedBracesAllowedBeforeType(lbraceType: IElementType, contextType: IElementType?): Boolean = true

    override fun getCodeConstructStart(file: PsiFile?, openingBraceOffset: Int): Int = openingBraceOffset
}
