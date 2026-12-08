package io.github.black1552.php

import com.intellij.lexer.LexerBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

/**
 * Hand written lexer for PHP, good enough for syntax colouring, comment/brace handling and
 * word selection. Semantics (types, symbols, errors) come from phpactor over LSP.
 *
 * Every token is scanned from its own start offset and [getState] is always 0, so the lexer
 * is restartable at any token boundary and does not carry context between tokens. That is the
 * same contract as the Go lexer in `io.github.black1552.golang.lexer.GoLexer`, and it is why a
 * string or comment is scanned purely from its opening delimiter.
 *
 * Covered: keywords (case insensitive), identifiers, `$variables`, numbers, single and double
 * quoted strings (backtick shell strings share the double-quoted token), `//`, `#` and
 * `/* */` comments, `<?php` / `<?=` / `?>` tags, operators and whitespace.
 *
 * Deliberately not covered, because they need real parser context or a lexer state:
 * heredoc/nowdoc bodies (their delimiters come out as operators around plain tokens), inline
 * HTML outside the PHP tags, and string interpolation (the whole literal is one string token).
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
        // A backtick string runs a shell command and interpolates like a double-quoted one.
        if (c == BACKTICK) return quoted(BACKTICK, types.DOUBLE_QUOTED_STRING)

        if (c.isDigit() || (c == '.' && next.isDigit())) return number()
        if (isIdentifierStart(c)) return identifier()

        // Variadic `...` has to win over the concatenation `.` and the dot operator.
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

    /** `<?php`, `<?=` and the discouraged short tag `<?`. */
    private fun openTag(): IElementType {
        if (charAt(tokenStart + 2) == '=') {
            tokenEnd = tokenStart + 3
            return types.OPEN_TAG_ECHO
        }
        // `<?php` is case insensitive and must not be the prefix of a longer identifier,
        // so that `<?phpecho` does not silently become an open tag.
        if (matchesPhpAt(tokenStart + 2) && !isIdentifierPart(charAt(tokenStart + 5))) {
            tokenEnd = tokenStart + 5
            return types.OPEN_TAG
        }
        // Short tag, and also the XML declaration `<?xml ... ?>` that appears in .phtml files.
        tokenEnd = tokenStart + 2
        return types.OPEN_TAG
    }

    private fun matchesPhpAt(offset: Int): Boolean =
        offset + 3 <= bufferEnd &&
            charAt(offset).lowercaseChar() == 'p' &&
            charAt(offset + 1).lowercaseChar() == 'h' &&
            charAt(offset + 2).lowercaseChar() == 'p'

    /** `#[...]` opens a PHP 8 attribute, not a comment, so it is left to the normal operators. */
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
     * A quoted literal. PHP strings may span lines, but an unterminated one is stopped at the
     * end of the line anyway: a stray quote then costs one line of colouring instead of
     * swallowing the rest of the file.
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

    /** Longest match against the PHP operator list; returns the matched length, or 0. */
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

        /** Ordered longest first so that `?->` wins over `->` and `?`, and `**=` over `**`. */
        val OPERATORS = arrayOf(
            "?->", "<=>", "===", "!==", "**=", "<<=", ">>=", "??=", "...",
            "->", "=>", "::", "??", "**", "++", "--", "==", "!=", "<>", "<=", ">=", "&&",
            "||", "+=", "-=", "*=", "/=", ".=", "%=", "&=", "|=", "^=", "<<", ">>",
            "+", "-", "*", "/", "%", "=", "!", "<", ">", "&", "|", "^", "~", "?", ":", "@", "\\",
        )
    }
}
