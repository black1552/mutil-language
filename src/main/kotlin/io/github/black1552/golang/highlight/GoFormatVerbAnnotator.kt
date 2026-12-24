package io.github.black1552.golang.highlight

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.TokenType
import com.intellij.psi.util.PsiTreeUtil
import io.github.black1552.golang.lang.GoLanguage

/**
 * 高亮传给 `fmt`/`log` 风格格式化函数（`fmt.Printf`、`fmt.Sprintf`、`fmt.Errorf`、`log.Printf`、
 * `log.Fatalf`、`t.Errorf`、`logger.Infof` 等）的格式字符串中的 `%s`、`%d`、`%v` ... 格式化动词，
 * 使用与关键字相同的颜色。
 *
 * Go 词法分析器没有调用上下文，因此这里通过注解器实现：对每个字符串字面量，
 * 向前回溯到所在调用的左括号，若被调用者标识符以 `f` 结尾
 * （Go 对格式化函数的命名惯例），就认为它是格式字符串。
 */
class GoFormatVerbAnnotator : Annotator {

    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        val tokenType = element.node?.elementType ?: return
        val tokens = GoLanguage.tokens
        if (tokenType != tokens.STRING && tokenType != tokens.RAW_STRING) return
        val text = element.text
        if (!text.contains('%')) return
        if (!isFormatArgument(element)) return
        val baseOffset = element.textRange.startOffset
        // “强制”属性优先于语言服务器的语义 token：gopls 会用其自己的字符串颜色
        // 绘制整个字符串字面量，否则会遮盖掉这些格式化动词。
        val attributes = EditorColorsManager.getInstance().globalScheme.getAttributes(GoColors.FORMAT_VERB)
        highlight(holder, text, baseOffset, VERB_REGEX, attributes)
        // 解释型字符串中的转义序列（\n、\t、\"、\\、\x41、\u4e2d 等）使用同一种
        // 颜色；原始字符串（反引号）不处理转义，因此其中只有 % 格式化动词适用。
        if (tokenType == tokens.STRING) {
            highlight(holder, text, baseOffset, ESCAPE_REGEX, attributes)
        }
    }

    private fun highlight(
        holder: AnnotationHolder,
        text: String,
        baseOffset: Int,
        regex: Regex,
        attributes: com.intellij.openapi.editor.markup.TextAttributes?,
    ) {
        for (match in regex.findAll(text)) {
            val builder = holder.newSilentAnnotation(HighlightSeverity.INFORMATION)
                .range(TextRange(baseOffset + match.range.first, baseOffset + match.range.last + 1))
            if (attributes != null) builder.enforcedTextAttributes(attributes) else builder.textAttributes(GoColors.FORMAT_VERB)
            builder.create()
        }
    }

    /**
     * 当字符串字面量是某个调用的参数，且其被调用者名称以 `f` 结尾
     * （Printf/Sprintf/Errorf/Logf/Fatalf/Infof/...）时返回 true。沿参数列表向前回溯，
     * 并跳过前面参数中嵌套的括号。
     */
    private fun isFormatArgument(element: PsiElement): Boolean {
        val tokens = GoLanguage.tokens
        var previous = previousMeaningful(element)
        var depth = 0
        var steps = 0
        while (previous != null && steps < 250) {
            val tokenType = previous.node?.elementType
            when (tokenType) {
                tokens.RPAREN, tokens.RBRACKET, tokens.RBRACE -> depth++
                tokens.LBRACKET, tokens.LBRACE -> depth--
                tokens.LPAREN -> {
                    if (depth == 0) {
                        val callee = previousMeaningful(previous)
                        return callee != null &&
                            callee.node?.elementType == tokens.IDENTIFIER &&
                            callee.text.endsWith("f", ignoreCase = false)
                    }
                    depth--
                }
            }
            previous = previousMeaningful(previous)
            steps++
        }
        return false
    }

    private fun previousMeaningful(element: PsiElement): PsiElement? {
        var previous = PsiTreeUtil.prevLeaf(element, true)
        while (previous != null && isIgnorable(previous)) {
            previous = PsiTreeUtil.prevLeaf(previous, true)
        }
        return previous
    }

    private fun isIgnorable(element: PsiElement): Boolean {
        val tokenType = element.node?.elementType ?: return true
        if (tokenType == TokenType.WHITE_SPACE) return true
        return GoLanguage.tokens.COMMENTS.contains(tokenType)
    }

    private companion object {
        /**
         * Go 格式化动词：可选的参数索引、标志、宽度/精度以及动词字母本身
         * （`%%` 也会作为动词匹配，从而让转义的百分号保持着色）。
         */
        val VERB_REGEX = Regex("""%(?:\[\d+])?[-+# 0]*(?:\d+|\*)?(?:\.(?:\d+|\*))?[a-zA-Z%]""")
        /** 解释型字符串字面量中合法的 Go 转义序列：\n、\t、\"、\\、\x41 等。 */
        val ESCAPE_REGEX = Regex("""\\(?:[abfnrtv\\'"]|x[0-9a-fA-F]{2}|u[0-9a-fA-F]{4}|U[0-9a-fA-F]{8}|[0-7]{3})""")
    }
}
