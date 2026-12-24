package io.github.black1552.python

import com.intellij.lexer.LexerBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

/**
 * 手写的 Python 词法分析器，足以支持语法着色、注释/括号处理以及
 * 单词选择。语义（类型、符号、错误）由 basedpyright 或 pyright 通过 LSP 提供。
 *
 * 每个 token 都从自身的起始偏移开始扫描，且 [getState] 始终为 0，因此词法分析器
 * 可在任意 token 边界重新开始，且不在 token 之间携带上下文。这与
 * [io.github.black1552.php.PhpLexer] 以及 Go 词法分析器遵循同一
 * 约定，也是字符串或注释完全从其起始定界符开始扫描的原因。
 *
 * 覆盖范围：`#` 行注释、带转义的单/双引号字符串、三引号字符串
 * （包括 `r`、`b`、`f`、`u` 以及两字母前缀）、数字字面量（十进制、浮点数、
 * 指数、虚数以及 `0x` / `0o` / `0b`）、关键字、内置项、常量、标识符、
 * 装饰器、运算符、括号和标点。
 *
 * 有意不覆盖以下内容，因为它们需要解析器上下文或有状态的词法分析器：f-string
 * 替换字段（`f"{value}"` 是一个 STRING token，与 PHP 高亮器一样）、字符串
 * 插值、f-string 表达式中的嵌套引号，以及 `match` / `case` 等软关键字。
 * 未闭合的普通字符串会在所在行行尾停止；未闭合的三引号字符串会一直延伸到
 * 文件末尾，与 Python 自身的分词器一致。
 */
class PythonLexer : LexerBase() {

    private val types = PythonTokenTypes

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

    private fun charAt(offset: Int): Char = if (offset < bufferEnd) buffer[offset] else '\u0000'

    private fun scan(): IElementType {
        val c = buffer[tokenStart]
        val next = charAt(tokenStart + 1)

        if (c.isWhitespace()) return whitespace()
        if (c == HASH) return lineComment()
        if (isQuote(c)) return string(quoteOffset = tokenStart)

        if (c.isDigit() || (c == DOT && next.isDigit())) return number()

        if (isIdentifierStart(c)) {
            val prefixLength = stringPrefixLength()
            if (prefixLength > 0) return string(quoteOffset = tokenStart + prefixLength)
            return identifier()
        }

        // 运算符在单字符标点之前按最长优先匹配，因此 `**=`、
        // `//=`、`:=`、`->`、`...` 和 `@=` 会优先于它们的前缀。单个 `@`、`.` 和 `:`
        // 不在运算符表中：除非属于上述多字符运算符之一，
        // 否则它们是标点（或装饰器）。
        val operatorLength = matchOperator()
        if (operatorLength > 0) {
            tokenEnd = tokenStart + operatorLength
            return types.OPERATOR
        }

        when (c) {
            '(' -> return single(types.LPAREN)
            ')' -> return single(types.RPAREN)
            '{' -> return single(types.LBRACE)
            '}' -> return single(types.RBRACE)
            '[' -> return single(types.LBRACKET)
            ']' -> return single(types.RBRACKET)
            ',' -> return single(types.COMMA)
            ';' -> return single(types.SEMICOLON)
            '.' -> return single(types.DOT)
            ':' -> return single(types.COLON)
            '@' -> return single(if (isAtLineStart(tokenStart)) types.DECORATOR else types.OPERATOR)
        }

        tokenEnd = tokenStart + 1
        return TokenType.BAD_CHARACTER
    }

    private fun single(type: IElementType): IElementType {
        tokenEnd = tokenStart + 1
        return type
    }

    private fun whitespace(): IElementType {
        var i = tokenStart
        while (i < bufferEnd && buffer[i].isWhitespace()) i++
        tokenEnd = i
        return TokenType.WHITE_SPACE
    }

    /** 从 `#` 到行尾。 */
    private fun lineComment(): IElementType {
        var i = tokenStart + 1
        while (i < bufferEnd && buffer[i] != '\n' && buffer[i] != '\r') i++
        tokenEnd = i
        return types.LINE_COMMENT
    }

    /**
     * 从起始引号开始的字符串字面量。[quoteOffset] 位于任何 `r` / `b` / `f`
     * / `u` 前缀之后，该前缀仍是 token 的一部分。普通字符串和原始字符串中，
     * 反斜杠都会连同其后的字符一起被跳过：即使在原始字符串中，反斜杠
     * 仍会阻止下一个引号结束字面量，这与 Python 分词器的行为一致。
     * 原始字符串除此之外只在取值上不同，结束位置并无区别。
     */
    private fun string(quoteOffset: Int): IElementType {
        val quote = buffer[quoteOffset]
        val triple = charAt(quoteOffset + 1) == quote && charAt(quoteOffset + 2) == quote
        var i = quoteOffset + if (triple) 3 else 1
        while (i < bufferEnd) {
            val ch = buffer[i]
            if (ch == BACKSLASH) {
                // 跳过 `\` 及其转义的字符；CRLF 行延续算作一次换行。
                i += if (charAt(i + 1) == '\r' && charAt(i + 2) == '\n') 3 else 2
                continue
            }
            if (triple) {
                if (ch == quote && charAt(i + 1) == quote && charAt(i + 2) == quote) {
                    i += 3
                    break
                }
                i++
            } else {
                if (ch == quote) {
                    i++
                    break
                }
                // 普通字符串不会跨原始换行；在换行前停止，这样落单的
                // 引号只会影响一行的着色，而不会吞掉文件的其余部分。
                if (ch == '\n' || ch == '\r') break
                i++
            }
        }
        tokenEnd = minOf(i, bufferEnd)
        return if (triple) types.TRIPLE_QUOTED_STRING else types.STRING
    }

    /**
     * 当可识别的字符串前缀（`r`、`u`、`b`、`f`、`rb`、`br`、`fr`、`rf`）
     * 紧接引号时返回其长度，否则返回 0。该函数只在以标识符字符开头的
     * token 上调用，因此 `rb"..."` 会成为单个字符串 token，而不是
     * 标识符后跟一个字符串。
     */
    private fun stringPrefixLength(): Int {
        if (isQuote(charAt(tokenStart))) return 0
        for (length in 2 downTo 1) {
            if (tokenStart + length >= bufferEnd) continue
            if (!isQuote(charAt(tokenStart + length))) continue
            val prefix = buffer.subSequence(tokenStart, tokenStart + length).toString().lowercase()
            if (prefix in STRING_PREFIXES) return length
        }
        return 0
    }

    private fun number(): IElementType {
        var i = tokenStart
        if (buffer[i] == '0' && i + 1 < bufferEnd) {
            when (charAt(i + 1)) {
                'x', 'X' -> {
                    i += 2
                    while (i < bufferEnd && (isHexDigit(buffer[i]) || buffer[i] == '_')) i++
                    return finishNumber(i)
                }
                'b', 'B' -> {
                    i += 2
                    while (i < bufferEnd && (buffer[i] == '0' || buffer[i] == '1' || buffer[i] == '_')) i++
                    return finishNumber(i)
                }
                'o', 'O' -> {
                    i += 2
                    while (i < bufferEnd && (buffer[i] in '0'..'7' || buffer[i] == '_')) i++
                    return finishNumber(i)
                }
            }
        }
        while (i < bufferEnd && (buffer[i].isDigit() || buffer[i] == '_')) i++
        if (i < bufferEnd && buffer[i] == DOT && charAt(i + 1) != DOT) {
            i++
            while (i < bufferEnd && (buffer[i].isDigit() || buffer[i] == '_')) i++
        }
        if (i < bufferEnd && (buffer[i] == 'e' || buffer[i] == 'E')) {
            var j = i + 1
            if (j < bufferEnd && (buffer[j] == '+' || buffer[j] == '-')) j++
            if (j < bufferEnd && buffer[j].isDigit()) {
                i = j
                while (i < bufferEnd && (buffer[i].isDigit() || buffer[i] == '_')) i++
            }
        }
        if (i < bufferEnd && (buffer[i] == 'j' || buffer[i] == 'J')) i++
        return finishNumber(i)
    }

    private fun finishNumber(end: Int): IElementType {
        tokenEnd = end
        return types.NUMBER
    }

    private fun identifier(): IElementType {
        var i = tokenStart
        while (i < bufferEnd && isIdentifierPart(buffer[i])) i++
        tokenEnd = i
        val text = buffer.subSequence(tokenStart, tokenEnd).toString()
        return when (text) {
            in PythonKeywords.KEYWORDS -> types.KEYWORD
            in PythonKeywords.BUILTINS -> types.BUILTIN
            in PythonKeywords.CONSTANTS -> types.CONSTANT
            else -> types.IDENTIFIER
        }
    }

    private fun isIdentifierStart(c: Char): Boolean = c == '_' || c.isLetter()

    private fun isIdentifierPart(c: Char): Boolean = c == '_' || c.isLetterOrDigit()

    private fun isHexDigit(c: Char): Boolean = c.isDigit() || c in 'a'..'f' || c in 'A'..'F'

    private fun isQuote(c: Char): Boolean = c == '\'' || c == '"'

    /**
     * 判断 [offset] 所在行在其之前是否只有水平空白。装饰器的 `@` 是
     * 逻辑行的第一个非空白字符；其他任何 `@` 都是矩阵乘法。
     * 词法分析器是无状态的，因此这里在同一缓冲区中向前回看，
     * 而不是记忆前一个 token。
     */
    private fun isAtLineStart(offset: Int): Boolean {
        var i = offset - 1
        while (i >= 0) {
            val ch = buffer[i]
            if (ch == '\n' || ch == '\r') return true
            if (!ch.isWhitespace()) return false
            i--
        }
        return true
    }

    /** 对 Python 运算符列表做最长匹配；返回匹配长度，没有匹配时返回 0。 */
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
        const val HASH = '#'
        const val BACKSLASH = '\\'
        const val DOT = '.'

        /** 可紧邻引号之前的字符串前缀，以小写保存。 */
        val STRING_PREFIXES = setOf("r", "u", "b", "f", "rb", "br", "fr", "rf")

        /** 按最长优先排序，使 `**=` 优先于 `**` 和 `*`，`...` 优先于 `.`。 */
        val OPERATORS = arrayOf(
            "**=", "//=", ">>=", "<<=", "...", ":=", "->", "==", "!=", "<=", ">=",
            "**", "//", "<<", ">>", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "@=",
            "+", "-", "*", "/", "%", "=", "<", ">", "&", "|", "^", "~", "\\",
        )
    }
}
