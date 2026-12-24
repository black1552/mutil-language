package io.github.black1552.lua

import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

/**
 * Lua 语言的词法单元类型，以及平台所需的词法单元集合。
 *
 * Lua 语言只有一个实例，因此词法分析器、[LuaParserDefinition] 和 [LuaSyntaxHighlighter]
 * 共享这些单例的词法单元类型实例。
 * 正因如此，高亮与 PSI 才能在词法单元身份上保持一致。
 */
object LuaTokenTypes {

    /** 按括号嵌套的 PSI 树的根元素。 */
    val FILE: IFileElementType = IFileElementType(LuaLanguage)

    private fun t(debugName: String): IElementType = IElementType(debugName, LuaLanguage)

    /** `-- ...` 直到行尾。 */
    val LINE_COMMENT: IElementType = t("LINE_COMMENT")

    /** `--[[ ... ]]` 和 `--[=[ ... ]=]`。 */
    val BLOCK_COMMENT: IElementType = t("BLOCK_COMMENT")

    // 字面量。长字符串（`[[...]]`、`[=[...]=]`）有各自的类型，
    // 以便配色方案区分多行字符串块与普通的引号字符串。
    val STRING: IElementType = t("STRING")
    val LONG_STRING: IElementType = t("LONG_STRING")
    val NUMBER: IElementType = t("NUMBER")

    // 名称。
    val KEYWORD: IElementType = t("KEYWORD")
    val CONSTANT: IElementType = t("CONSTANT")
    val IDENTIFIER: IElementType = t("IDENTIFIER")

    // 运算符和标点。
    val OPERATOR: IElementType = t("OPERATOR")

    /** 包裹一对平衡括号的复合节点，供能感知 PSI 的集成使用。 */
    val PAIR: IElementType = t("BRACKET_PAIR")

    val LPAREN: IElementType = t("LPAREN")
    val RPAREN: IElementType = t("RPAREN")
    val LBRACE: IElementType = t("LBRACE")
    val RBRACE: IElementType = t("RBRACE")
    val LBRACKET: IElementType = t("LBRACKET")
    val RBRACKET: IElementType = t("RBRACKET")
    val COMMA: IElementType = t("COMMA")
    val COLON: IElementType = t("COLON")
    val SEMICOLON: IElementType = t("SEMICOLON")
    val DOT: IElementType = t("DOT")

    val COMMENTS: TokenSet = TokenSet.create(LINE_COMMENT, BLOCK_COMMENT)
    val STRINGS: TokenSet = TokenSet.create(STRING, LONG_STRING)
    val NUMBERS: TokenSet = TokenSet.create(NUMBER)
    val KEYWORDS: TokenSet = TokenSet.create(KEYWORD)
    val CONSTANTS: TokenSet = TokenSet.create(CONSTANT)
}

/**
 * 词法分析器会归类的单词，而不是将它们保留为 [LuaTokenTypes.IDENTIFIER]。
 *
 * Lua 关键字区分大小写。`true`、`false` 和 `nil` 是字面量而非关键字，因此高亮为常量。
 * Lua 标准库（`print`、`pairs`、`table`、...）由普通的全局名称组成，脚本可以遮蔽它们；
 * 因此它们保留为标识符。
 */
object LuaKeywords {

    val KEYWORDS: Set<String> = setOf(
        "and", "break", "do", "else", "elseif", "end", "for", "function", "goto", "if", "in",
        "local", "not", "or", "repeat", "return", "then", "until", "while",
    )

    val CONSTANTS: Set<String> = setOf("true", "false", "nil")
}
