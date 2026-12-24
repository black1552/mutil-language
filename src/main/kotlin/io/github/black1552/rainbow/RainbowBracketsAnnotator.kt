package io.github.black1552.rainbow

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import java.awt.Color
import java.awt.Font

/**
 * 插件**内置**的彩虹括号着色：无需安装 Rainbow Brackets Lite，也无需任何额外配置。
 *
 * 支持的全部语言都适用：
 *  - 插件自带的 Go、`go.mod`、`go.work`、PHP、Python、Lua、Vue（含模板 `{{ ... }}`）；
 *  - IDE 的 JavaScript / TypeScript 语言（`.js`、`.jsx`、`.ts`、`.tsx`）。
 *
 * 实现方式：用当前文件语言的词法分析器把文件扫描一遍，只统计 `()`、`[]`、`{}`（以及 Vue 的
 * `{{ }}`）这些**独立括号 token**，按嵌套深度把同一对括号分配成同一种颜色、每深入一层换下一种
 * 颜色。字符串和注释里的括号属于更长的 token（如 `"("`、`// (`），不会参与配对，因此不会被误着色。
 * 结果按文件缓存（PSI 变化时自动失效）；注解器只处理括号叶子节点，不会反复扫描整个文件。
 *
 * 使用 `enforcedTextAttributes`：即使语言服务器（gopls、Intelephense、basedpyright、LuaLS、Volar、
 * tsserver）为括号提供了语义高亮颜色，彩虹色也会覆盖它，保证效果可见。
 */
class RainbowBracketsAnnotator : Annotator {

    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        // 只处理括号叶子节点：注释、字符串、复合节点直接跳过。
        if (element.firstChild != null) return
        val text = element.text
        if (text !in BRACKET_TEXTS) return
        val file = element.containingFile ?: return
        val depths = depthMap(file)
        val depth = depths[element.textRange.startOffset] ?: return
        val attributes = attributesFor(depth)
        holder.newSilentAnnotation(HighlightSeverity.INFORMATION)
            .range(element.textRange)
            .enforcedTextAttributes(attributes)
            .create()
    }

    /** 每个文件只扫描一次；缓存随 PSI 修改自动失效。 */
    private fun depthMap(file: PsiFile): Map<Int, Int> =
        CachedValuesManager.getCachedValue(file) {
            CachedValueProvider.Result.create(computeDepthMap(file), file)
        }

    /**
     * 用当前语言的词法分析器扫描文本，返回“括号起始偏移 → 颜色索引（嵌套深度 % 调色板大小）”。
     * 只有成对匹配的括号才会出现在结果里；无法配对的孤立括号保持原色。
     */
    private fun computeDepthMap(file: PsiFile): Map<Int, Int> {
        val project = file.project
        val highlighter = try {
            SyntaxHighlighterFactory.getSyntaxHighlighter(file.language, project, file.virtualFile)
        } catch (_: Throwable) {
            return emptyMap()
        }
        val lexer = highlighter.highlightingLexer
        val text = file.text
        lexer.start(text)
        val result = HashMap<Int, Int>()
        // 栈中每个元素：期望的闭括号文本 + 该对括号的颜色索引（即开括号所在深度）。
        val stack = ArrayList<Pair<String, Int>>()
        var guard = 0
        val limit = text.length * 4 + 1000
        while (lexer.tokenType != null && guard++ < limit) {
            val start = lexer.tokenStart
            val end = lexer.tokenEnd
            if (end > start && end <= text.length) {
                val token = text.substring(start, end)
                when (token) {
                    "(", "[", "{" -> {
                        val depth = stack.size
                        stack.add(closeOf(token) to depth)
                        result[start] = depth
                    }
                    "{{" -> {
                        val depth = stack.size
                        stack.add("}}" to depth)
                        result[start] = depth
                    }
                    ")", "]", "}", "}}" -> {
                        // 只接受栈顶匹配的闭括号；不匹配的（例如 JS 模板字符串里的 }）保持原样。
                        if (stack.isNotEmpty() && stack.last().first == token) {
                            val pair = stack.removeAt(stack.size - 1)
                            result[start] = pair.second
                        }
                    }
                }
            }
            if (lexer.tokenType == null) break
            lexer.advance()
        }
        return result
    }

    private fun closeOf(open: String): String = when (open) {
        "(" -> ")"
        "[" -> "]"
        else -> "}"
    }

    /** 按当前编辑器深浅主题取一组对比度足够的彩虹色（7 色循环）。 */
    private fun attributesFor(depth: Int): TextAttributes {
        val dark = EditorColorsManager.getInstance().isDarkEditor
        val palette = if (dark) DARK_PALETTE else LIGHT_PALETTE
        return TextAttributes(palette[depth % palette.size], null, null, null, Font.PLAIN)
    }

    private companion object {
        val BRACKET_TEXTS: Set<String> = setOf("(", ")", "[", "]", "{", "}", "{{", "}}")

        /** 浅色主题：偏深、在白底上清晰。 */
        val LIGHT_PALETTE: List<Color> = listOf(
            Color(0xC0392B), // 红
            Color(0xB9770E), // 橙黄
            Color(0x2E8B57), // 绿
            Color(0x2563A8), // 蓝
            Color(0x7B3FB5), // 紫
            Color(0x0E8C8C), // 青
            Color(0xB0307A), // 品红
        )

        /** 深色主题：与 Rainbow Brackets 常见配色接近的亮色。 */
        val DARK_PALETTE: List<Color> = listOf(
            Color(0xE06C75), // 红
            Color(0xD19A66), // 橙
            Color(0x98C379), // 绿
            Color(0x61AFEF), // 蓝
            Color(0xC678DD), // 紫
            Color(0x56B6C2), // 青
            Color(0xE5C07B), // 黄
        )
    }
}
