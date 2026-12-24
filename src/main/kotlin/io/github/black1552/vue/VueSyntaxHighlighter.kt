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

    /**
     * 使用 HTML/XML 插件已注册的标准颜色键（XML_TAG_NAME、XML_ATTRIBUTE_NAME、
     * XML_ATTRIBUTE_VALUE、XML_TAG、XML_COMMENT），让模板标签/属性与 App.tsx 等 JSX 标签颜色一致。
     *
     * 不能自己用同名 createTextAttributesKey：那会和 XML 插件的同名键（fallback 不同）冲突并抛出
     * IllegalStateException。这里先强制初始化 XML 插件的 XmlHighlighterColors 类，再按名称查找。
     * 若当前 IDE 没有 XML 插件/类不可见，则回退到默认语言颜色，不影响高亮。
     */
    private fun xmlKey(name: String, fallback: TextAttributesKey): TextAttributesKey {
        runCatching {
            Class.forName(XML_COLORS_CLASS, true, javaClass.classLoader)
        }
        return TextAttributesKey.find(name) ?: fallback
    }

    // 模板标签、属性名、属性值与定界符使用与 HTML / JSX 相同的 XmlHighlighterColors 键，
    // 这样 Vue 模板中的 <div class="demo"> 与 App.tsx 中 JSX 的 div 标签、class 属性颜色一致。
    val TAG_NAME = xmlKey("XML_TAG_NAME", DefaultLanguageHighlighterColors.KEYWORD)
    val ATTRIBUTE = xmlKey("XML_ATTRIBUTE_NAME", DefaultLanguageHighlighterColors.IDENTIFIER)
    val ATTRIBUTE_VALUE = xmlKey("XML_ATTRIBUTE_VALUE", DefaultLanguageHighlighterColors.STRING)
    val TAG_DELIMITER = xmlKey("XML_TAG", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val INTERPOLATION = key("MULTI_VUE_INTERPOLATION", DefaultLanguageHighlighterColors.CONSTANT)
    val KEYWORD = key("MULTI_VUE_KEYWORD", DefaultLanguageHighlighterColors.KEYWORD)
    val CONSTANT = key("MULTI_VUE_CONSTANT", DefaultLanguageHighlighterColors.CONSTANT)
    val STRING = key("MULTI_VUE_STRING", DefaultLanguageHighlighterColors.STRING)
    val NUMBER = key("MULTI_VUE_NUMBER", DefaultLanguageHighlighterColors.NUMBER)
    val IDENTIFIER = key("MULTI_VUE_IDENTIFIER", DefaultLanguageHighlighterColors.IDENTIFIER)
    val LINE_COMMENT = key("MULTI_VUE_LINE_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT)
    val BLOCK_COMMENT = key("MULTI_VUE_BLOCK_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT)
    val HTML_COMMENT = xmlKey("XML_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT)
    val OPERATOR = key("MULTI_VUE_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN)
    val BRACES = key("MULTI_VUE_BRACES", DefaultLanguageHighlighterColors.BRACES)
    val PARENS = key("MULTI_VUE_PARENS", DefaultLanguageHighlighterColors.PARENTHESES)
    val BRACKETS = key("MULTI_VUE_BRACKETS", DefaultLanguageHighlighterColors.BRACKETS)
    val COMMA = key("MULTI_VUE_COMMA", DefaultLanguageHighlighterColors.COMMA)
    val SEMICOLON = key("MULTI_VUE_SEMICOLON", DefaultLanguageHighlighterColors.SEMICOLON)
    val DOT = key("MULTI_VUE_DOT", DefaultLanguageHighlighterColors.DOT)
    val BAD_CHARACTER: TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("MULTI_VUE_BAD_CHARACTER", HighlighterColors.BAD_CHARACTER)

    // ---------------------------------------------------------------------------------------------
    // 语义配色键（Volar 语义 token 与导入名注解器共用，保证同一类符号颜色一致）
    //
    //  * 函数/方法 → 主题里的函数蓝（与 JS/TS 的函数名一致）；
    //  * 变量/常量 → 主题里的常量紫（斜体），与 WebStorm 中导入的 const（例如 Pinia 的
    //    useUserStore）一致；Volar 的 variable token 与导入名注解器都使用这个键；
    //  * 组件 → 自定义的组件青绿色（回退到主题的 NUMBER 青绿），与原生 HTML 标签区分；
    //  * 属性/类型 → 属性紫、类型青绿。
    // 用户可以在配色设置页（Vue 分组）单独覆盖这些键；浅色/深色主题会自动跟随回退色。
    // ---------------------------------------------------------------------------------------------
    val FUNCTION = key("MULTI_VUE_FUNCTION", DefaultLanguageHighlighterColors.FUNCTION_CALL)
    val METHOD = key("MULTI_VUE_METHOD", DefaultLanguageHighlighterColors.INSTANCE_METHOD)
    val VARIABLE = key("MULTI_VUE_VARIABLE", DefaultLanguageHighlighterColors.CONSTANT)
    val PARAMETER = key("MULTI_VUE_PARAMETER", DefaultLanguageHighlighterColors.PARAMETER)
    val PROPERTY = key("MULTI_VUE_PROPERTY", DefaultLanguageHighlighterColors.INSTANCE_FIELD)
    val COMPONENT = key("MULTI_VUE_COMPONENT", DefaultLanguageHighlighterColors.NUMBER)
    val TYPE = key("MULTI_VUE_TYPE", DefaultLanguageHighlighterColors.NUMBER)
    val ENUM_MEMBER = key("MULTI_VUE_ENUM_MEMBER", DefaultLanguageHighlighterColors.CONSTANT)

    private const val XML_COLORS_CLASS: String = "com.intellij.openapi.editor.XmlHighlighterColors"
}

/** Vue 的语法高亮器：把 [VueLexer] 产生的 token 映射到 [VueColors]。 */
class VueSyntaxHighlighter : SyntaxHighlighterBase() {

    override fun getHighlightingLexer() = VueLexer()

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> {
        val key: TextAttributesKey? = when (tokenType) {
            VueTokenTypes.TAG_NAME -> VueColors.TAG_NAME
            VueTokenTypes.ATTRIBUTE -> VueColors.ATTRIBUTE
            VueTokenTypes.ATTRIBUTE_VALUE -> VueColors.ATTRIBUTE_VALUE
            VueTokenTypes.TAG_DELIMITER -> VueColors.TAG_DELIMITER
            VueTokenTypes.INTERPOLATION_OPEN, VueTokenTypes.INTERPOLATION_CLOSE -> VueColors.INTERPOLATION
            VueTokenTypes.KEYWORD -> VueColors.KEYWORD
            VueTokenTypes.CONSTANT -> VueColors.CONSTANT
            VueTokenTypes.STRING -> VueColors.STRING
            VueTokenTypes.NUMBER -> VueColors.NUMBER
            VueTokenTypes.IDENTIFIER -> VueColors.IDENTIFIER
            VueTokenTypes.TYPE_NAME -> VueColors.TYPE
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
