package io.github.black1552.golang.lexer

import com.intellij.psi.TokenType
import io.github.black1552.golang.lang.GoLanguage
import io.github.black1552.golang.lang.GoModLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 词法分析器是纯文本输入、token 输出，因此无需 IDE 测试夹具即可测试。
 * 字面量由字符码拼接而成，以避免测试源码中出现转义序列。
 */
class GoLexerTest {

    private val quote = 34.toChar()
    private val backtick = 96.toChar()
    private val singleQuote = 39.toChar()

    /** 去掉空白后的 token，以 "TYPE:text" 对的形式表示。 */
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
        // 未闭合的块注释会吞掉文件剩余部分，而不是把文件
        // 当成代码着色。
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
        // 在模块文件中，"func" 只是一个普通单词。
        assertEquals(listOf("IDENTIFIER:func"), tokens(GoModLanguage, "func"))
    }
}
