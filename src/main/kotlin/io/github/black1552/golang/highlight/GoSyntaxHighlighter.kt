package io.github.black1552.golang.highlight

import com.intellij.lexer.Lexer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import io.github.black1552.golang.lang.GoDialect
import io.github.black1552.golang.lang.GoLanguage
import io.github.black1552.golang.lang.GoModLanguage
import io.github.black1552.golang.lang.GoWorkLanguage
import io.github.black1552.golang.lexer.GoLexer

object GoColors {
    val LINE_COMMENT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_LINE_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT)
    val BLOCK_COMMENT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_BLOCK_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT)
    val KEYWORD: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD)
    /** `%s`, `%d`, ... verbs inside fmt/log format strings; same color as keywords by default. */
    val FORMAT_VERB: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_FORMAT_VERB", KEYWORD)
    val BUILTIN: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_BUILTIN", DefaultLanguageHighlighterColors.PREDEFINED_SYMBOL)
    val CONSTANT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_CONSTANT", DefaultLanguageHighlighterColors.CONSTANT)
    val IDENTIFIER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_IDENTIFIER", DefaultLanguageHighlighterColors.IDENTIFIER)
    val STRING: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_STRING", DefaultLanguageHighlighterColors.STRING)
    val CHAR: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_CHAR", DefaultLanguageHighlighterColors.STRING)
    val NUMBER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_NUMBER", DefaultLanguageHighlighterColors.NUMBER)
    val OPERATOR: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val PARENTHESES: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_PARENTHESES", DefaultLanguageHighlighterColors.PARENTHESES)
    val BRACES: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_BRACES", DefaultLanguageHighlighterColors.BRACES)
    val BRACKETS: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_BRACKETS", DefaultLanguageHighlighterColors.BRACKETS)
    val COMMA: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_COMMA", DefaultLanguageHighlighterColors.COMMA)
    val SEMICOLON: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_SEMICOLON", DefaultLanguageHighlighterColors.SEMICOLON)
    val DOT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_DOT", DefaultLanguageHighlighterColors.DOT)
    val BAD_CHARACTER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("GO_BAD_CHARACTER", com.intellij.openapi.editor.HighlighterColors.BAD_CHARACTER)
}

class GoSyntaxHighlighter(private val dialect: GoDialect) : SyntaxHighlighterBase() {

    override fun getHighlightingLexer(): Lexer = GoLexer(dialect)

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> {
        val t = dialect.tokens
        val key = when (tokenType) {
            t.LINE_COMMENT -> GoColors.LINE_COMMENT
            t.BLOCK_COMMENT -> GoColors.BLOCK_COMMENT
            t.KEYWORD -> GoColors.KEYWORD
            t.BUILTIN -> GoColors.BUILTIN
            t.CONSTANT -> GoColors.CONSTANT
            t.IDENTIFIER -> GoColors.IDENTIFIER
            t.STRING, t.RAW_STRING -> GoColors.STRING
            t.CHAR -> GoColors.CHAR
            t.NUMBER -> GoColors.NUMBER
            t.OPERATOR -> GoColors.OPERATOR
            t.LPAREN, t.RPAREN -> GoColors.PARENTHESES
            t.LBRACE, t.RBRACE -> GoColors.BRACES
            t.LBRACKET, t.RBRACKET -> GoColors.BRACKETS
            t.COMMA -> GoColors.COMMA
            t.SEMICOLON -> GoColors.SEMICOLON
            t.DOT -> GoColors.DOT
            TokenType.BAD_CHARACTER -> GoColors.BAD_CHARACTER
            else -> null
        }
        return pack(key)
    }
}

abstract class GoSyntaxHighlighterFactoryBase(private val dialect: GoDialect) : SyntaxHighlighterFactory() {
    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter =
        GoSyntaxHighlighter(dialect)
}

class GoSyntaxHighlighterFactory : GoSyntaxHighlighterFactoryBase(GoLanguage)

class GoModSyntaxHighlighterFactory : GoSyntaxHighlighterFactoryBase(GoModLanguage)

class GoWorkSyntaxHighlighterFactory : GoSyntaxHighlighterFactoryBase(GoWorkLanguage)
