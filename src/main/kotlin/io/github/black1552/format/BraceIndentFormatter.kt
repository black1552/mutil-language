package io.github.black1552.format

/**
 * Go 和 PHP 格式化器共用的、可识别花括号的重新缩进。
 *
 * 本插件未内置由完整解析器驱动的格式化模型，因此对于没有原生格式化器的语言，
 * "Reformat Code" 由这个确定性的按行缩进器完成：它保留换行和行首空白之后的所有内容不变，
 * 仅根据花括号嵌套、使用该语言的 Code Style 缩进选项（制表符/空格、缩进大小）重新计算缩进。
 * 它有意不触碰对应语言的字符串、注释或原始字面量，因此可安全用于真实代码。
 */
object BraceIndentFormatter {

    /**
     * @param unit 一个缩进单位：`"\t"` 或 `" ".repeat(INDENT_SIZE)`
     * @param lineCommentPrefixes 行注释的起始前缀（`//`、`#` 等）。单字符前缀和
     *   双字符前缀均支持。
     * @param rawStringDelimiter 多行原始字符串字面量的分隔符（Go 的反引号）；
     *   两个分隔符之间的行保持原样。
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

            // 以右花括号开头的行属于外层缩进层级。
            var leadingClosers = 0
            var scan = 0
            while (scan < content.length && content[scan] == '}') {
                leadingClosers++
                scan++
            }
            val lineDepth = (depth - leadingClosers).coerceAtLeast(0)
            result.add(unit.repeat(lineDepth) + content)

            // 扫描该行更新嵌套深度，跳过字符串和注释。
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
            // 在 PHP 中，'#' 位于属性（#[Attr]）开头时不是注释起始符。
            if (prefix == "#" && line.getOrNull(index + 1) == '[') continue
            if (line.startsWith(prefix, index)) return true
        }
        return line.startsWith("//", index)
    }

    /** 返回结束引号之后的下标（或行尾下标）。 */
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
