package io.github.black1552.vue.semantic

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiModificationTracker
import io.github.black1552.vue.VueLexer
import io.github.black1552.vue.VueLanguage
import io.github.black1552.vue.VueTokenTypes

/**
 * 模板属性 / 插值中的“未在本 Vue 文件导入或声明”的简单引用检测。
 *
 * 例如：
 *
 *     <div :title="missingVar" @click="missingFn">{{ missingVar }}</div>
 *
 * 会在 `missingVar`、`missingFn` 下方给出警告，提示它们既没有在 `<script setup>` 中声明，
 * 也没有 import；而 `:title="ok"`、`@click="syncMemberPermissions"`、`{{ locales[language] }}`
 * 中已导入/声明的名称不会报错。
 *
 * 为避免误报，本检查采用保守策略：
 *  * 只检查 `<script setup>` 文件（Options API 的 `data()` 字段、`methods` 等无法静态确定）；
 *  * 如果 `defineProps<Props>()` 引用的是外部类型（而不是内联对象字面量），就跳过该文件的检查，
 *    因为无法静态列出全部 prop 名；
 *  * 属性值 / 插值只检查**纯标识符或成员路径**（如 `foo`、`foo.bar`、`foo.bar.baz`）；
 *    复杂表达式（三元、逻辑运算、函数调用、对象字面量、数组下标等）不在此检查范围内，
 *    由 Vue/TypeScript 语言服务负责；
 *  * `v-for`、`v-slot` / `#default` 引入的局部别名、`defineProps` 内联属性、`defineModel`
 *    赋值的变量、常见浏览器/Vue 全局对象都会被视为已解析。
 *
 * 这是一个补充性的轻量检查，不替代 Volar/TypeScript 的完整类型分析。
 */
class VueUnresolvedReferenceAnnotator : Annotator {

    internal data class Unresolved(val start: Int, val end: Int, val name: String)

    private fun unresolvedOf(file: PsiFile): List<Unresolved> =
        CachedValuesManager.getCachedValue(file) {
            CachedValueProvider.Result.create(
                if (file.language == VueLanguage) compute(file.text) else emptyList(),
                file,
                PsiModificationTracker.MODIFICATION_COUNT,
            )
        }

    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        if (element.firstChild != null) return
        val file = element.containingFile as? PsiFile ?: return
        if (file.language != VueLanguage) return
        val tokenType = element.node?.elementType
        val isExpressionLeaf = tokenType == VueTokenTypes.IDENTIFIER ||
            tokenType == VueTokenTypes.ATTRIBUTE_VALUE ||
            tokenType == VueTokenTypes.TEXT ||
            tokenType == VueTokenTypes.STRING
        if (!isExpressionLeaf) return
        val list = unresolvedOf(file)
        if (list.isEmpty()) return
        val range = element.textRange
        for (item in list) {
            if (item.start < range.startOffset || item.end > range.endOffset) continue
            holder.newAnnotation(
                HighlightSeverity.WARNING,
                "未在本 Vue 文件中导入或定义 '${item.name}'；请检查 import、声明或拼写。",
            ).range(TextRange(item.start, item.end)).create()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 计算未解析的简单引用
    // ---------------------------------------------------------------------------------------------

    private data class SimpleReference(val start: Int, val end: Int, val root: String, val rootStart: Int)

    internal fun compute(source: String): List<Unresolved> {
        // 只检查 <script setup>；Options API 的字段无法可靠静态枚举。
        if (!Regex("""(?is)<script\b[^>]*\bsetup\b[^>]*>""").containsMatchIn(source)) return emptyList()

        val scripts = Regex("""(?is)<script\b[^>]*>(.*?)</script\s*>""").findAll(source)
        val scriptTexts = scripts.map { it.groupValues[1] }.toList()
        val allScript = scriptTexts.joinToString("\n")

        // defineProps<外部类型>()（非内联对象字面量）或运行时对象写法时无法可靠列出 prop 名，
        // 跳过检查以避免误报。
        if (Regex("""\bdefineProps\s*<\s*(?!\{)""").containsMatchIn(allScript)) return emptyList()
        if (Regex("""\bdefineProps\s*\(\s*\{""").containsMatchIn(allScript)) return emptyList()

        val known = HashSet<String>()
        collectKnownNames(source, allScript, known)

        // 属性与插值表达式：用 Vue 词法分析器扫描，避免把 <script>/<style> 当成模板。
        val refs = ArrayList<SimpleReference>()
        val lexer = VueLexer()
        lexer.start(source)
        var currentAttribute: String? = null
        var pendingPrefix = ""
        var interpolationStart = -1
        var guard = 0
        val limit = source.length * 5 + 10000

        fun recordCandidate(expression: String, baseOffset: Int) {
            val trimmed = expression.trim()
            if (trimmed.isEmpty()) return
            // 仅接受纯标识符或成员路径：foo / foo.bar / foo.bar.baz。
            if (!Regex("""^[A-Za-z_$][\w$]*(?:\s*\??\.\s*[A-Za-z_$][\w$]*)*$""").matches(trimmed)) return
            val rootMatch = Regex("""^[A-Za-z_$][\w$]*""").find(trimmed) ?: return
            val root = rootMatch.value
            if (root in KEYWORDS || root in GLOBAL_NAMES || root in known) return
            val rootStart = baseOffset + expression.indexOf(trimmed) + rootMatch.range.first
            refs.add(SimpleReference(rootStart, rootStart + root.length, root, rootStart))
        }

        while (lexer.tokenType != null && guard++ < limit) {
            val tokenType = lexer.tokenType
            val start = lexer.tokenStart
            val end = lexer.tokenEnd
            val text = source.substring(start.coerceIn(0, source.length), end.coerceIn(0, source.length))

            if (tokenType == VueTokenTypes.PUNCTUATION) {
                // `:` / `@` / `#` 在词法分析器里是独立的标点；把它们拼回属性名，
                // 这样 :title、@click 才会被识别为绑定属性。
                if (text == ":" || text == "@" || text == "#") pendingPrefix = text
            } else if (tokenType == VueTokenTypes.ATTRIBUTE) {
                currentAttribute = pendingPrefix + text
                pendingPrefix = ""
            } else if (tokenType == VueTokenTypes.ATTRIBUTE_VALUE) {
                val attr = currentAttribute
                currentAttribute = null
                if (attr != null) {
                    val unquoted = text.trim().let { value ->
                        if (value.length >= 2 && (value.first() == '"' || value.first() == '\'') &&
                            value.last() == value.first()
                        ) value.substring(1, value.length - 1) else value
                    }
                    val quoteOffset = if (text.trimStart().firstOrNull() == '"' || text.trimStart().firstOrNull() == '\'') 1 else 0
                    val expressionBase = start + (text.length - text.trimStart().length) + quoteOffset
                    val isForOrSlot = attr.startsWith("v-for") || attr.startsWith("v-slot") || attr.startsWith("#")
                    if (!isForOrSlot && isBoundAttribute(attr)) {
                        recordCandidate(unquoted, expressionBase)
                    }
                }
            } else if (tokenType == VueTokenTypes.INTERPOLATION_OPEN) {
                interpolationStart = end
            } else if (tokenType == VueTokenTypes.INTERPOLATION_CLOSE) {
                if (interpolationStart >= 0) {
                    val expression = source.substring(interpolationStart, start.coerceAtLeast(interpolationStart))
                    recordCandidate(expression, interpolationStart)
                    interpolationStart = -1
                }
            } else if (tokenType == VueTokenTypes.TAG_NAME || tokenType == VueTokenTypes.TAG_DELIMITER ||
                tokenType == VueTokenTypes.TAG_NAME
            ) {
                currentAttribute = null
                pendingPrefix = ""
            }
            lexer.advance()
        }
        return refs.map { Unresolved(it.start, it.end, it.root) }.distinctBy { it.start }
    }

    private fun isBoundAttribute(attribute: String): Boolean {
        if (attribute.isEmpty()) return false
        if (attribute.startsWith(":") || attribute.startsWith("@")) return true
        if (attribute.startsWith("v-bind") || attribute.startsWith("v-on")) return true
        return attribute in setOf(
            "v-if", "v-else-if", "v-show", "v-model", "v-html", "v-text", "v-memo",
        ) || attribute.startsWith("v-model:")
    }

    private fun collectKnownNames(source: String, script: String, known: MutableSet<String>) {
        // 1) import：默认导入、命名导入/别名、命名空间导入。
        for (match in Regex("""\bimport\s+(?!type\b)([\s\S]*?)\s+from\s*['"][^'"]+['"]""").findAll(script)) {
            val clause = match.groupValues[1]
            val brace = Regex("""\{([\s\S]*?)\}""").find(clause)
            if (brace != null) {
                for (item in brace.groupValues[1].split(',')) {
                    val cleaned = item.trim().removePrefix("type ").trim()
                    val alias = cleaned.split(Regex("\\s+as\\s+")).lastOrNull()?.trim() ?: continue
                    val name = Regex("""^[A-Za-z_$][\w$]*""").find(alias)?.value
                    if (name != null) known.add(name)
                }
            }
            val left = if (brace != null) clause.substring(0, brace.range.first) else clause
            Regex("""\*\s+as\s+([A-Za-z_$][\w$]*)""").find(left)?.let { known.add(it.groupValues[1]) }
            Regex("""^\s*([A-Za-z_$][\w$]*)""").find(left)?.let { known.add(it.groupValues[1]) }
        }

        // 2) 顶层（及嵌套，保守过度近似）const/let/var/function/class 声明。
        Regex("""\b(?:const|let|var)\s+([A-Za-z_$][\w$]*)""").findAll(script).forEach { known.add(it.groupValues[1]) }
        Regex("""\b(?:async\s+)?function\s+([A-Za-z_$][\w$]*)""").findAll(script).forEach { known.add(it.groupValues[1]) }
        Regex("""\bclass\s+([A-Za-z_$][\w$]*)""").findAll(script).forEach { known.add(it.groupValues[1]) }

        // 3) 解构声明：const { a, b: c } = ...；const [a, b] = ...
        Regex("""\b(?:const|let|var)\s*\{([^}]*)\}\s*=""").findAll(script).forEach { match ->
            for (item in match.groupValues[1].split(',')) {
                val cleaned = item.trim().removePrefix("...").trim()
                val alias = cleaned.split(':').lastOrNull()?.trim() ?: cleaned
                Regex("""^[A-Za-z_$][\w$]*""").find(alias)?.let { known.add(it.value) }
            }
        }
        Regex("""\b(?:const|let|var)\s*\[([^\]]*)\]\s*=""").findAll(script).forEach { match ->
            for (item in match.groupValues[1].split(',')) {
                Regex("""[A-Za-z_$][\w$]*""").findAll(item).forEach { known.add(it.value) }
            }
        }

        // 4) defineProps<{ ... }>() / withDefaults(defineProps<{ ... }>(), ...) 的内联属性名。
        Regex("""\bdefineProps\s*<""").findAll(script).forEach { match ->
            val typeStart = match.range.last + 1
            val typeText = readBalanced(script, typeStart, '<', '>') ?: return@forEach
            for (prop in Regex("""(?:^|[;,\n{])\s*([A-Za-z_$][\w$]*)\s*\??\s*:""").findAll(typeText)) {
                known.add(prop.groupValues[1])
            }
        }
        // defineProps(['foo', 'bar']) 运行时报错写法。
        Regex("""\bdefineProps\s*\(\s*\[([^\]]*)\]""").findAll(script).forEach { match ->
            Regex("""['"]([A-Za-z_$][\w$]*)['"]""").findAll(match.groupValues[1]).forEach { known.add(it.groupValues[1]) }
        }

        // 5) v-for / v-slot / #default 引入的局部别名（按整个文件保守近似）。
        for (match in Regex("""\bv-for\s*=\s*["']([^"']*)["']""").findAll(source)) {
            val raw = match.groupValues[1]
            val inMatch = Regex("""\s+in\s+""").find(raw)
            val left = if (inMatch != null) raw.substring(0, inMatch.range.first) else raw
            Regex("""[A-Za-z_$][\w$]*""").findAll(left).forEach { known.add(it.value) }
        }
        for (match in Regex("""(?:\bv-slot(?::[^=\s]+)?|#[\w\-.:\[\]]+)\s*=\s*["']([^"']*)["']""").findAll(source)) {
            Regex("""[A-Za-z_$][\w$]*""").findAll(match.groupValues[1]).forEach { known.add(it.value) }
        }
    }

    /** 从 `start`（指向左括号之后的第一个字符）读取平衡的 `<...>`，返回内部文本。 */
    private fun readBalanced(text: String, start: Int, open: Char, close: Char): String? {
        if (start < 0 || start > text.length) return null
        var depth = 1
        var i = start
        while (i < text.length) {
            when (text[i]) {
                open -> depth++
                close -> {
                    depth--
                    if (depth == 0) return text.substring(start, i)
                }
            }
            i++
        }
        return null
    }

    private companion object {
        /** JavaScript/TypeScript 关键字与字面量：不作为“引用”检查。 */
        val KEYWORDS: Set<String> = buildSet {
            addAll(
                listOf(
                    "as", "async", "await", "break", "case", "catch", "class", "const", "continue",
                    "debugger", "default", "delete", "do", "else", "export", "extends", "finally", "for",
                    "from", "function", "get", "if", "import", "in", "instanceof", "let", "new", "of",
                    "return", "set", "static", "super", "switch", "this", "throw", "try", "typeof", "var",
                    "void", "while", "with", "yield", "true", "false", "null", "undefined", "NaN",
                    "Infinity", "declare", "enum", "implements", "interface", "keyof", "namespace",
                    "private", "protected", "public", "readonly", "type", "abstract", "satisfies",
                    "infer", "asserts", "override", "using",
                ),
            )
        }

        /** 浏览器、JavaScript 与 Vue 运行时提供的全局名称；模板中可以直接使用。 */
        val GLOBAL_NAMES: Set<String> = setOf(
            "Math", "Date", "JSON", "Object", "Array", "String", "Number", "Boolean", "Symbol",
            "BigInt", "RegExp", "Error", "Promise", "Map", "Set", "WeakMap", "WeakSet", "Intl",
            "console", "window", "document", "navigator", "location", "history", "localStorage",
            "sessionStorage", "parseInt", "parseFloat", "isNaN", "isFinite", "encodeURI", "decodeURI",
            "encodeURIComponent", "decodeURIComponent", "setTimeout", "setInterval", "clearTimeout",
            "clearInterval", "requestAnimationFrame", "cancelAnimationFrame", "CSS", "structuredClone",
            "URL", "URLSearchParams", "FormData", "Headers", "Request", "Response", "fetch", "crypto",
            "\$event", "\$slots", "\$attrs", "\$props", "\$emit", "\$refs", "\$el", "\$forceUpdate",
            "\$nextTick", "\$watch", "\$t", "\$tc", "\$te", "\$d", "\$n", "\$i18n", "\$route", "\$router",
            "\$store", "\$message", "\$msgbox", "\$alert", "\$confirm", "\$prompt", "\$notify", "\$loading",
            "\$modal", "\$dialog", "\$toast",
        )
    }
}
