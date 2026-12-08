package io.github.black1552.golang.lexer

import com.intellij.psi.TokenType
import io.github.black1552.golang.lang.GoLanguage
import io.github.black1552.golang.lang.GoModLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The lexer is pure text in, tokens out, so it can be tested without an IDE fixture.
 * Literals are assembled from character codes to keep escapes out of the test source.
 */
class GoLexerTest {

    private val quote = 34.toChar()
    private val backtick = 96.toChar()
    private val singleQuote = 39.toChar()

    /** Tokens with whitespace dropped, as "TYPE:text" pairs. */
    private fun tokens(dialect: io.github.black1552.golang.lang.GoDialect, text: String): List<String> {
        val lexer = GoLexer(dialect)
        lexer.start(text)
        val result = mutableListOf<String>()
        while (true) {
            val type = lexer.tokenType ?: break
            if (type != TokenType.WHITE_SPACE) {
                result.add(type.toString() + ":" + lexer.tokenText)
            }
            lexer.advance()
        }
        return result
    }

    private fun go(text: String) = tokens(GoLanguage, text)

    @Test
    fun classifiesIdentifierKinds() {
        assertEquals(
            listOf("KEYWORD:func", "IDENTIFIER:main", "LPAREN:(", "RPAREN:)", "LBRACE:{", "RBRACE:}"),
            go("func main() {}"),
        )
        assertEquals(listOf("BUILTIN:len", "LPAREN:(", "IDENTIFIER:xs", "RPAREN:)"), go("len(xs)"))
        assertEquals(listOf("CONSTANT:nil", "CONSTANT:true", "CONSTANT:iota"), go("nil true iota"))
    }

    @Test
    fun readsAllThreeStringForms() {
        assertEquals(listOf("STRING:" + quote + "hi" + quote), go(quote + "hi" + quote))
        assertEquals(listOf("RAW_STRING:" + backtick + "a\nb" + backtick), go(backtick + "a\nb" + backtick))
        assertEquals(listOf("CHAR:" + singleQuote + "x" + singleQuote), go(singleQuote + "x" + singleQuote))
    }

    @Test
    fun unterminatedStringStopsAtEndOfLine() {
        val source = quote + "oops\nvar x = 1"
        val tokens = go(source)
        assertEquals("STRING:" + quote + "oops", tokens.first())
        assertEquals("KEYWORD:var", tokens[1])
    }

    @Test
    fun readsComments() {
        assertEquals(listOf("LINE_COMMENT:// note", "KEYWORD:var"), go("// note\nvar"))
        assertEquals(listOf("BLOCK_COMMENT:/* a\nb */"), go("/* a\nb */"))
        // An unterminated block comment swallows the rest of the file rather than
        // colouring the file as code.
        assertEquals(listOf("BLOCK_COMMENT:/* a"), go("/* a"))
    }

    @Test
    fun readsNumbers() {
        assertEquals(listOf("NUMBER:0x1f"), go("0x1f"))
        assertEquals(listOf("NUMBER:1_000"), go("1_000"))
        assertEquals(listOf("NUMBER:1.5e-3"), go("1.5e-3"))
    }

    @Test
    fun matchesLongestOperator() {
        assertEquals(listOf("IDENTIFIER:a", "OPERATOR:<<=", "IDENTIFIER:b"), go("a <<= b"))
        assertEquals(listOf("IDENTIFIER:a", "OPERATOR::=", "IDENTIFIER:b"), go("a := b"))
        assertEquals(listOf("OPERATOR:<-", "IDENTIFIER:ch"), go("<-ch"))
        assertEquals(listOf("IDENTIFIER:xs", "LBRACKET:[", "NUMBER:0", "RBRACKET:]"), go("xs[0]"))
        assertEquals(listOf("IDENTIFIER:fmt", "DOT:.", "IDENTIFIER:Println"), go("fmt.Println"))
        assertEquals(listOf("IDENTIFIER:args", "OPERATOR:..."), go("args..."))
    }

    @Test
    fun goModUsesItsOwnKeywords() {
        assertEquals(
            listOf("KEYWORD:module", "IDENTIFIER:example", "DOT:.", "IDENTIFIER:com"),
            tokens(GoModLanguage, "module example.com"),
        )
        // "func" is an ordinary word in a module file.
        assertEquals(listOf("IDENTIFIER:func"), tokens(GoModLanguage, "func"))
    }
}
