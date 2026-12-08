package io.github.black1552.golang.editor

import com.intellij.codeInsight.editorActions.SimpleTokenSetQuoteHandler
import com.intellij.lang.BracePair
import com.intellij.lang.Commenter
import com.intellij.lang.PairedBraceMatcher
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.TokenSet
import io.github.black1552.golang.lang.GoDialect
import io.github.black1552.golang.lang.GoLanguage
import io.github.black1552.golang.lang.GoModLanguage
import io.github.black1552.golang.lang.GoWorkLanguage

/** Line comments everywhere; block comments only in real Go source. */
open class GoCommenterBase(private val blockComments: Boolean) : Commenter {
    override fun getLineCommentPrefix(): String = "//"
    override fun getBlockCommentPrefix(): String? = if (blockComments) "/*" else null
    override fun getBlockCommentSuffix(): String? = if (blockComments) "*/" else null
    override fun getCommentedBlockCommentPrefix(): String? = null
    override fun getCommentedBlockCommentSuffix(): String? = null
}

class GoCommenter : GoCommenterBase(blockComments = true)

class GoModCommenter : GoCommenterBase(blockComments = false)

abstract class GoBraceMatcherBase(dialect: GoDialect) : PairedBraceMatcher {

    private val pairs = arrayOf(
        BracePair(dialect.tokens.LBRACE, dialect.tokens.RBRACE, true),
        BracePair(dialect.tokens.LPAREN, dialect.tokens.RPAREN, false),
        BracePair(dialect.tokens.LBRACKET, dialect.tokens.RBRACKET, false),
    )

    override fun getPairs(): Array<BracePair> = pairs

    override fun isPairedBracesAllowedBeforeType(lbraceType: IElementType, contextType: IElementType?): Boolean = true

    override fun getCodeConstructStart(file: PsiFile?, openingBraceOffset: Int): Int = openingBraceOffset
}

class GoBraceMatcher : GoBraceMatcherBase(GoLanguage)

class GoModBraceMatcher : GoBraceMatcherBase(GoModLanguage)

class GoWorkBraceMatcher : GoBraceMatcherBase(GoWorkLanguage)

class GoQuoteHandler : SimpleTokenSetQuoteHandler(
    TokenSet.create(GoLanguage.tokens.STRING, GoLanguage.tokens.CHAR, GoLanguage.tokens.RAW_STRING),
)
