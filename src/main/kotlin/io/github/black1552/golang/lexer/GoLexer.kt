package io.github.black1552.golang.lexer

import com.intellij.lexer.LexerBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import io.github.black1552.golang.lang.GoDialect

/**
 * 手写的词法分析器，足以支持语法着色、注释/花括号处理以及单词选择。
 * 语义（类型、符号、错误）来自 gopls。
 *
 * 每个 token 都从各自的起始偏移量开始扫描，因此词法分析器可以在任意 token
 * 边界重新开始，并能始终报告状态 0。
 */
class GoLexer(private val dialect: GoDialect) : LexerBase() {

    private val types = dialect.tokens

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

        if (c == '/' && next == '/') return lineComment()
        if (c == '/' && next == '*') return blockComment()
        if (dialect.supportsRawStrings && c == BACKTICK) return rawString()
        if (c == '"') return quoted('"', types.STRING)
        if (dialect.supportsRunes && c == SINGLE_QUOTE) return quoted(SINGLE_QUOTE, types.CHAR)
        if (c.isDigit() || (c == '.' && next.isDigit())) return number()
        if (isIdentifierStart(c)) return identifier()

        when (c) {
            '(' -> return single(types.LPAREN)
            ')' -> return single(types.RPAREN)
            '{' -> return single(types.LBRACE)
            '}' -> return single(types.RBRACE)
            '[' -> return single(types.LBRACKET)
            ']' -> return single(types.RBRACKET)
            ',' -> return single(types.COMMA)
            ';' -> return single(types.SEMICOLON)
        }

        val operatorLength = matchOperator()
        if (operatorLength > 0) {
            tokenEnd = tokenStart + operatorLength
            return types.OPERATOR
        }
        if (c == '.') return single(types.DOT)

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

    private fun lineComment(): IElementType {
        var i = tokenStart + 2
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

    private fun rawString(): IElementType {
        var i = tokenStart + 1
        while (i < bufferEnd && buffer[i] != BACKTICK) i++
        tokenEnd = if (i < bufferEnd) i + 1 else bufferEnd
        return types.RAW_STRING
    }

    /** 解释型字符串或 rune 字面量；未终止的字面量在行尾停止。 */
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

    private fun number(): IElementType {
        var i = tokenStart
        while (i < bufferEnd) {
            val ch = buffer[i]
            val previous = if (i > tokenStart) buffer[i - 1] else ' '
            val isExponentSign = (ch == '+' || ch == '-') &&
                (previous == 'e' || previous == 'E' || previous == 'p' || previous == 'P')
            if (ch.isLetterOrDigit() || ch == '_' || ch == '.' || isExponentSign) i++ else break
        }
        tokenEnd = i
        return types.NUMBER
    }

    private fun identifier(): IElementType {
        var i = tokenStart
        while (i < bufferEnd && isIdentifierPart(buffer[i])) i++
        tokenEnd = i
        val text = buffer.subSequence(tokenStart, tokenEnd).toString()
        return when (text) {
            in dialect.keywords -> types.KEYWORD
            in dialect.constants -> types.CONSTANT
            in dialect.builtins -> types.BUILTIN
            else -> types.IDENTIFIER
        }
    }

    private fun isIdentifierStart(c: Char): Boolean = c == '_' || c.isLetter()

    private fun isIdentifierPart(c: Char): Boolean = c == '_' || c.isLetterOrDigit()

    /** 与 Go 运算符列表做最长匹配；返回匹配到的长度，匹配不到则返回 0。 */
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
        val BACKTICK = 96.toChar()
        val SINGLE_QUOTE = 39.toChar()
        val BACKSLASH = 92.toChar()
        val NEW_LINE = 10.toChar()


        /** 按长度从长到短排列，确保 `<<=` 优先于 `<<` 和 `<`。 */
        val OPERATORS = arrayOf(
            "<<=", ">>=", "&^=", "...",
            "&&", "||", "<-", "++", "--", "==", "!=", "<=", ">=", ":=",
            "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<", ">>", "&^",
            "+", "-", "*", "/", "%", "&", "|", "^", "<", ">", "=", "!", "~", ":",
        )
    }
}
