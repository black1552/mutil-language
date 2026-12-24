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
 * 统一 Go/PHP 语义 token 的颜色。
 *
 * 这些文件中存在两种重叠的着色来源：插件自身的语法高亮器和语言服务器的语义 token
 * （由 LSP4IJ 应用）。LSP4IJ 会用自带的 `LSP_KEYWORD` 颜色绘制语义 `keyword` token，
 * 那是与语法高亮器的关键字颜色不同的主题条目——因此 `func`/`function` 等关键字
 * 可能与其他关键字颜色不一致（函数调用看起来也与声明不同）。
 *
 * 本提供器注册给 `gopls` 和 `php-language-server` 服务器：
 *
 *  - 将语义 `keyword` / `modifier` token 映射到该语言常规的关键字颜色
 *    （与语法高亮器为 `func`/`function` 使用的同一个 [TextAttributesKey]），
 *    使所有关键字都采用当前配色方案中的 "func keyword" 颜色；
 *  - 将语义 `function` / `method` token 映射到声明颜色，使调用与定义一致；
 *  - 其余所有 token 类型（类型、变量、字符串等）沿用 LSP4IJ 的默认值。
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
     * 返回该文件语言对应的语法高亮器关键字键——正是为 `func`（Go）/ `function`（PHP）
     * 着色的那个键，经由用户当前配色方案解析，因此 "所有关键字 = func 颜色" 会自动跟随主题。
     */
    private fun keywordColorOf(file: PsiFile): TextAttributesKey? = when (file.language) {
        GoLanguage -> GoColors.KEYWORD
        PhpLanguage -> PhpColors.KEYWORD
        else -> null
    }
}
