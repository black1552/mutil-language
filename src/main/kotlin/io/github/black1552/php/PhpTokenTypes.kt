package io.github.black1552.php

import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

/**
 * The token types of the PHP language, plus the token sets the platform asks for.
 *
 * There is exactly one PHP language, so unlike the Go implementation (which has one
 * token-type instance per dialect) this is a singleton. The lexer,
 * [PhpParserDefinition] and [PhpSyntaxHighlighter] all share these instances, which is what
 * makes the highlighting and the PSI agree on token identity.
 */
object PhpTokenTypes {

    /** Root element of the flat PSI tree. */
    val FILE: IFileElementType = IFileElementType(PhpLanguage)

    private fun t(debugName: String): IElementType = IElementType(debugName, PhpLanguage)

    // PHP delimiters: `<?php`, `<?=`, short `<?` and `?>`.
    val OPEN_TAG: IElementType = t("OPEN_TAG")
    val OPEN_TAG_ECHO: IElementType = t("OPEN_TAG_ECHO")
    val CLOSE_TAG: IElementType = t("CLOSE_TAG")

    // Comments: `//`, `#` and `/* ... */`.
    val LINE_COMMENT: IElementType = t("LINE_COMMENT")
    val BLOCK_COMMENT: IElementType = t("BLOCK_COMMENT")

    // Literals.
    val SINGLE_QUOTED_STRING: IElementType = t("SINGLE_QUOTED_STRING")
    val DOUBLE_QUOTED_STRING: IElementType = t("DOUBLE_QUOTED_STRING")
    val NUMBER: IElementType = t("NUMBER")

    // Names.
    val KEYWORD: IElementType = t("KEYWORD")
    val CONSTANT: IElementType = t("CONSTANT")
    val IDENTIFIER: IElementType = t("IDENTIFIER")

    /** A `$name` variable; the dollar sign is part of the token. */
    val VARIABLE: IElementType = t("VARIABLE")

    // Operators and punctuation.
    val OPERATOR: IElementType = t("OPERATOR")
    /** Composite node that wraps a balanced bracket pair for PSI-aware integrations. */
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
 * The words the lexer classifies instead of leaving them as [PhpTokenTypes.IDENTIFIER].
 *
 * PHP keywords are case insensitive, so the sets are stored lower case and the lexer
 * lower cases the candidate before looking it up. `true`, `false`, `null` and the magic
 * constants are literals rather than keywords, hence their separate set.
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
        // Magic constants, valid in any letter case.
        "__class__", "__dir__", "__file__", "__function__", "__line__", "__method__",
        "__namespace__", "__trait__",
    )
}
