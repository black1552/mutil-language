package io.github.black1552.python

import com.intellij.lang.BracePair
import com.intellij.lang.PairedBraceMatcher
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType

/**
 * Python 的括号匹配：`()`、`{}` 和 `[]`。
 *
 * token 类型来自 [PythonTokenTypes]，与解析器定义使用的是同一批实例，
 * 正因如此，平台才能在键入时配对括号并高亮匹配的括号。
 * 花括号具有结构意义（字典、集合、f-string 替换字段以及类体）；
 * 圆括号和方括号则没有。
 */
class PythonBraceMatcher : PairedBraceMatcher {

    private val pairs: Array<BracePair> = arrayOf(
        BracePair(PythonTokenTypes.LBRACE, PythonTokenTypes.RBRACE, true),
        BracePair(PythonTokenTypes.LPAREN, PythonTokenTypes.RPAREN, false),
        BracePair(PythonTokenTypes.LBRACKET, PythonTokenTypes.RBRACKET, false),
    )

    override fun getPairs(): Array<BracePair> = pairs

    override fun isPairedBracesAllowedBeforeType(lbraceType: IElementType, contextType: IElementType?): Boolean = true

    override fun getCodeConstructStart(file: PsiFile?, openingBraceOffset: Int): Int = openingBraceOffset
}
