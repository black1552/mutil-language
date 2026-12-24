package io.github.black1552.php

import com.intellij.lang.BracePair
import com.intellij.lang.PairedBraceMatcher
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType

/**
 * PHP 的括号匹配：`()`、`{}` 和 `[]`。
 *
 * token 类型来自 [PhpTokenTypes]，与解析器定义使用的是同一批实例，
 * 正因如此，平台才能在键入时配对括号并高亮匹配的括号。
 * 花括号具有结构意义（用于开始类、函数、代码块，并匹配替代语法），
 * 圆括号和方括号则没有。
 */
class PhpBraceMatcher : PairedBraceMatcher {

    private val pairs: Array<BracePair> = arrayOf(
        BracePair(PhpTokenTypes.LBRACE, PhpTokenTypes.RBRACE, true),
        BracePair(PhpTokenTypes.LPAREN, PhpTokenTypes.RPAREN, false),
        BracePair(PhpTokenTypes.LBRACKET, PhpTokenTypes.RBRACKET, false),
    )

    override fun getPairs(): Array<BracePair> = pairs

    override fun isPairedBracesAllowedBeforeType(lbraceType: IElementType, contextType: IElementType?): Boolean = true

    override fun getCodeConstructStart(file: PsiFile?, openingBraceOffset: Int): Int = openingBraceOffset
}
