package io.github.black1552.php

import com.intellij.lexer.Lexer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.HighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

/**
 * Colour keys of the PHP language. Every key is based on a
 * [DefaultLanguageHighlighterColors] entry, so the PHP colours follow the active colour
 * scheme out of the box; the separate keys only exist so a scheme can override PHP alone.
 *
 * The key names are prefixed `PHP_` so they cannot collide with the Go keys of the same
 * plugin or with the official PHP plugin's keys.
 */
object PhpColors {

    val LINE_COMMENT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_LINE_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT)
    val BLOCK_COMMENT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_BLOCK_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT)

    val KEYWORD: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD)
    val CONSTANT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_CONSTANT", DefaultLanguageHighlighterColors.CONSTANT)
    val IDENTIFIER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_IDENTIFIER", DefaultLanguageHighlighterColors.IDENTIFIER)
    val VARIABLE: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_VARIABLE", DefaultLanguageHighlighterColors.LOCAL_VARIABLE)

    val STRING: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_STRING", DefaultLanguageHighlighterColors.STRING)
    val INTERPOLATED_STRING: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_INTERPOLATED_STRING", DefaultLanguageHighlighterColors.STRING)
    val NUMBER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_NUMBER", DefaultLanguageHighlighterColors.NUMBER)

    val OPERATOR: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val PARENTHESES: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_PARENTHESES", DefaultLanguageHighlighterColors.PARENTHESES)
    val BRACES: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_BRACES", DefaultLanguageHighlighterColors.BRACES)
    val BRACKETS: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_BRACKETS", DefaultLanguageHighlighterColors.BRACKETS)
    val COMMA: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_COMMA", DefaultLanguageHighlighterColors.COMMA)
    val SEMICOLON: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_SEMICOLON", DefaultLanguageHighlighterColors.SEMICOLON)
    val DOT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_DOT", DefaultLanguageHighlighterColors.DOT)

    /** `<?php`, `<?=` and `?>`. */
    val TAG: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_TAG", DefaultLanguageHighlighterColors.METADATA)

    val BAD_CHARACTER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_BAD_CHARACTER", HighlighterColors.BAD_CHARACTER)
}

/** Paints the tokens produced by [PhpLexer]; the semantic layer is phpactor's. */
class PhpSyntaxHighlighter : SyntaxHighlighterBase() {

    override fun getHighlightingLexer(): Lexer = PhpLexer()

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> {
        val key: TextAttributesKey? = when (tokenType) {
            PhpTokenTypes.LINE_COMMENT -> PhpColors.LINE_COMMENT
            PhpTokenTypes.BLOCK_COMMENT -> PhpColors.BLOCK_COMMENT
            PhpTokenTypes.OPEN_TAG, PhpTokenTypes.OPEN_TAG_ECHO, PhpTokenTypes.CLOSE_TAG -> PhpColors.TAG
            PhpTokenTypes.KEYWORD -> PhpColors.KEYWORD
            PhpTokenTypes.CONSTANT -> PhpColors.CONSTANT
            PhpTokenTypes.VARIABLE -> PhpColors.VARIABLE
            PhpTokenTypes.IDENTIFIER -> PhpColors.IDENTIFIER
            PhpTokenTypes.SINGLE_QUOTED_STRING -> PhpColors.STRING
            PhpTokenTypes.DOUBLE_QUOTED_STRING -> PhpColors.INTERPOLATED_STRING
            PhpTokenTypes.NUMBER -> PhpColors.NUMBER
            PhpTokenTypes.OPERATOR -> PhpColors.OPERATOR
            PhpTokenTypes.LPAREN, PhpTokenTypes.RPAREN -> PhpColors.PARENTHESES
            PhpTokenTypes.LBRACE, PhpTokenTypes.RBRACE -> PhpColors.BRACES
            PhpTokenTypes.LBRACKET, PhpTokenTypes.RBRACKET -> PhpColors.BRACKETS
            PhpTokenTypes.COMMA -> PhpColors.COMMA
            PhpTokenTypes.SEMICOLON -> PhpColors.SEMICOLON
            PhpTokenTypes.DOT -> PhpColors.DOT
            TokenType.BAD_CHARACTER -> PhpColors.BAD_CHARACTER
            else -> null
        }
        return pack(key)
    }
}

/** Registered in plugin.xml as `lang.syntaxHighlighterFactory` for language `PHP`. */
class PhpSyntaxHighlighterFactory : SyntaxHighlighterFactory() {

    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter =
        PhpSyntaxHighlighter()
}
