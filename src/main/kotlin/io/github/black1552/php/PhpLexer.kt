package io.github.black1552.php

import com.intellij.lexer.LexerBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

/**
 * 手写的 PHP 词法分析器，足以支持语法着色、注释/括号处理以及
 * 单词选择。语义（类型、符号、错误）由 phpactor 通过 LSP 提供。
 *
 * 每个 token 都从自身的起始偏移开始扫描，且 [getState] 始终为 0，因此词法分析器
 * 可在任意 token 边界重新开始，且不在 token 之间携带上下文。这与
 * `io.github.black1552.golang.lexer.GoLexer` 中的 Go 词法分析器遵循同一约定，
 * 也是字符串或注释完全从其起始定界符开始扫描的原因。
 *
 * 覆盖范围：关键字（大小写不敏感）、标识符、`$variables`、数字、单引号和双引号
 * 字符串（反引号 shell 字符串与双引号字符串共用同一个 token）、`//`、`#` 和
 * `/* */` 注释、`<?php` / `<?=` / `?>` 标签、运算符以及空白字符。
 *
 * 有意不覆盖以下内容，因为它们需要真正的解析器上下文或词法状态：
 * heredoc/nowdoc 正文（其定界符会作为普通 token 周围的运算符出现）、PHP 标签之外的
 * 内联 HTML，以及字符串插值（整个字面量是一个字符串 token）。
 */
class PhpLexer : LexerBase() {

    private val types = PhpTokenTypes

    private var buffer: CharSequence = ""
    private var bufferEnd = 0
    private var tokenStart = 0
    private var tokenEnd = 0
    private var currentToken: IElementType? = null

    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        this.buffer = buffer
        this.bufferEnd = endOffset
        this.tokenStart = startOffset
        this.tokenEnd = startOffset
        advance()
    }

    override fun getState(): Int = 0

    override fun getTokenType(): IElementType? = currentToken

    override fun getTokenStart(): Int = tokenStart

    override fun getTokenEnd(): Int = tokenEnd

    override fun getBufferSequence(): CharSequence = buffer

    override fun getBufferEnd(): Int = bufferEnd

    override fun advance() {
        tokenStart = tokenEnd
        if (tokenStart >= bufferEnd) {
            currentToken = null
            return
        }
        currentToken = scan()
    }

    private fun charAt(offset: Int): Char = if (offset < bufferEnd) buffer[offset] else ' '

    private fun scan(): IElementType {
        val c = charAt(tokenStart)
        val next = charAt(tokenStart + 1)

        if (c.isWhitespace()) return whitespace()

        if (c == '<' && next == '?') return openTag()
        if (c == '?' && next == '>') return twoChars(types.CLOSE_TAG)

        if (c == '/' && next == '/') return lineComment(prefixLength = 2)
        if (c == '/' && next == '*') return blockComment()
        if (c == '#') return hashToken()
        if (c == '$') return variable()

        if (c == SINGLE_QUOTE) return quoted(SINGLE_QUOTE, types.SINGLE_QUOTED_STRING)
        if (c == DOUBLE_QUOTE) return quoted(DOUBLE_QUOTE, types.DOUBLE_QUOTED_STRING)
        // 反引号字符串会执行 shell 命令，并且像双引号字符串一样支持插值。
        if (c == BACKTICK) return quoted(BACKTICK, types.DOUBLE_QUOTED_STRING)

        if (c.isDigit() || (c == '.' && next.isDigit())) return number()
        if (isIdentifierStart(c)) return identifier()

        // 可变参数 `...` 必须优先于连接符 `.` 和点运算符。
        if (c == '.' && next == '.' && charAt(tokenStart + 2) == '.') return threeChars(types.OPERATOR)

        when (c) {
            '(' -> return single(types.LPAREN)
            ')' -> return single(types.RPAREN)
            '{' -> return single(types.LBRACE)
            '}' -> return single(types.RBRACE)
            '[' -> return single(types.LBRACKET)
            ']' -> return single(types.RBRACKET)
            ';' -> return single(types.SEMICOLON)
            ',' -> return single(types.COMMA)
            '.' -> return single(types.DOT)
        }

        val operatorLength = matchOperator()
        if (operatorLength > 0) {
            tokenEnd = tokenStart + operatorLength
            return types.OPERATOR
        }

        tokenEnd = tokenStart + 1
        return TokenType.BAD_CHARACTER
    }

    private fun single(type: IElementType): IElementType {
        tokenEnd = tokenStart + 1
        return type
    }

    private fun twoChars(type: IElementType): IElementType {
        tokenEnd = tokenStart + 2
        return type
    }

    private fun threeChars(type: IElementType): IElementType {
        tokenEnd = tokenStart + 3
        return type
    }

    private fun whitespace(): IElementType {
        var i = tokenStart
        while (i < bufferEnd && buffer[i].isWhitespace()) i++
        tokenEnd = i
        return TokenType.WHITE_SPACE
    }

    /** `<?php`、`<?=` 以及不推荐的短标签 `<?`。 */
    private fun openTag(): IElementType {
        if (charAt(tokenStart + 2) == '=') {
            tokenEnd = tokenStart + 3
            return types.OPEN_TAG_ECHO
        }
        // `<?php` 大小写不敏感，且不能是更长标识符的前缀，
        // 这样 `<?phpecho` 就不会悄悄变成开始标签。
        if (matchesPhpAt(tokenStart + 2) && !isIdentifierPart(charAt(tokenStart + 5))) {
            tokenEnd = tokenStart + 5
            return types.OPEN_TAG
        }
        // 短标签，以及出现在 .phtml 文件中的 XML 声明 `<?xml ... ?>`。
        tokenEnd = tokenStart + 2
        return types.OPEN_TAG
    }

    private fun matchesPhpAt(offset: Int): Boolean =
        offset + 3 <= bufferEnd &&
            charAt(offset).lowercaseChar() == 'p' &&
            charAt(offset + 1).lowercaseChar() == 'h' &&
            charAt(offset + 2).lowercaseChar() == 'p'

    /** `#[...]` 开启的是 PHP 8 属性而非注释，因此留给普通运算符处理。 */
    private fun hashToken(): IElementType {
        if (charAt(tokenStart + 1) == '[') return single(types.OPERATOR)
        return lineComment(prefixLength = 1)
    }

    private fun lineComment(prefixLength: Int): IElementType {
        var i = tokenStart + prefixLength
        while (i < bufferEnd && buffer[i] != NEW_LINE) i++
        tokenEnd = i
        return types.LINE_COMMENT
    }

    private fun blockComment(): IElementType {
        var i = tokenStart + 2
        while (i < bufferEnd) {
            if (buffer[i] == '*' && i + 1 < bufferEnd && buffer[i + 1] == '/') {
                i += 2
                break
            }
            i++
        }
        tokenEnd = minOf(i, bufferEnd)
        return types.BLOCK_COMMENT
    }

    /**
     * 带引号的字面量。PHP 字符串可以跨行，但未闭合的字符串仍会在
     * 行尾停止：一个落单的引号只会影响一行的着色，而不会
     * 吞掉文件的其余部分。
     */
    private fun quoted(quote: Char, type: IElementType): IElementType {
        var i = tokenStart + 1
        while (i < bufferEnd) {
            val ch = buffer[i]
            when {
                ch == BACKSLASH -> i += 2
                ch == quote -> {
                    i++
                    break
                }
                ch == NEW_LINE -> break
                else -> i++
            }
        }
        tokenEnd = minOf(i, bufferEnd)
        return type
    }

    private fun variable(): IElementType {
        if (!isIdentifierStart(charAt(tokenStart + 1))) {
            tokenEnd = tokenStart + 1
            return TokenType.BAD_CHARACTER
        }
        var i = tokenStart + 2
        while (i < bufferEnd && isIdentifierPart(buffer[i])) i++
        tokenEnd = i
        return types.VARIABLE
    }

    private fun number(): IElementType {
        var i = tokenStart
        while (i < bufferEnd) {
            val ch = buffer[i]
            val previous = if (i > tokenStart) buffer[i - 1] else ' '
            val isExponentSign = (ch == '+' || ch == '-') &&
                (previous == 'e' || previous == 'E')
            if (ch.isLetterOrDigit() || ch == '_' || ch == '.' || isExponentSign) i++ else break
        }
        tokenEnd = i
        return types.NUMBER
    }

    private fun identifier(): IElementType {
        var i = tokenStart
        while (i < bufferEnd && isIdentifierPart(buffer[i])) i++
        tokenEnd = i
        val text = buffer.subSequence(tokenStart, tokenEnd).toString().lowercase()
        return when (text) {
            in PhpKeywords.KEYWORDS -> types.KEYWORD
            in PhpKeywords.CONSTANTS -> types.CONSTANT
            else -> types.IDENTIFIER
        }
    }

    private fun isIdentifierStart(c: Char): Boolean = c == '_' || c.isLetter()

    private fun isIdentifierPart(c: Char): Boolean = c == '_' || c.isLetterOrDigit()

    /** 对 PHP 运算符列表做最长匹配；返回匹配长度，没有匹配时返回 0。 */
    private fun matchOperator(): Int {
        for (op in OPERATORS) {
            if (op.length > bufferEnd - tokenStart) continue
            var matches = true
            for (k in op.indices) {
                if (buffer[tokenStart + k] != op[k]) {
                    matches = false
                    break
                }
            }
            if (matches) return op.length
        }
        return 0
    }

    private companion object {
        const val NEW_LINE = '\n'
        const val BACKSLASH = '\\'
        const val SINGLE_QUOTE = '\''
        const val DOUBLE_QUOTE = '"'
        const val BACKTICK = '`'

        /** 按最长优先排序，使 `?->` 优先于 `->` 和 `?`，`**=` 优先于 `**`。 */
        val OPERATORS = arrayOf(
            "?->", "<=>", "===", "!==", "**=", "<<=", ">>=", "??=", "...",
            "->", "=>", "::", "??", "**", "++", "--", "==", "!=", "<>", "<=", ">=", "&&",
            "||", "+=", "-=", "*=", "/=", ".=", "%=", "&=", "|=", "^=", "<<", ">>",
            "+", "-", "*", "/", "%", "=", "!", "<", ">", "&", "|", "^", "~", "?", ":", "@", "\\",
        )
    }
}
