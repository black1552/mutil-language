package io.github.black1552.vue

import com.intellij.lexer.LexerBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

/**
 * Vue 单文件组件的手写词法分析器。
 *
 * 一个 `.vue` 文件按上下文分成三段扫描：
 *  - 模板：HTML 标签、属性、字符串、`{{ ... }}` 插值、`<!-- -->` 注释和普通文本；
 *  - `<script>`：JavaScript/TypeScript 的关键字、标识符、数字、字符串、注释与运算符；
 *  - `<style>`：CSS 的选择器/属性名、字符串、数字、颜色值、注释与括号。
 *
 * 这是有状态的 lexer（状态在 `TEMPLATE` / `TAG` / `SCRIPT` / `STYLE` 之间切换），
 * 但每次 [start] 都只需要一个已保存的状态值；`getState()` 返回当前 token 结束时的状态，
 * 因此平台在任意 token 边界重新开始扫描都能得到正确的上下文。
 *
 * 它只负责“着色/注释/括号/选择”的词法层面；类型、补全、诊断、跳转等语义功能由
 * vue-language-server（Volar）通过 LSP4IJ 提供。
 */
class VueLexer : LexerBase() {

    private var buffer: CharSequence = ""
    private var startOffset: Int = 0
    private var endOffset: Int = 0
    private var offset: Int = 0
    private var state: Int = STATE_TEMPLATE
    private var tokenStart: Int = 0
    private var tokenEnd: Int = 0
    private var tokenType: IElementType? = null
    private var tagName: String? = null

    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        this.buffer = buffer
        this.startOffset = startOffset
        this.endOffset = endOffset
        this.offset = startOffset
        this.state = if (initialState in STATE_TEMPLATE..STATE_SCRIPT_TS) initialState else STATE_TEMPLATE
        this.tagName = null
        advance()
    }

    override fun getState(): Int = state

    override fun getTokenType(): IElementType? = tokenType

    override fun getTokenStart(): Int = tokenStart

    override fun getTokenEnd(): Int = tokenEnd

    override fun getBufferSequence(): CharSequence = buffer

    override fun getBufferEnd(): Int = endOffset

    override fun advance() {
        tokenStart = offset
        tokenType = null
        if (offset >= endOffset) {
            tokenEnd = offset
            return
        }
        when (state) {
            STATE_SCRIPT, STATE_SCRIPT_TS -> advanceScript()
            STATE_STYLE -> advanceStyle()
            STATE_INTERPOLATION -> advanceInterpolation()
            STATE_TAG, STATE_CLOSING_TAG, STATE_SCRIPT_OPEN, STATE_STYLE_OPEN -> advanceTag()
            else -> advanceTemplate()
        }
    }

    // ---------------------------------------------------------------------------------------
    // 模板
    // ---------------------------------------------------------------------------------------

    private fun advanceTemplate() {
        val c = buffer[offset]
        when {
            isWhitespace(c) -> emit(TokenType.WHITE_SPACE, scanWhitespace())

            startsWithAt("<!--", offset) -> {
                val end = indexOf("-->", offset + 4)
                emit(VueTokenTypes.HTML_COMMENT, if (end < 0) endOffset else end + 3)
            }

            startsWithAt("{{", offset) -> {
                state = STATE_INTERPOLATION
                emit(VueTokenTypes.INTERPOLATION_OPEN, offset + 2)
            }

            startsWithAt("}}", offset) -> emit(VueTokenTypes.INTERPOLATION_CLOSE, offset + 2)

            c == '<' -> when {
                startsWithAt("</", offset) -> {
                    tagName = null
                    state = STATE_CLOSING_TAG
                    emit(VueTokenTypes.TAG_DELIMITER, offset + 2)
                }

                startsWithAt("<!", offset) || startsWithAt("<?", offset) -> {
                    // <!DOCTYPE ...>、<![CDATA[...]]> 等声明整体作为一个定界符 token。
                    val end = indexOf(">", offset + 2)
                    state = STATE_TEMPLATE
                    tagName = null
                    emit(VueTokenTypes.TAG_DELIMITER, if (end < 0) endOffset else end + 1)
                }

                else -> {
                    tagName = null
                    state = STATE_TAG
                    emit(VueTokenTypes.TAG_DELIMITER, offset + 1)
                }
            }

            else -> {
                // 模板文本：一直扫到空白、下一个标签或插值开始处。
                var i = offset
                while (i < endOffset) {
                    val ch = buffer[i]
                    if (isWhitespace(ch) || ch == '<' || ch == '{' || ch == '}') break
                    i++
                }
                if (i == offset) i++
                emit(VueTokenTypes.TEXT, i)
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // {{ ... }} 插值表达式
    // ---------------------------------------------------------------------------------------

    private fun advanceInterpolation() {
        val c = buffer[offset]

        if (isWhitespace(c)) {
            emit(TokenType.WHITE_SPACE, scanWhitespace())
            return
        }

        if (startsWithAt("}}", offset)) {
            state = STATE_TEMPLATE
            emit(VueTokenTypes.INTERPOLATION_CLOSE, offset + 2)
            return
        }

        if (c == '"' || c == '\'' || c == '`') {
            emit(VueTokenTypes.STRING, scanQuotedString())
            return
        }

        if (c.isDigit() || (c == '.' && offset + 1 < endOffset && buffer[offset + 1].isDigit())) {
            emit(VueTokenTypes.NUMBER, scanNumber())
            return
        }

        if (isIdentifierStart(c)) {
            var i = offset + 1
            while (i < endOffset && isIdentifierPart(buffer[i])) i++
            val text = buffer.substring(offset, i)
            val type = when {
                text in VueKeywords.KEYWORDS -> VueTokenTypes.KEYWORD
                text in VueKeywords.CONSTANTS -> VueTokenTypes.CONSTANT
                else -> VueTokenTypes.IDENTIFIER
            }
            emit(type, i)
            return
        }

        when (c) {
            '(' -> emit(VueTokenTypes.LPAREN, offset + 1)
            ')' -> emit(VueTokenTypes.RPAREN, offset + 1)
            '{' -> emit(VueTokenTypes.LBRACE, offset + 1)
            '}' -> emit(VueTokenTypes.RBRACE, offset + 1)
            '[' -> emit(VueTokenTypes.LBRACKET, offset + 1)
            ']' -> emit(VueTokenTypes.RBRACKET, offset + 1)
            ';' -> emit(VueTokenTypes.SEMICOLON, offset + 1)
            ',' -> emit(VueTokenTypes.COMMA, offset + 1)
            '.' -> emit(VueTokenTypes.DOT, offset + 1)
            ':' -> emit(VueTokenTypes.COLON, offset + 1)
            else -> {
                if (isOperatorChar(c)) {
                    var i = offset + 1
                    while (i < endOffset && isOperatorChar(buffer[i])) i++
                    emit(VueTokenTypes.OPERATOR, i)
                } else {
                    emit(VueTokenTypes.PUNCTUATION, offset + 1)
                }
            }
        }
    }

    private fun advanceTag() {
        val c = buffer[offset]
        when {
            isWhitespace(c) -> emit(TokenType.WHITE_SPACE, scanWhitespace())

            c == '"' || c == '\'' -> emit(VueTokenTypes.ATTRIBUTE_VALUE, scanQuotedString())

            c == '>' -> {
                when (state) {
                    STATE_SCRIPT_OPEN -> {
                        // 读取开始标签的 lang 属性：ts/tsx 走 TypeScript 行，其余走 JavaScript 行。
                        val source = buffer.toString()
                        val tagStart = source.lastIndexOf("<script", offset, ignoreCase = true)
                        val openTag = if (tagStart >= 0) source.substring(tagStart, offset) else ""
                        val isTypeScript = Regex("""(?i)\blang\s*=\s*["']?tsx?["']?""").containsMatchIn(openTag)
                        state = if (isTypeScript) STATE_SCRIPT_TS else STATE_SCRIPT
                    }
                    STATE_STYLE_OPEN -> state = STATE_STYLE
                    else -> state = STATE_TEMPLATE
                }
                tagName = null
                emit(VueTokenTypes.TAG_DELIMITER, offset + 1)
            }

            c == '/' && offset + 1 < endOffset && buffer[offset + 1] == '>' -> {
                state = STATE_TEMPLATE
                tagName = null
                emit(VueTokenTypes.TAG_DELIMITER, offset + 2)
            }

            c == '=' -> emit(VueTokenTypes.OPERATOR, offset + 1)

            c == '<' -> {
                // 标签内部再次出现 '<'（例如属性值未加引号）时，按新的定界符处理。
                tagName = null
                state = if (offset + 1 < endOffset && buffer[offset + 1] == '/') STATE_CLOSING_TAG else STATE_TAG
                emit(VueTokenTypes.TAG_DELIMITER, if (state == STATE_CLOSING_TAG) offset + 2 else offset + 1)
            }

            isTagNameChar(c) -> {
                var i = offset + 1
                while (i < endOffset && isTagNameChar(buffer[i])) i++
                val text = buffer.substring(offset, i)
                if (state == STATE_TAG && tagName == null) {
                    tagName = text
                    when {
                        text.equals("script", ignoreCase = true) -> state = STATE_SCRIPT_OPEN
                        text.equals("style", ignoreCase = true) -> state = STATE_STYLE_OPEN
                    }
                    emit(VueTokenTypes.TAG_NAME, i)
                } else if (state == STATE_CLOSING_TAG && tagName == null) {
                    tagName = text
                    emit(VueTokenTypes.TAG_NAME, i)
                } else {
                    emit(VueTokenTypes.ATTRIBUTE, i)
                }
            }

            else -> emit(VueTokenTypes.PUNCTUATION, offset + 1)
        }
    }

    // ---------------------------------------------------------------------------------------
    // <script> 中的 JavaScript / TypeScript
    // ---------------------------------------------------------------------------------------

    private fun advanceScript() {
        val c = buffer[offset]

        if (isWhitespace(c)) {
            emit(TokenType.WHITE_SPACE, scanWhitespace())
            return
        }

        if (c == '<') {
            val end = closingTagEnd("script")
            if (end > 0) {
                state = STATE_TEMPLATE
                tagName = null
                emit(VueTokenTypes.TAG_DELIMITER, end)
                return
            }
        }

        if (startsWithAt("//", offset)) {
            val nl = indexOf("\n", offset + 2)
            emit(VueTokenTypes.LINE_COMMENT, if (nl < 0) endOffset else nl)
            return
        }

        if (startsWithAt("/*", offset)) {
            val end = indexOf("*/", offset + 2)
            emit(VueTokenTypes.BLOCK_COMMENT, if (end < 0) endOffset else end + 2)
            return
        }

        if (c == '"' || c == '\'' || c == '`') {
            emit(VueTokenTypes.STRING, scanQuotedString())
            return
        }

        if (c.isDigit() || (c == '.' && offset + 1 < endOffset && buffer[offset + 1].isDigit())) {
            emit(VueTokenTypes.NUMBER, scanNumber())
            return
        }

        if (isIdentifierStart(c)) {
            var i = offset + 1
            while (i < endOffset && isIdentifierPart(buffer[i])) i++
            val text = buffer.substring(offset, i)
            val type = when {
                text in VueKeywords.CONSTANTS -> VueTokenTypes.CONSTANT
                text in VueKeywords.JS_KEYWORDS -> VueTokenTypes.KEYWORD
                state == STATE_SCRIPT_TS && text in VueKeywords.TS_KEYWORDS -> VueTokenTypes.KEYWORD
                state == STATE_SCRIPT_TS && text in VueKeywords.TS_TYPES -> VueTokenTypes.TYPE_NAME
                else -> VueTokenTypes.IDENTIFIER
            }
            emit(type, i)
            return
        }

        when (c) {
            '(' -> emit(VueTokenTypes.LPAREN, offset + 1)
            ')' -> emit(VueTokenTypes.RPAREN, offset + 1)
            '{' -> emit(VueTokenTypes.LBRACE, offset + 1)
            '}' -> emit(VueTokenTypes.RBRACE, offset + 1)
            '[' -> emit(VueTokenTypes.LBRACKET, offset + 1)
            ']' -> emit(VueTokenTypes.RBRACKET, offset + 1)
            ';' -> emit(VueTokenTypes.SEMICOLON, offset + 1)
            ',' -> emit(VueTokenTypes.COMMA, offset + 1)
            '.' -> emit(VueTokenTypes.DOT, offset + 1)
            ':' -> emit(VueTokenTypes.COLON, offset + 1)
            else -> {
                if (isOperatorChar(c)) {
                    var i = offset + 1
                    while (i < endOffset && isOperatorChar(buffer[i])) i++
                    emit(VueTokenTypes.OPERATOR, i)
                } else {
                    emit(VueTokenTypes.PUNCTUATION, offset + 1)
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // <style> 中的 CSS
    // ---------------------------------------------------------------------------------------

    private fun advanceStyle() {
        val c = buffer[offset]

        if (isWhitespace(c)) {
            emit(TokenType.WHITE_SPACE, scanWhitespace())
            return
        }

        if (c == '<') {
            val end = closingTagEnd("style")
            if (end > 0) {
                state = STATE_TEMPLATE
                tagName = null
                emit(VueTokenTypes.TAG_DELIMITER, end)
                return
            }
        }

        if (startsWithAt("/*", offset)) {
            val end = indexOf("*/", offset + 2)
            emit(VueTokenTypes.BLOCK_COMMENT, if (end < 0) endOffset else end + 2)
            return
        }

        if (c == '"' || c == '\'') {
            emit(VueTokenTypes.STRING, scanQuotedString())
            return
        }

        if (c == '#' && offset + 1 < endOffset && isHexDigit(buffer[offset + 1])) {
            var i = offset + 1
            while (i < endOffset && isHexDigit(buffer[i])) i++
            emit(VueTokenTypes.NUMBER, i)
            return
        }

        if (c.isDigit() || (c == '.' && offset + 1 < endOffset && buffer[offset + 1].isDigit())) {
            emit(VueTokenTypes.NUMBER, scanNumber())
            return
        }

        if (c.isLetter() || c == '_' || c == '-') {
            var i = offset + 1
            while (i < endOffset && (buffer[i].isLetterOrDigit() || buffer[i] == '_' || buffer[i] == '-')) i++
            emit(VueTokenTypes.IDENTIFIER, i)
            return
        }

        when (c) {
            '{' -> emit(VueTokenTypes.LBRACE, offset + 1)
            '}' -> emit(VueTokenTypes.RBRACE, offset + 1)
            '(' -> emit(VueTokenTypes.LPAREN, offset + 1)
            ')' -> emit(VueTokenTypes.RPAREN, offset + 1)
            '[' -> emit(VueTokenTypes.LBRACKET, offset + 1)
            ']' -> emit(VueTokenTypes.RBRACKET, offset + 1)
            ':' -> emit(VueTokenTypes.COLON, offset + 1)
            ';' -> emit(VueTokenTypes.SEMICOLON, offset + 1)
            ',' -> emit(VueTokenTypes.COMMA, offset + 1)
            '.' -> emit(VueTokenTypes.DOT, offset + 1)
            else -> {
                if (isOperatorChar(c)) {
                    var i = offset + 1
                    while (i < endOffset && isOperatorChar(buffer[i])) i++
                    emit(VueTokenTypes.OPERATOR, i)
                } else {
                    emit(VueTokenTypes.TEXT, offset + 1)
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // 扫描辅助
    // ---------------------------------------------------------------------------------------

    private fun emit(type: IElementType?, end: Int) {
        tokenType = type
        tokenEnd = end.coerceAtMost(endOffset)
        offset = tokenEnd
    }

    private fun scanWhitespace(): Int {
        var i = offset
        while (i < endOffset && isWhitespace(buffer[i])) i++
        return i
    }

    private fun scanQuotedString(): Int {
        val quote = buffer[offset]
        var i = offset + 1
        while (i < endOffset) {
            val ch = buffer[i]
            if (ch == '\\' && i + 1 < endOffset) {
                i += 2
                continue
            }
            if (ch == quote) return i + 1
            i++
        }
        return i
    }

    private fun scanNumber(): Int {
        var i = offset
        if (buffer[i] == '0' && i + 1 < endOffset) {
            val next = buffer[i + 1]
            if (next == 'x' || next == 'X') {
                i += 2
                while (i < endOffset && (isHexDigit(buffer[i]) || buffer[i] == '_')) i++
                return i
            }
            if (next == 'b' || next == 'B') {
                i += 2
                while (i < endOffset && (buffer[i] == '0' || buffer[i] == '1' || buffer[i] == '_')) i++
                return i
            }
            if (next == 'o' || next == 'O') {
                i += 2
                while (i < endOffset && ((buffer[i] in '0'..'7') || buffer[i] == '_')) i++
                return i
            }
        }
        while (i < endOffset && (buffer[i].isDigit() || buffer[i] == '_')) i++
        if (i < endOffset && buffer[i] == '.' && i + 1 < endOffset && buffer[i + 1].isDigit()) {
            i++
            while (i < endOffset && (buffer[i].isDigit() || buffer[i] == '_')) i++
        }
        if (i < endOffset && (buffer[i] == 'e' || buffer[i] == 'E')) {
            var j = i + 1
            if (j < endOffset && (buffer[j] == '+' || buffer[j] == '-')) j++
            var digits = 0
            while (j < endOffset && buffer[j].isDigit()) {
                j++
                digits++
            }
            if (digits > 0) i = j
        }
        return i.coerceAtLeast(offset + 1)
    }

    /** 匹配 `</script>` / `</style>`（允许标签名前后有空白），返回结束位置；不匹配返回 -1。 */
    private fun closingTagEnd(name: String): Int {
        var i = offset + 2
        while (i < endOffset && isWhitespace(buffer[i])) i++
        if (i + name.length > endOffset) return -1
        if (!buffer.substring(i, i + name.length).equals(name, ignoreCase = true)) return -1
        i += name.length
        while (i < endOffset && isWhitespace(buffer[i])) i++
        return if (i < endOffset && buffer[i] == '>') i + 1 else -1
    }

    private fun startsWithAt(text: String, at: Int): Boolean {
        if (at + text.length > endOffset) return false
        for (i in text.indices) {
            if (buffer[at + i] != text[i]) return false
        }
        return true
    }

    private fun indexOf(text: String, from: Int): Int {
        var i = from
        val last = endOffset - text.length
        while (i <= last) {
            if (startsWithAt(text, i)) return i
            i++
        }
        return -1
    }

    private fun isWhitespace(c: Char): Boolean = c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\u000C'

    private fun isTagNameChar(c: Char): Boolean =
        c.isLetterOrDigit() || c == '_' || c == '-' || c == ':' || c == '.' || c == '@' ||
            c == '#' || c == '[' || c == ']' || c == '(' || c == ')' || c == '$'

    private fun isIdentifierStart(c: Char): Boolean = c.isLetter() || c == '_' || c == '$'

    private fun isIdentifierPart(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == '$'

    private fun isHexDigit(c: Char): Boolean = c.isDigit() || c.lowercaseChar() in 'a'..'f'

    private fun isOperatorChar(c: Char): Boolean =
        c == '+' || c == '-' || c == '*' || c == '/' || c == '%' || c == '=' || c == '!' ||
            c == '<' || c == '>' || c == '&' || c == '|' || c == '^' || c == '~' || c == '?' ||
            c == '>'

    private companion object {
        const val STATE_TEMPLATE = 0
        const val STATE_SCRIPT = 1
        const val STATE_STYLE = 2
        const val STATE_SCRIPT_OPEN = 3
        const val STATE_STYLE_OPEN = 4
        const val STATE_TAG = 5
    const val STATE_CLOSING_TAG = 6
    const val STATE_INTERPOLATION = 7
    const val STATE_SCRIPT_TS = 8
    }
}
