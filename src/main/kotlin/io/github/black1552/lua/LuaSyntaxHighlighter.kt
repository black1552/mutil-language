package io.github.black1552.lua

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
 * Lua 语言的颜色键。每个键都基于一个 [DefaultLanguageHighlighterColors] 条目，
 * 因此 Lua 的配色开箱即用会跟随当前激活的配色方案；
 * 单独的键只是为了让配色方案能仅覆盖 Lua。
 *
 * 键名都带 `LUA_` 前缀，
 * 因此不会与同一插件中的 Go/PHP/Python 键或官方 Lua 插件的键冲突。
 */
object LuaColors {

    val LINE_COMMENT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_LINE_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT)
    val BLOCK_COMMENT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_BLOCK_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT)

    val KEYWORD: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD)
    val CONSTANT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_CONSTANT", DefaultLanguageHighlighterColors.CONSTANT)
    val IDENTIFIER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_IDENTIFIER", DefaultLanguageHighlighterColors.IDENTIFIER)

    val STRING: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_STRING", DefaultLanguageHighlighterColors.STRING)
    /** `[[...]]` 和 `[=[...]=]`，可能跨越多行。 */
    val LONG_STRING: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_LONG_STRING", DefaultLanguageHighlighterColors.STRING)
    val NUMBER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_NUMBER", DefaultLanguageHighlighterColors.NUMBER)

    val OPERATOR: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val PARENTHESES: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_PARENTHESES", DefaultLanguageHighlighterColors.PARENTHESES)
    val BRACES: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_BRACES", DefaultLanguageHighlighterColors.BRACES)
    val BRACKETS: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_BRACKETS", DefaultLanguageHighlighterColors.BRACKETS)
    val COMMA: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_COMMA", DefaultLanguageHighlighterColors.COMMA)
    val COLON: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_COLON", DefaultLanguageHighlighterColors.DOT)
    val SEMICOLON: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_SEMICOLON", DefaultLanguageHighlighterColors.SEMICOLON)
    val DOT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_DOT", DefaultLanguageHighlighterColors.DOT)

    val BAD_CHARACTER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("LUA_BAD_CHARACTER", HighlighterColors.BAD_CHARACTER)
}

/** 为 [LuaLexer] 生成的词法单元着色；语义层由 LuaLS 提供。 */
class LuaSyntaxHighlighter : SyntaxHighlighterBase() {

    override fun getHighlightingLexer(): Lexer = LuaLexer()

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> {
        val key: TextAttributesKey? = when (tokenType) {
            LuaTokenTypes.LINE_COMMENT -> LuaColors.LINE_COMMENT
            LuaTokenTypes.BLOCK_COMMENT -> LuaColors.BLOCK_COMMENT
            LuaTokenTypes.KEYWORD -> LuaColors.KEYWORD
            LuaTokenTypes.CONSTANT -> LuaColors.CONSTANT
            LuaTokenTypes.IDENTIFIER -> LuaColors.IDENTIFIER
            LuaTokenTypes.STRING -> LuaColors.STRING
            LuaTokenTypes.LONG_STRING -> LuaColors.LONG_STRING
            LuaTokenTypes.NUMBER -> LuaColors.NUMBER
            LuaTokenTypes.OPERATOR -> LuaColors.OPERATOR
            LuaTokenTypes.LPAREN, LuaTokenTypes.RPAREN -> LuaColors.PARENTHESES
            LuaTokenTypes.LBRACE, LuaTokenTypes.RBRACE -> LuaColors.BRACES
            LuaTokenTypes.LBRACKET, LuaTokenTypes.RBRACKET -> LuaColors.BRACKETS
            LuaTokenTypes.COMMA -> LuaColors.COMMA
            LuaTokenTypes.COLON -> LuaColors.COLON
            LuaTokenTypes.SEMICOLON -> LuaColors.SEMICOLON
            LuaTokenTypes.DOT -> LuaColors.DOT
            TokenType.BAD_CHARACTER -> LuaColors.BAD_CHARACTER
            else -> null
        }
        return pack(key)
    }
}

/** 在 plugin.xml 中注册为 `Lua` 语言的 `lang.syntaxHighlighterFactory`。 */
class LuaSyntaxHighlighterFactory : SyntaxHighlighterFactory() {

    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter =
        LuaSyntaxHighlighter()
}
