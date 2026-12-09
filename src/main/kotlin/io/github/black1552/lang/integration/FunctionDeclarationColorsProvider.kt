package io.github.black1552.lang.integration

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.psi.PsiFile
import com.redhat.devtools.lsp4ij.features.semanticTokens.DefaultSemanticTokensColorsProvider
import com.redhat.devtools.lsp4ij.features.semanticTokens.SemanticTokensHighlightingColors
import io.github.black1552.golang.highlight.GoColors
import io.github.black1552.golang.lang.GoLanguage
import io.github.black1552.php.PhpColors
import io.github.black1552.php.PhpLanguage

/**
 * Unifies the colours of Go/PHP semantic tokens.
 *
 * Two sources of colouring overlap in these files: the plugin's own syntax highlighter and
 * the language server's semantic tokens (applied by LSP4IJ). LSP4IJ paints semantic
 * `keyword` tokens with its own `LSP_KEYWORD` colour, which is a different theme entry from
 * the syntax highlighter's keyword colour - so keywords such as `func`/`function` could
 * appear in a different colour than the other keywords (and function calls looked different
 * from their declarations).
 *
 * This provider, registered for the `gopls` and `php-language-server` servers:
 *
 *  - maps semantic `keyword` / `modifier` tokens to the language's normal keyword colour
 *    (the same [TextAttributesKey] the syntax highlighter uses for `func`/`function`), so
 *    every keyword uses the current "func keyword" colour from the active colour scheme;
 *  - maps semantic `function` / `method` tokens to the declaration colour, so calls and
 *    definitions match;
 *  - leaves every other token type (types, variables, strings, ...) to LSP4IJ's defaults.
 */
class FunctionDeclarationColorsProvider : DefaultSemanticTokensColorsProvider() {

    override fun getTextAttributesKey(
        tokenType: String,
        tokenModifiers: List<String>,
        file: PsiFile,
    ): TextAttributesKey? = when (tokenType) {
        "function" -> SemanticTokensHighlightingColors.FUNCTION_DECLARATION
        "method" -> SemanticTokensHighlightingColors.METHOD_DECLARATION
        "keyword", "modifier" -> keywordColorOf(file)
        else -> super.getTextAttributesKey(tokenType, tokenModifiers, file)
    }

    /**
     * The syntax highlighter's keyword key for the file's language - exactly the key that
     * colours `func` (Go) / `function` (PHP), resolved through the user's active colour
     * scheme, so "all keywords = func colour" follows the theme automatically.
     */
    private fun keywordColorOf(file: PsiFile): TextAttributesKey? = when (file.language) {
        GoLanguage -> GoColors.KEYWORD
        PhpLanguage -> PhpColors.KEYWORD
        else -> null
    }
}
