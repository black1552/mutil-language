package io.github.black1552.golang.psi

import com.intellij.lang.Language
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

/** One set of token types per contributed language. */
class GoTokenTypes(private val language: Language) {

    private fun t(debugName: String) = IElementType(debugName, language)

    val FILE: IFileElementType = IFileElementType(language)

    val LINE_COMMENT: IElementType = t("LINE_COMMENT")
    val BLOCK_COMMENT: IElementType = t("BLOCK_COMMENT")
    val STRING: IElementType = t("STRING")
    val RAW_STRING: IElementType = t("RAW_STRING")
    val CHAR: IElementType = t("CHAR")
    val NUMBER: IElementType = t("NUMBER")
    val KEYWORD: IElementType = t("KEYWORD")
    val BUILTIN: IElementType = t("BUILTIN")
    val CONSTANT: IElementType = t("CONSTANT")
    val IDENTIFIER: IElementType = t("IDENTIFIER")
    val OPERATOR: IElementType = t("OPERATOR")
    val SEMICOLON: IElementType = t("SEMICOLON")
    val COMMA: IElementType = t("COMMA")
    val DOT: IElementType = t("DOT")
    val LPAREN: IElementType = t("LPAREN")
    val RPAREN: IElementType = t("RPAREN")
    val LBRACE: IElementType = t("LBRACE")
    val RBRACE: IElementType = t("RBRACE")
    val LBRACKET: IElementType = t("LBRACKET")
    val RBRACKET: IElementType = t("RBRACKET")

    /** Composite node that wraps a balanced bracket pair for PSI-aware integrations. */
    val PAIR: IElementType = t("BRACKET_PAIR")

    val COMMENTS: TokenSet = TokenSet.create(LINE_COMMENT, BLOCK_COMMENT)
    val STRINGS: TokenSet = TokenSet.create(STRING, RAW_STRING, CHAR)
}
