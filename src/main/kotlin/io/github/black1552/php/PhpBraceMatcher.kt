package io.github.black1552.php

import com.intellij.lang.BracePair
import com.intellij.lang.PairedBraceMatcher
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType

/**
 * Brace matching for PHP: `()`, `{}` and `[]`.
 *
 * The token types come from [PhpTokenTypes], the same instances the parser definition uses,
 * which is what lets the platform pair a brace while typing and highlight the matching one.
 * Curly braces are structural (they open classes, functions, blocks and match the
 * alternative syntax), parentheses and brackets are not.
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
