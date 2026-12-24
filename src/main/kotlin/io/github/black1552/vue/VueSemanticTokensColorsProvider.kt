package io.github.black1552.vue

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.psi.PsiFile
import com.redhat.devtools.lsp4ij.features.semanticTokens.DefaultSemanticTokensColorsProvider

/**
 * Vue 语义 token 的配色。
 *
 * Volar 3.4.1 的语义 token 能识别出：
 *
 *  * `component`：模板里解析到的组件标签（如 `<ElConfigProvider>`、`<RouterView>`、导入的
 *    `.vue` 组件），会被染成与原生 HTML 标签不同的青绿色；导入语句里的组件名也使用同一个键；
 *  * `function` / `method`：函数与方法，使用主题的函数蓝；
 *  * `variable`：变量与常量（包括 `const` 声明以及模板 `:locale="locales[language]"` 里的
 *    `locales`、`language`），使用主题的常量紫（斜体）；
 *  * `property`：对象属性，使用属性紫；
 *  * `type` / `class` / `interface` / `enum` / `typeParameter` / `namespace`：类型名，使用类型青绿；
 *  * `enumMember`：枚举成员。
 *
 * 这些键定义在 [VueColors] 中，并被导入名注解器复用，因此“导入的函数 / 变量 / 常量”
 * 与“使用处、声明处”会得到相同颜色。未列出的 token 类型交给 LSP4IJ 默认实现。
 */
class VueSemanticTokensColorsProvider : DefaultSemanticTokensColorsProvider() {

    override fun getTextAttributesKey(
        tokenType: String,
        tokenModifiers: List<String>,
        file: PsiFile,
    ): TextAttributesKey? = when (tokenType) {
        "component" -> VueColors.COMPONENT
        "function" -> VueColors.FUNCTION
        "method" -> VueColors.METHOD
        "variable" -> VueColors.VARIABLE
        "parameter" -> VueColors.PARAMETER
        "property" -> VueColors.PROPERTY
        "class", "interface", "enum", "type", "typeParameter", "namespace" -> VueColors.TYPE
        "enumMember" -> VueColors.ENUM_MEMBER
        else -> super.getTextAttributesKey(tokenType, tokenModifiers, file)
    }
}
