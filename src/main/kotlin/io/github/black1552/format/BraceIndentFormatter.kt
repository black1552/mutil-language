package io.github.black1552.format

/**
 * Brace-aware re-indentation shared by the Go and PHP formatters.
 *
 * The plugin does not ship a full parser-backed formatting model, so "Reformat Code" for a
 * language without a native formatter is served by this deterministic line indenter: it keeps
 * line breaks and everything after the leading whitespace untouched and only recalculates the
 * indentation from brace nesting, using the language's Code Style indent options (tabs/spaces,
 * indent size). It deliberately does not touch strings, comments or raw literals of the
 * respective language, so it is safe to run on real code.
 */
object BraceIndentFormatter {

    /**
     * @param unit one indentation unit: `"\t"` or `" ".repeat(INDENT_SIZE)`
     * @param lineCommentPrefixes prefixes that start a line comment (`//`, `#`, ...). Single
     *   characters and two-character prefixes are both supported.
     * @param rawStringDelimiter delimiter of multi-line raw string literals (Go backtick); lines
     *   between two delimiters are left exactly as they are.
     */
    fun reindent(
        text: String,
        unit: String,
        lineCommentPrefixes: Set<String> = setOf("//"),
        rawStringDelimiter: Char? = null,
    ): String {
        if (text.isEmpty()) return text
        val lines = text.split('\n')
        val result = ArrayList<String>(lines.size)
        var depth = 0
        var inBlockComment = false
        var inRawString = false

        for (line in lines) {
            if (inRawString) {
                result.add(line)
                if (rawStringDelimiter != null && line.count { it == rawStringDelimiter } % 2 == 1) {
                    inRawString = false
                }
                continue
            }

            val trimmedEnd = line.trimEnd()
            val content = trimmedEnd.trimStart()
            if (content.isEmpty()) {
                result.add("")
                continue
            }

            // A line that starts with closing braces belongs to the outer level.
            var leadingClosers = 0
            var scan = 0
            while (scan < content.length && content[scan] == '}') {
                leadingClosers++
                scan++
            }
            val lineDepth = (depth - leadingClosers).coerceAtLeast(0)
            result.add(unit.repeat(lineDepth) + content)

            // Update the depth by scanning the line, skipping strings and comments.
            var i = 0
            while (i < content.length) {
                val c = content[i]
                val next = content.getOrNull(i + 1)

                if (inBlockComment) {
                    if (c == '*' && next == '/') {
                        inBlockComment = false
                        i += 2
                    } else {
                        i++
                    }
                    continue
                }
                if (rawStringDelimiter != null && c == rawStringDelimiter) {
                    inRawString = true
                    i++
                    continue
                }
                if (c == '/' && next == '*') {
                    inBlockComment = true
                    i += 2
                    continue
                }
                if (isLineCommentStart(content, i, lineCommentPrefixes)) {
                    break
                }
                if (c == '"' || c == '\'') {
                    i = skipQuoted(content, i, c)
                    continue
                }
                when (c) {
                    '{' -> depth++
                    '}' -> depth = (depth - 1).coerceAtLeast(0)
                }
                i++
            }
        }
        return result.joinToString("\n")
    }

    private fun isLineCommentStart(line: String, index: Int, prefixes: Set<String>): Boolean {
        for (prefix in prefixes) {
            if (prefix.isEmpty()) continue
            // '#' is not a comment start in PHP when it begins an attribute (#[Attr]).
            if (prefix == "#" && line.getOrNull(index + 1) == '[') continue
            if (line.startsWith(prefix, index)) return true
        }
        return line.startsWith("//", index)
    }

    /** Returns the index just after the closing quote (or the end of the line). */
    private fun skipQuoted(line: String, start: Int, quote: Char): Int {
        var i = start + 1
        while (i < line.length) {
            val c = line[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == quote) return i + 1
            i++
        }
        return line.length
    }
}
