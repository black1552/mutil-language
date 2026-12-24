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
 * PHP 语言的颜色键。每个键都基于一个
 * [DefaultLanguageHighlighterColors] 条目，因此 PHP 配色开箱即遵循当前
 * 配色方案；单独定义这些键只是为了让某个方案可以只覆盖 PHP。
 *
 * 键名都带有 `PHP_` 前缀，因此不会与同一插件中的 Go 键
 * 或官方 PHP 插件的键冲突。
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

    /** `<?php`、`<?=` 和 `?>`。 */
    val TAG: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_TAG", DefaultLanguageHighlighterColors.METADATA)

    val BAD_CHARACTER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PHP_BAD_CHARACTER", HighlighterColors.BAD_CHARACTER)
}

/** 为 [PhpLexer] 产出的 token 着色；语义层由 phpactor 提供。 */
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

/** 在 plugin.xml 中注册为语言 `PHP` 的 `lang.syntaxHighlighterFactory`。 */
class PhpSyntaxHighlighterFactory : SyntaxHighlighterFactory() {

    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter =
        PhpSyntaxHighlighter()
}
