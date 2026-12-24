package io.github.black1552.python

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
 * Python 语言的颜色键。每个键都基于一个
 * [DefaultLanguageHighlighterColors] 条目，因此 Python 配色开箱即遵循当前
 * 配色方案；单独定义这些键只是为了让某个方案可以只覆盖 Python。
 *
 * 键名都带有 `PYTHON_` 前缀，因此不会与同一插件中的 Go/PHP 键
 * 或官方 Python 插件的键冲突。
 */
object PythonColors {

    val LINE_COMMENT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_LINE_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT)

    val KEYWORD: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD)
    val BUILTIN: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_BUILTIN", DefaultLanguageHighlighterColors.PREDEFINED_SYMBOL)
    val CONSTANT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_CONSTANT", DefaultLanguageHighlighterColors.CONSTANT)
    val IDENTIFIER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_IDENTIFIER", DefaultLanguageHighlighterColors.IDENTIFIER)

    val STRING: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_STRING", DefaultLanguageHighlighterColors.STRING)
    /** `"""..."""` 和 `'''...'''`，同时也用作文档字符串。 */
    val TRIPLE_QUOTED_STRING: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_TRIPLE_QUOTED_STRING", DefaultLanguageHighlighterColors.STRING)
    val NUMBER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_NUMBER", DefaultLanguageHighlighterColors.NUMBER)

    /** 装饰器（如 `@dataclass`）的 `@`。 */
    val DECORATOR: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_DECORATOR", DefaultLanguageHighlighterColors.METADATA)

    val OPERATOR: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val PARENTHESES: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_PARENTHESES", DefaultLanguageHighlighterColors.PARENTHESES)
    val BRACES: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_BRACES", DefaultLanguageHighlighterColors.BRACES)
    val BRACKETS: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_BRACKETS", DefaultLanguageHighlighterColors.BRACKETS)
    val COMMA: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_COMMA", DefaultLanguageHighlighterColors.COMMA)
    val COLON: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_COLON", DefaultLanguageHighlighterColors.DOT)
    val SEMICOLON: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_SEMICOLON", DefaultLanguageHighlighterColors.SEMICOLON)
    val DOT: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_DOT", DefaultLanguageHighlighterColors.DOT)

    val BAD_CHARACTER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("PYTHON_BAD_CHARACTER", HighlighterColors.BAD_CHARACTER)
}

/** 为 [PythonLexer] 产出的 token 着色；语义层由 basedpyright 或 pyright 提供。 */
class PythonSyntaxHighlighter : SyntaxHighlighterBase() {

    override fun getHighlightingLexer(): Lexer = PythonLexer()

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> {
        val key: TextAttributesKey? = when (tokenType) {
            PythonTokenTypes.LINE_COMMENT -> PythonColors.LINE_COMMENT
            PythonTokenTypes.KEYWORD -> PythonColors.KEYWORD
            PythonTokenTypes.BUILTIN -> PythonColors.BUILTIN
            PythonTokenTypes.CONSTANT -> PythonColors.CONSTANT
            PythonTokenTypes.IDENTIFIER -> PythonColors.IDENTIFIER
            PythonTokenTypes.STRING -> PythonColors.STRING
            PythonTokenTypes.TRIPLE_QUOTED_STRING -> PythonColors.TRIPLE_QUOTED_STRING
            PythonTokenTypes.NUMBER -> PythonColors.NUMBER
            PythonTokenTypes.DECORATOR -> PythonColors.DECORATOR
            PythonTokenTypes.OPERATOR -> PythonColors.OPERATOR
            PythonTokenTypes.LPAREN, PythonTokenTypes.RPAREN -> PythonColors.PARENTHESES
            PythonTokenTypes.LBRACE, PythonTokenTypes.RBRACE -> PythonColors.BRACES
            PythonTokenTypes.LBRACKET, PythonTokenTypes.RBRACKET -> PythonColors.BRACKETS
            PythonTokenTypes.COMMA -> PythonColors.COMMA
            PythonTokenTypes.COLON -> PythonColors.COLON
            PythonTokenTypes.SEMICOLON -> PythonColors.SEMICOLON
            PythonTokenTypes.DOT -> PythonColors.DOT
            TokenType.BAD_CHARACTER -> PythonColors.BAD_CHARACTER
            else -> null
        }
        return pack(key)
    }
}

/** 在 plugin.xml 中注册为语言 `Python` 的 `lang.syntaxHighlighterFactory`。 */
class PythonSyntaxHighlighterFactory : SyntaxHighlighterFactory() {

    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter =
        PythonSyntaxHighlighter()
}
