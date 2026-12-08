package io.github.black1552.format

import org.junit.Assert.assertEquals
import org.junit.Test

class BraceIndentFormatterTest {

    @Test
    fun `indents nested blocks with four spaces`() {
        val input = "func main() {\nif x {\nreturn\n}\n}\n"
        val expected = "func main() {\n    if x {\n        return\n    }\n}\n"
        assertEquals(expected, BraceIndentFormatter.reindent(input, "    ", setOf("//")))
    }

    @Test
    fun `removes wrong indentation and keeps blank lines empty`() {
        val input = "a {\n            b {\n  c\n\n  }\n}\n"
        val expected = "a {\n    b {\n        c\n\n    }\n}\n"
        assertEquals(expected, BraceIndentFormatter.reindent(input, "    ", setOf("//")))
    }

    @Test
    fun `braces in strings and comments are not counted`() {
        val input = "a {\n// }\nprintln(\"{\")\nb\n}\n"
        val expected = "a {\n    // }\n    println(\"{\")\n    b\n}\n"
        assertEquals(expected, BraceIndentFormatter.reindent(input, "    ", setOf("//")))
    }

    @Test
    fun `php hash comments are ignored`() {
        val input = "if (\$a) {\n# }\necho 1;\n}\n"
        val expected = "if (\$a) {\n    # }\n    echo 1;\n}\n"
        assertEquals(expected, BraceIndentFormatter.reindent(input, "    ", setOf("//", "#")))
    }

    @Test
    fun `go raw string lines are preserved`() {
        val input = "func f() {\n`line one\n  line two`\n}\n"
        val expected = "func f() {\n    `line one\n  line two`\n}\n"
        assertEquals(expected, BraceIndentFormatter.reindent(input, "    ", setOf("//"), '`'))
    }
}
