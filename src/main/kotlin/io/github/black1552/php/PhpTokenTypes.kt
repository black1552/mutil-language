package io.github.black1552.php

import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

/**
 * PHP 语言的 token 类型，以及平台需要的 token 集合。
 *
 * 这里只有一种 PHP 语言，因此与 Go 实现（每种方言有一个 token 类型实例）不同，
 * 这里是单例。词法分析器、[PhpParserDefinition] 和 [PhpSyntaxHighlighter] 共享
 * 这些实例，从而保证高亮与 PSI 对 token 的身份认定一致。
 */
object PhpTokenTypes {

    /** 扁平 PSI 树的根元素。 */
    val FILE: IFileElementType = IFileElementType(PhpLanguage)

    private fun t(debugName: String): IElementType = IElementType(debugName, PhpLanguage)

    // PHP 定界符：`<?php`、`<?=`、短标签 `<?` 和 `?>`。
    val OPEN_TAG: IElementType = t("OPEN_TAG")
    val OPEN_TAG_ECHO: IElementType = t("OPEN_TAG_ECHO")
    val CLOSE_TAG: IElementType = t("CLOSE_TAG")

    // 注释：`//`、`#` 和 `/* ... */`。
    val LINE_COMMENT: IElementType = t("LINE_COMMENT")
    val BLOCK_COMMENT: IElementType = t("BLOCK_COMMENT")

    // 字面量。
    val SINGLE_QUOTED_STRING: IElementType = t("SINGLE_QUOTED_STRING")
    val DOUBLE_QUOTED_STRING: IElementType = t("DOUBLE_QUOTED_STRING")
    val NUMBER: IElementType = t("NUMBER")

    // 名称。
    val KEYWORD: IElementType = t("KEYWORD")
    val CONSTANT: IElementType = t("CONSTANT")
    val IDENTIFIER: IElementType = t("IDENTIFIER")

    /** `$name` 变量；美元符号属于该 token 的一部分。 */
    val VARIABLE: IElementType = t("VARIABLE")

    // 运算符与标点。
    val OPERATOR: IElementType = t("OPERATOR")
    /** 包裹一对平衡括号的复合节点，供能够感知 PSI 的集成使用。 */
    val PAIR: IElementType = t("BRACKET_PAIR")

    val LPAREN: IElementType = t("LPAREN")
    val RPAREN: IElementType = t("RPAREN")
    val LBRACE: IElementType = t("LBRACE")
    val RBRACE: IElementType = t("RBRACE")
    val LBRACKET: IElementType = t("LBRACKET")
    val RBRACKET: IElementType = t("RBRACKET")
    val SEMICOLON: IElementType = t("SEMICOLON")
    val COMMA: IElementType = t("COMMA")
    val DOT: IElementType = t("DOT")

    val COMMENTS: TokenSet = TokenSet.create(LINE_COMMENT, BLOCK_COMMENT)
    val STRINGS: TokenSet = TokenSet.create(SINGLE_QUOTED_STRING, DOUBLE_QUOTED_STRING)
    val NUMBERS: TokenSet = TokenSet.create(NUMBER)
    val KEYWORDS: TokenSet = TokenSet.create(KEYWORD)
    val CONSTANTS: TokenSet = TokenSet.create(CONSTANT)
    val VARIABLES: TokenSet = TokenSet.create(VARIABLE)
    val TAGS: TokenSet = TokenSet.create(OPEN_TAG, OPEN_TAG_ECHO, CLOSE_TAG)
}

/**
 * 词法分析器会归类的单词，而不是把它们留作 [PhpTokenTypes.IDENTIFIER]。
 *
 * PHP 关键字大小写不敏感，因此集合以小写保存，词法分析器在查找前
 * 会先把候选词转为小写。`true`、`false`、`null` 和魔术常量是
 * 字面量而非关键字，所以单独放在一个集合中。
 */
object PhpKeywords {

    val KEYWORDS: Set<String> = setOf(
        "abstract", "and", "array", "as", "break", "callable", "case", "catch", "class",
        "clone", "const", "continue", "declare", "default", "do", "echo", "else", "elseif",
        "empty", "enddeclare", "endfor", "endforeach", "endif", "endswitch", "endwhile",
        "enum", "eval", "exit", "extends", "final", "finally", "fn", "for", "foreach",
        "from", "function", "global", "goto", "if", "implements", "include", "include_once",
        "instanceof", "insteadof", "interface", "isset", "list", "match", "namespace", "new",
        "or", "parent", "print", "private", "protected", "public", "readonly", "require",
        "require_once", "return", "self", "static", "switch", "throw", "trait", "try",
        "unset", "use", "var", "while", "xor", "yield",
    )

    val CONSTANTS: Set<String> = setOf(
        "true", "false", "null",
        // 魔术常量，任何大小写形式均有效。
        "__class__", "__dir__", "__file__", "__function__", "__line__", "__method__",
        "__namespace__", "__trait__",
    )
}
