package io.github.black1552.vue

import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.HighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

/**
 * Vue 单文件组件的配色键。
 *
 * 所有键都继承自 [DefaultLanguageHighlighterColors] 的默认语义颜色，因此无论浅色还是深色
 * 主题，模板标签、属性、插值、脚本关键字/字符串/注释、样式选择器/颜色值都能保持可读；
 * 用户也可以在这个页面上单独覆盖每个键。Volar 通过 LSP4IJ 叠加的语义 token 会在此基础上生效。
 */
object VueColors {

    private fun key(name: String, fallback: TextAttributesKey): TextAttributesKey =
        TextAttributesKey.createTextAttributesKey(name, fallback)

    val TAG_NAME = key("MULTI_VUE_TAG_NAME", DefaultLanguageHighlighterColors.KEYWORD)
    val ATTRIBUTE = key("MULTI_VUE_ATTRIBUTE", DefaultLanguageHighlighterColors.IDENTIFIER)
    val TAG_DELIMITER = key("MULTI_VUE_TAG_DELIMITER", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val INTERPOLATION = key("MULTI_VUE_INTERPOLATION", DefaultLanguageHighlighterColors.CONSTANT)
    val KEYWORD = key("MULTI_VUE_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD)
    val CONSTANT = key("MULTI_VUE_CONSTANT", DefaultLanguageHighlighterColors.CONSTANT)
    val STRING = key("MULTI_VUE_STRING", DefaultLanguageHighlighterColors.STRING)
    val NUMBER = key("MULTI_VUE_NUMBER", DefaultLanguageHighlighterColors.NUMBER)
    val IDENTIFIER = key("MULTI_VUE_IDENTIFIER", DefaultLanguageHighlighterColors.IDENTIFIER)
    val LINE_COMMENT = key("MULTI_VUE_LINE_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT)
    val BLOCK_COMMENT = key("MULTI_VUE_BLOCK_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT)
    val HTML_COMMENT = key("MULTI_VUE_HTML_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT)
    val OPERATOR = key("MULTI_VUE_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val BRACES = key("MULTI_VUE_BRACES", DefaultLanguageHighlighterColors.BRACES)
    val PARENS = key("MULTI_VUE_PARENS", DefaultLanguageHighlighterColors.PARENTHESES)
    val BRACKETS = key("MULTI_VUE_BRACKETS", DefaultLanguageHighlighterColors.BRACKETS)
    val COMMA = key("MULTI_VUE_COMMA", DefaultLanguageHighlighterColors.COMMA)
    val SEMICOLON = key("MULTI_VUE_SEMICOLON", DefaultLanguageHighlighterColors.SEMICOLON)
    val DOT = key("MULTI_VUE_DOT", DefaultLanguageHighlighterColors.DOT)
    val BAD_CHARACTER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("MULTI_VUE_BAD_CHARACTER", HighlighterColors.BAD_CHARACTER)
}

/** Vue 的语法高亮器：把 [VueLexer] 产生的 token 映射到 [VueColors]。 */
class VueSyntaxHighlighter : SyntaxHighlighterBase() {

    override fun getHighlightingLexer() = VueLexer()

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> {
        val key: TextAttributesKey? = when (tokenType) {
            VueTokenTypes.TAG_NAME -> VueColors.TAG_NAME
            VueTokenTypes.ATTRIBUTE -> VueColors.ATTRIBUTE
            VueTokenTypes.TAG_DELIMITER -> VueColors.TAG_DELIMITER
            VueTokenTypes.INTERPOLATION -> VueColors.INTERPOLATION
            VueTokenTypes.KEYWORD -> VueColors.KEYWORD
            VueTokenTypes.CONSTANT -> VueColors.CONSTANT
            VueTokenTypes.STRING -> VueColors.STRING
            VueTokenTypes.NUMBER -> VueColors.NUMBER
            VueTokenTypes.IDENTIFIER -> VueColors.IDENTIFIER
            VueTokenTypes.LINE_COMMENT -> VueColors.LINE_COMMENT
            VueTokenTypes.BLOCK_COMMENT -> VueColors.BLOCK_COMMENT
            VueTokenTypes.HTML_COMMENT -> VueColors.HTML_COMMENT
            VueTokenTypes.OPERATOR, VueTokenTypes.PUNCTUATION -> VueColors.OPERATOR
            VueTokenTypes.LBRACE, VueTokenTypes.RBRACE -> VueColors.BRACES
            VueTokenTypes.LPAREN, VueTokenTypes.RPAREN -> VueColors.PARENS
            VueTokenTypes.LBRACKET, VueTokenTypes.RBRACKET -> VueColors.BRACKETS
            VueTokenTypes.COMMA -> VueColors.COMMA
            VueTokenTypes.SEMICOLON -> VueColors.SEMICOLON
            VueTokenTypes.DOT -> VueColors.DOT
            TokenType.BAD_CHARACTER -> VueColors.BAD_CHARACTER
            else -> null
        }
        return pack(key)
    }
}

/** 在 plugin.xml 中为 `MultiVue` 语言注册的 `lang.syntaxHighlighterFactory`。 */
class VueSyntaxHighlighterFactory : SyntaxHighlighterFactory() {

    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter =
        VueSyntaxHighlighter()
}
