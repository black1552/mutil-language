package io.github.black1552.vue

import com.intellij.lang.BracePair
import com.intellij.lang.PairedBraceMatcher
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType

/**
 * Vue 的括号匹配：`()`、`{}` 和 `[]`，覆盖模板插值、脚本表达式与样式规则中的括号。
 * 与 [VueParserDefinition] 使用同一批 token 实例，保证平台能配对并高亮匹配括号。
 */
class VueBraceMatcher : PairedBraceMatcher {

    private val pairs: Array<BracePair> = arrayOf(
        BracePair(VueTokenTypes.LBRACE, VueTokenTypes.RBRACE, true),
        BracePair(VueTokenTypes.LPAREN, VueTokenTypes.RPAREN, false),
        BracePair(VueTokenTypes.LBRACKET, VueTokenTypes.RBRACKET, false),
        BracePair(VueTokenTypes.INTERPOLATION_OPEN, VueTokenTypes.INTERPOLATION_CLOSE, false),
    )

    override fun getPairs(): Array<BracePair> = pairs

    override fun isPairedBracesAllowedBeforeType(lbraceType: IElementType, contextType: IElementType?): Boolean = true

    override fun getCodeConstructStart(file: PsiFile?, openingBraceOffset: Int): Int = openingBraceOffset
}
