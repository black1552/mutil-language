package io.github.black1552.lang.integration

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.psi.PsiFile
import com.redhat.devtools.lsp4ij.features.semanticTokens.DefaultSemanticTokensColorsProvider
import com.redhat.devtools.lsp4ij.features.semanticTokens.SemanticTokensHighlightingColors

/**
 * Paints semantic occurrences of functions and methods with the same colour as their
 * **declaration** in Go and PHP files.
 *
 * LSP4IJ's default semantic-token colours distinguish calls (`LSP_FUNCTION` / `LSP_METHOD`)
 * from declarations (`LSP_FUNCTION_DECLARATION` / `LSP_METHOD_DECLARATION`), which is why a
 * function could look different where it was declared and where it was called. The Go and PHP
 * language servers emit the semantic token type `function` / `method` for both, so mapping
 * both to the declaration key makes calls and definitions match while leaving every other
 * semantic token type untouched (types, variables, keywords, ...).
 *
 * Registered for the `gopls` and `php-language-server` servers through LSP4IJ's
 * `semanticTokensColorsProvider` extension point.
 */
class FunctionDeclarationColorsProvider : DefaultSemanticTokensColorsProvider() {

    override fun getTextAttributesKey(
        tokenType: String,
        tokenModifiers: List<String>,
        file: PsiFile,
    ): TextAttributesKey? = when (tokenType) {
        "function" -> SemanticTokensHighlightingColors.FUNCTION_DECLARATION
        "method" -> SemanticTokensHighlightingColors.METHOD_DECLARATION
        else -> super.getTextAttributesKey(tokenType, tokenModifiers, file)
    }
}
