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
 * Highlights the `%s`, `%d`, `%v`, ... verbs inside format strings passed to the `fmt`/`log`
 * style formatting functions (`fmt.Printf`, `fmt.Sprintf`, `fmt.Errorf`, `log.Printf`,
 * `log.Fatalf`, `t.Errorf`, `logger.Infof`, ...), using the same color as keywords.
 *
 * The Go lexer has no call context, so this is done as an annotator: for every string literal we
 * walk backwards to the opening parenthesis of the enclosing call and accept it when the callee
 * identifier ends with `f` (the Go convention for formatting functions).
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
        // "Enforced" attributes win over the language server's semantic tokens: gopls paints the
        // whole string literal with its own string colour, which would otherwise hide the verbs.
        val attributes = EditorColorsManager.getInstance().globalScheme.getAttributes(GoColors.FORMAT_VERB)
        highlight(holder, text, baseOffset, VERB_REGEX, attributes)
        // Escape sequences (\n, \t, \", \\, \x41, \u4e2d, ...) in interpreted strings get the
        // same colour; raw strings (backticks) do not process escapes, so only % verbs apply there.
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
     * Returns true when the string literal is an argument of a call whose callee name ends with
     * `f` (Printf/Sprintf/Errorf/Logf/Fatalf/Infof/...). Walks back over the argument list; nested
     * brackets of the preceding arguments are skipped.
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
         * A Go formatting verb: optional argument index, flags, width/precision and the verb
         * letter itself (`%%` is matched as a verb too, keeping escaped percent signs colored).
         */
        val VERB_REGEX = Regex("""%(?:\[\d+])?[-+# 0]*(?:\d+|\*)?(?:\.(?:\d+|\*))?[a-zA-Z%]""")
        /** Go escape sequences valid in interpreted string literals: \n, \t, \", \\, \x41, ... */
        val ESCAPE_REGEX = Regex("""\\(?:[abfnrtv\\'"]|x[0-9a-fA-F]{2}|u[0-9a-fA-F]{4}|U[0-9a-fA-F]{8}|[0-7]{3})""")
    }
}
