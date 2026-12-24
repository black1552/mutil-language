package io.github.black1552.lua

import com.intellij.lexer.LexerBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

/**
 * 手写的 Lua 词法分析器，足以支持语法着色、注释/括号处理和按词选择。
 * 语义（类型、符号、错误）来自通过 LSP 提供的 LuaLS。
 *
 * 每个词法单元都从自身的起始偏移开始扫描，且 [getState] 始终为 0，
 * 因此词法分析器可以在任意词法单元边界重新开始，且不在词法单元之间携带上下文——
 * 这与 [io.github.black1552.php.PhpLexer] 以及 Go/Python 词法分析器的约定相同。
 *
 * 覆盖范围：`--` 行注释、`--[[ ... ]]` / `--[=[ ... ]=]` 长注释、
 * 任意括号级别的 `[[ ... ]]` / `[=[ ... ]=]` 长字符串、
 * 带转义（包括转义换行）的单引号和双引号字符串、
 * 带指数部分的十进制和十六进制数字、关键字、常量（`true`、`false`、`nil`）、标识符、
 * 运算符、括号和标点。位于偏移 0 的 shebang 行（`#!...`）按行注释处理。
 *
 * 有意不覆盖：长字符串括号级别的运行时含义仍会被正确切分为词法单元，
 * 但格式错误的级别不会被诊断；没有结束括号的长注释或长字符串会一直延伸到文件末尾；
 * Lua 5.4 属性（`<const>`）只会被当作运算符/标识符。
 * 这些都不影响高亮或 LSP 功能。
 */
class LuaLexer : LexerBase() {

    private val types = LuaTokenTypes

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

        // `--` 开始一个注释；紧跟其后的长括号使其成为块注释。
        if (c == '-' && next == '-') return comment()

        // 脚本可能以 `#!` 开头，这不是 Lua 语法。将其按行注释处理，
        // 而不是当作孤立的长度运算符后跟一个非法字符。
        if (c == '#' && tokenStart == 0 && next == '!') return lineComment(prefixLength = 2)

        if (c == '[') {
            val level = longBracketLevel(tokenStart)
            if (level >= 0) return longString(level)
        }
        if (c == '\'' || c == '"') return quoted(c)

        if (c.isDigit() || (c == '.' && next.isDigit())) return number()
        if (isIdentifierStart(c)) return identifier()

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

    private fun lineComment(prefixLength: Int): IElementType {
        var i = tokenStart + prefixLength
        while (i < bufferEnd && buffer[i] != '\n' && buffer[i] != '\r') i++
        tokenEnd = i
        return types.LINE_COMMENT
    }

    /**
     * `--` 后跟一个可选的长括号开始符。`---[[` 是行注释，因为 `--` 之后的字符是 `-` 而不是 `[`；
     * 这与 Lua 自身的词法分析器一致。
     */
    private fun comment(): IElementType {
        val afterPrefix = tokenStart + 2
        val level = longBracketLevel(afterPrefix)
        if (level >= 0) {
            val contentStart = afterPrefix + level + 2
            tokenEnd = longBracketEnd(contentStart, level)
            return types.BLOCK_COMMENT
        }
        return lineComment(prefixLength = 2)
    }

    /**
     * 返回 [offset] 处作为长括号开始符的 `=` 号数量；若该处字符不是 `[=*[` 则返回 -1。
     * 级别 0 是 `[[`，级别 1 是 `[=[`，依此类推。
     */
    private fun longBracketLevel(offset: Int): Int {
        if (offset >= bufferEnd || buffer[offset] != '[') return -1
        var i = offset + 1
        var level = 0
        while (i < bufferEnd && buffer[i] == '=') {
            level++
            i++
        }
        return if (i < bufferEnd && buffer[i] == '[') level else -1
    }

    /** 查找给定级别匹配的 `]=*]`，并返回其结束位置之后的偏移。 */
    private fun longBracketEnd(contentStart: Int, level: Int): Int {
        var i = contentStart
        while (i < bufferEnd) {
            if (buffer[i] == ']') {
                var j = i + 1
                var equals = 0
                while (j < bufferEnd && buffer[j] == '=' && equals < level) {
                    equals++
                    j++
                }
                if (equals == level && j < bufferEnd && buffer[j] == ']') return j + 1
            }
            i++
        }
        return bufferEnd
    }

    private fun longString(level: Int): IElementType {
        val contentStart = tokenStart + level + 2
        tokenEnd = longBracketEnd(contentStart, level)
        return types.LONG_STRING
    }

    /**
     * 短字符串。Lua 的引号字符串不能包含原始换行，
     * 因此未闭合的字符串会像 PHP 词法分析器那样在行尾停止。
     * 反斜杠会转义下一个字符（包括换行以及 CRLF 换行对）。
     */
    private fun quoted(quote: Char): IElementType {
        var i = tokenStart + 1
        while (i < bufferEnd) {
            val ch = buffer[i]
            if (ch == BACKSLASH) {
                i += if (charAt(i + 1) == '\r' && charAt(i + 2) == '\n') 3 else 2
                continue
            }
            if (ch == quote) {
                i++
                break
            }
            if (ch == '\n' || ch == '\r') break
            i++
        }
        tokenEnd = minOf(i, bufferEnd)
        return types.STRING
    }

    private fun number(): IElementType {
        var i = tokenStart
        if (buffer[i] == '0' && i + 1 < bufferEnd && (charAt(i + 1) == 'x' || charAt(i + 1) == 'X')) {
            i += 2
            while (i < bufferEnd && isHexDigit(buffer[i])) i++
            if (i < bufferEnd && buffer[i] == '.' && charAt(i + 1) != '.') {
                i++
                while (i < bufferEnd && isHexDigit(buffer[i])) i++
            }
            if (i < bufferEnd && (buffer[i] == 'p' || buffer[i] == 'P')) {
                var j = i + 1
                if (j < bufferEnd && (buffer[j] == '+' || buffer[j] == '-')) j++
                if (j < bufferEnd && buffer[j].isDigit()) {
                    i = j
                    while (i < bufferEnd && buffer[i].isDigit()) i++
                }
            }
            return finishNumber(i)
        }
        while (i < bufferEnd && buffer[i].isDigit()) i++
        if (i < bufferEnd && buffer[i] == '.' && charAt(i + 1) != '.') {
            i++
            while (i < bufferEnd && buffer[i].isDigit()) i++
        }
        if (i < bufferEnd && (buffer[i] == 'e' || buffer[i] == 'E')) {
            var j = i + 1
            if (j < bufferEnd && (buffer[j] == '+' || buffer[j] == '-')) j++
            if (j < bufferEnd && buffer[j].isDigit()) {
                i = j
                while (i < bufferEnd && buffer[i].isDigit()) i++
            }
        }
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
            in LuaKeywords.KEYWORDS -> types.KEYWORD
            in LuaKeywords.CONSTANTS -> types.CONSTANT
            else -> types.IDENTIFIER
        }
    }

    private fun isIdentifierStart(c: Char): Boolean = c == '_' || c in 'a'..'z' || c in 'A'..'Z'

    private fun isIdentifierPart(c: Char): Boolean = isIdentifierStart(c) || c in '0'..'9'

    private fun isHexDigit(c: Char): Boolean = c.isDigit() || c in 'a'..'f' || c in 'A'..'F'

    /** 在 Lua 运算符列表中取最长匹配；返回匹配的长度，没有匹配时返回 0。 */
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
        const val BACKSLASH = '\\'

        /**
         * 按最长优先排序，使 `...` 优先于 `..` 和 `.`，`//` 优先于 `/`，`==` 优先于 `=`，
         * `::` 优先于 `:`，而 `--` 在考虑运算符之前就已按注释处理。
         * `..=` 不是 Lua 运算符。
         */
        val OPERATORS = arrayOf(
            "...", "..", "//", "<<", ">>", "==", "~=", "<=", ">=", "::",
            "+", "-", "*", "/", "%", "^", "#", "&", "~", "|", "<", ">", "=",
        )
    }
}
