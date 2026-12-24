package io.github.black1552.vue.semantic

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiModificationTracker
import io.github.black1552.vue.VueColors
import io.github.black1552.vue.VueLanguage
import java.util.regex.Pattern

/** 一个导入标识符的颜色绑定：`end` 是结束偏移，`key` 是对应的颜色键。 */
internal data class VueImportBinding(val end: Int, val key: TextAttributesKey)

/**
 * Vue `<script>` 中导入名的语义配色。
 *
 * Volar / TypeScript 的语义 token 会为“使用位置”的标识符着色，但 **import 声明本身**不在
 * TypeScript 的语义分类范围内，所以 `import { useUserStore } from './store/modules/user'`
 * 这样的名字默认会保持普通标识符颜色。WebStorm 会解析导入目标，并按照目标声明的种类着色。
 *
 * 本注解器做同样的事：
 *
 *  * 解析 `<script>` / `<script setup>` 中所有 `import` 语句（默认导入、命名导入、别名、命名空间、
 *    `import type`）；
 *  * 对相对路径导入（含 `@/`、`~/` 别名，`tsconfig` 中常见的 `@/` 指向 `src/`）真正读取目标文件，
 *    判断它是函数 / 变量常量 / 组件 / 类 / 类型；对 `export * from`、`export { ... } from`
 *    等再导出会继续追踪（最多 [MAX_REEXPORT_DEPTH] 层）；
 *  * 对无法解析的第三方包按名称做保守推断：`useXxx`/`onXxx`/`createXxx` 等为函数，
 *    首字母大写为组件，其余为变量/常量；
 *  * 使用与 [VueSemanticTokensColorsProvider] **完全相同**的颜色键（[VueColors.FUNCTION]、
 *    [VueColors.VARIABLE]、[VueColors.COMPONENT] 等），从而保证：
 *
 *      - 导入的函数 = 函数声明/调用 = 模板属性里的函数（蓝色）；
 *      - 导入的变量/常量 = 变量声明 = 模板属性里的变量（紫色斜体）；
 *      - 导入的组件 = 模板中的组件标签（青绿色）。
 *
 * 结果按文件缓存，并由 [PsiModificationTracker] 失效；目标模块的声明发生改变后回到本文件即可
 * 自动刷新。注解是静默的（不产生检查提示或弹窗），只负责着色。
 */
class VueImportColorAnnotator : Annotator {

    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        // 只处理叶子标识符，避免对整棵树重复扫描。
        if (element.firstChild != null) return
        val file = element.containingFile as? PsiFile ?: return
        if (file.language != VueLanguage) return
        val text = element.text
        if (text.isEmpty() || !text[0].isIdentifierStart()) return
        val binding = bindingsOf(file)[element.textRange.startOffset] ?: return
        if (binding.end != element.textRange.endOffset) return
        holder.newSilentAnnotation(HighlightSeverity.INFORMATION)
            .range(element.textRange)
            .textAttributes(binding.key)
            .create()
    }

    private fun bindingsOf(file: PsiFile): Map<Int, VueImportBinding> =
        CachedValuesManager.getCachedValue(file) {
            CachedValueProvider.Result.create(
                VueImportColors.collect(file),
                file,
                PsiModificationTracker.MODIFICATION_COUNT,
            )
        }

    private fun Char.isIdentifierStart(): Boolean = isLetter() || this == '_' || this == '$'
}

/** 导入目标声明的种类；只用于决定颜色。 */
internal enum class VueSymbolKind {
    FUNCTION,
    VARIABLE,
    COMPONENT,
    CLASS,
    TYPE,
    ENUM,
    UNKNOWN,
}

/**
 * 扫描一个 Vue 文件（或其 `.ts`/`.js` 目标文件）的导入/导出声明。
 *
 * 纯文本启发式实现：不依赖 JavaScript/TypeScript 插件的 PSI API，因此本插件在任意基于
 * IntelliJ 平台的 IDE 中都能工作。实现覆盖了 Vue 项目里常见的写法；无法判断时返回
 * [VueSymbolKind.UNKNOWN]，此时不强行着色（保持语法高亮器的默认颜色）。
 */
internal object VueImportColors {

    private const val MAX_REEXPORT_DEPTH = 4
    private val LOG = logger<VueImportColors>()

    private val SCRIPT_BLOCK = Regex("""(?is)<script\b[^>]*>(.*?)</script\s*>""")
    private val IMPORT = Regex("""\bimport\s+(type\s+)?([\s\S]*?)\s+from\s*['"]([^'"]+)['"]""")
    private val NAMESPACE = Regex("""\*\s+as\s+([A-Za-z_$][\w$]*)""")
    private val DEFAULT_NAME = Regex("""^\s*([A-Za-z_$][\w$]*)""")
    private val EXPORT_LIST = Regex("""\bexport\s*\{([\s\S]*?)\}\s*(?:from\s*['"]([^'"]+)['"])?""")
    private val EXPORT_STAR = Regex("""\bexport\s*\*\s*(?:as\s+([A-Za-z_$][\w$]*)\s*)?from\s*['"]([^'"]+)['"]""")
    private val BLOCK_COMMENT = Regex("""/\*[\s\S]*?\*/""")

    private val VUE_FUNCTION_NAMES = setOf(
        "ref", "shallowRef", "reactive", "shallowReactive", "readonly", "shallowReadonly",
        "computed", "watch", "watchEffect", "watchPostEffect", "watchSyncEffect",
        "onMounted", "onUpdated", "onUnmounted", "onBeforeMount", "onBeforeUpdate",
        "onBeforeUnmount", "onActivated", "onDeactivated", "onErrorCaptured",
        "onRenderTracked", "onRenderTriggered", "onServerPrefetch",
        "provide", "inject", "nextTick", "h", "defineComponent", "defineStore",
        "useRouter", "useRoute", "useStore", "useI18n", "useLocale", "useQuasar",
        "storeToRefs", "toRef", "toRefs", "toRaw", "unref", "isRef", "triggerRef",
        "markRaw", "effectScope", "getCurrentScope", "onScopeDispose",
    )

    private val FUNCTION_NAME_REGEX = Regex(
        """^(use[A-Z_]|on[A-Z]|create[A-Z]|define[A-Z]|get[A-Z]|set[A-Z]|refresh[A-Z]|load[A-Z]|format[A-Z]|parse[A-Z]|is[A-Z]|has[A-Z]|storeTo[A-Z]|watch[A-Z])""",
    )

    /** 返回“导入标识符起始偏移 -> Binding”。 */
    fun collect(file: PsiFile): Map<Int, VueImportBinding> {
        val result = HashMap<Int, VueImportBinding>()
        val sourceText = file.text
        for (script in SCRIPT_BLOCK.findAll(sourceText)) {
            val content = script.groupValues[1]
            val base = script.groups[1]!!.range.first
            for (match in IMPORT.findAll(content)) {
                val typeOnly = match.groupValues[1].isNotBlank()
                val clause = match.groupValues[2]
                val clauseBase = base + match.groups[2]!!.range.first
                val specifier = match.groupValues[3]
                collectClause(result, file, sourceText, clause, clauseBase, specifier, typeOnly)
            }
        }
        return result
    }

    private data class LocalBinding(val name: String, val start: Int, val typeOnly: Boolean, val isDefault: Boolean)

    private fun collectClause(
        result: MutableMap<Int, VueImportBinding>,
        file: PsiFile,
        sourceText: String,
        clause: String,
        clauseBase: Int,
        specifier: String,
        importTypeOnly: Boolean,
    ) {
        val bindings = ArrayList<LocalBinding>()
        val openBrace = clause.indexOf('{')
        val closeBrace = clause.lastIndexOf('}')
        val namedRange = if (openBrace in 0 until closeBrace) openBrace + 1..closeBrace else null
        val left = if (openBrace >= 0) clause.substring(0, openBrace) else clause

        val namespace = NAMESPACE.find(left)
        if (namespace != null) {
            val name = namespace.groupValues[1]
            bindings.add(LocalBinding(name, clauseBase + namespace.groups[1]!!.range.first, true, false))
        } else if (openBrace != 0) {
            val defaultName = DEFAULT_NAME.find(left)
            if (defaultName != null && defaultName.groupValues[1] != "type") {
                val name = defaultName.groupValues[1]
                bindings.add(
                    LocalBinding(name, clauseBase + defaultName.groups[1]!!.range.first, importTypeOnly, true),
                )
            }
        }

        if (namedRange != null) {
            val block = clause.substring(namedRange.first, namedRange.last + 1)
            val blockBase = clauseBase + namedRange.first
            for (item in Regex("""[^,]+""").findAll(block)) {
                val raw = item.value
                var itemStart = item.range.first
                var trimmed = raw.trimStart()
                itemStart += raw.length - trimmed.length
                var itemTypeOnly = importTypeOnly
                if (trimmed.startsWith("type ")) {
                    itemTypeOnly = true
                    val afterType = trimmed.substring(5)
                    val extraSpaces = afterType.length - afterType.trimStart().length
                    itemStart += 5 + extraSpaces
                    trimmed = afterType.trimStart()
                }
                val parsed = Regex("""^([A-Za-z_$][\w$]*)(?:\s+as\s+([A-Za-z_$][\w$]*))?""").find(trimmed)
                    ?: continue
                val original = parsed.groupValues[1]
                val alias = parsed.groupValues[2]
                val localName: String
                val localOffset: Int
                if (alias.isNotBlank()) {
                    localName = alias
                    localOffset = itemStart + parsed.groups[2]!!.range.first
                } else {
                    localName = original
                    localOffset = itemStart + parsed.groups[1]!!.range.first
                }
                bindings.add(LocalBinding(localName, blockBase + localOffset, itemTypeOnly, false))
            }
        }

        for (binding in bindings) {
            if (binding.name == "default") continue
            val usedAsTag = binding.name.firstOrNull()?.isUpperCase() == true &&
                Regex("<\\s*" + Pattern.quote(binding.name) + "\\b").containsMatchIn(sourceText)
            val usedAsCall = Regex(Pattern.quote(binding.name) + """\s*(?:<[^>\n]*>)?\s*\(""").containsMatchIn(sourceText)
            val usedAsMemberCall = Regex(Pattern.quote(binding.name) + """\.[A-Za-z_$][\w$]*\s*\(""").containsMatchIn(sourceText)
            val kind = when {
                binding.typeOnly -> VueSymbolKind.TYPE
                usedAsTag -> VueSymbolKind.COMPONENT
                else -> {
                    val resolved = classifyImported(file, sourceText, specifier, binding.name, binding.isDefault)
                    when {
                        resolved == VueSymbolKind.UNKNOWN && usedAsCall -> VueSymbolKind.FUNCTION
                        // ElMessage()/ElNotification() 之类的 PascalCase 函数：被调用时按函数处理，
                        // 而不是按“大写开头 = 组件”的启发式误判。
                        resolved == VueSymbolKind.COMPONENT && (usedAsCall || usedAsMemberCall) -> VueSymbolKind.FUNCTION
                        else -> resolved
                    }
                }
            }
            val key = colorOf(kind) ?: continue
            LOG.debug("VueImportColors: '${binding.name}' from '$specifier' -> ${kind.name} key=${key.externalName}")
            result[binding.start] = VueImportBinding(binding.start + binding.name.length, key)
        }
    }

    private fun colorOf(kind: VueSymbolKind): TextAttributesKey? = when (kind) {
        VueSymbolKind.FUNCTION -> VueColors.FUNCTION
        VueSymbolKind.VARIABLE -> VueColors.VARIABLE
        VueSymbolKind.COMPONENT -> VueColors.COMPONENT
        VueSymbolKind.CLASS, VueSymbolKind.TYPE -> VueColors.TYPE
        VueSymbolKind.ENUM -> VueColors.TYPE
        VueSymbolKind.UNKNOWN -> null
    }

    private fun classifyImported(
        file: PsiFile,
        sourceText: String,
        specifier: String,
        name: String,
        isDefault: Boolean,
    ): VueSymbolKind {
        val target = resolveModule(file, sourceText, specifier)
        // 图标包（如 @element-plus/icons-vue）导出的都是 Vue 图标组件；即使声明文件里写作
        // `const X: DefineComponent`，也应当按组件着色，而不是按函数/变量。
        if (specifier.contains("icons", ignoreCase = true)) return VueSymbolKind.COMPONENT
        if (target != null) {
            val kind = classifyExport(target, name, isDefault, 0)
            if (kind != VueSymbolKind.UNKNOWN) return kind
            if (target.extension.equals("vue", ignoreCase = true)) return VueSymbolKind.COMPONENT
        } else if (specifier.endsWith(".vue", ignoreCase = true)) {
            return VueSymbolKind.COMPONENT
        }
        return heuristicKind(name, isDefault, specifier)
    }

    /** 无法读取目标文件时的保守推断：优先保证函数蓝、变量紫、组件青绿的大类正确。 */
    private fun heuristicKind(name: String, isDefault: Boolean, specifier: String): VueSymbolKind {
        if (name in VUE_FUNCTION_NAMES || FUNCTION_NAME_REGEX.containsMatchIn(name)) {
            return VueSymbolKind.FUNCTION
        }
        // 全大写下划线命名（如 ENTRY_STATUS_META）按常量处理；其余 PascalCase 才按组件处理。
        if (name.length > 1 && name == name.uppercase()) return VueSymbolKind.VARIABLE
        if (name.firstOrNull()?.isUpperCase() == true) return VueSymbolKind.COMPONENT
        if (isDefault) return VueSymbolKind.VARIABLE
        // 第三方包里的命名导入无法静态读取时，默认当作变量/常量（紫色），
        // 不把未知的普通名字误染成函数蓝。
        return if (specifier == "vue" || specifier.startsWith("vue-") || specifier == "pinia") {
            VueSymbolKind.VARIABLE
        } else {
            VueSymbolKind.VARIABLE
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 文件解析
    // ---------------------------------------------------------------------------------------------

    private fun readText(file: VirtualFile): String? {
        // 优先取未保存的文档内容；否则读取磁盘内容。
        FileDocumentManager.getInstance().getCachedDocument(file)?.let { return it.text }
        return runCatching { VfsUtilCore.loadText(file) }.getOrNull()
    }

    private fun resolveModule(source: PsiFile, sourceText: String, specifier: String): VirtualFile? {
        val sourceFile = source.virtualFile ?: return null
        val cleaned = specifier.trim()
        if (cleaned.endsWith(".css") || cleaned.endsWith(".scss") || cleaned.endsWith(".json") ||
            cleaned.endsWith(".svg") || cleaned.endsWith(".png") || cleaned.endsWith(".less")
        ) return null

        if (cleaned.startsWith(".")) {
            val base = sourceFile.parent ?: return null
            return resolveRelative(base, cleaned)
        }
        if (cleaned.startsWith("@/") || cleaned.startsWith("~/")) {
            val projectBase = source.project.basePath ?: return null
            val root = LocalFileSystem.getInstance().findFileByPath(projectBase) ?: return null
            val src = root.findChild("src") ?: root
            return resolveRelative(src, cleaned.removePrefix("@/").removePrefix("~/"))
        }
        // 裸包名：尝试从项目 node_modules 解析（用于 .vue 组件包 / 明确的导出）。
        val projectBase = source.project.basePath ?: return null
        val packageName = if (cleaned.startsWith("@")) cleaned.split('/').take(2).joinToString("/") else cleaned.substringBefore('/')
        val subPath = cleaned.removePrefix(packageName).trimStart('/')
        var dir: VirtualFile? = sourceFile.parent
        while (dir != null) {
            val modules = dir.findChild("node_modules")
            if (modules != null) {
                val pkg = modules.findFileByRelativePath(packageName)
                if (pkg != null) {
                    if (subPath.isNotEmpty()) {
                        return resolveRelative(pkg, subPath) ?: resolvePackageEntry(pkg, subPath)
                    }
                    return resolvePackageEntry(pkg, null)
                }
            }
            dir = dir.parent
        }
        return null
    }

    private fun resolveRelative(base: VirtualFile, specifier: String): VirtualFile? {
        val normalized = specifier.replace('\\', '/').removePrefix("./")
        var dir = base
        var rest = normalized
        while (rest.startsWith("../")) {
            dir = dir.parent ?: return null
            rest = rest.removePrefix("../")
        }
        if (rest.isEmpty() || rest == ".") return dir
        val direct = dir.findFileByRelativePath(rest)
        if (direct != null && !direct.isDirectory) return direct
        val candidates = listOf(
            "$rest.ts", "$rest.tsx", "$rest.mts", "$rest.cts", "$rest.d.ts",
            "$rest.js", "$rest.jsx", "$rest.mjs", "$rest.cjs", "$rest.vue",
            "$rest/index.ts", "$rest/index.tsx", "$rest/index.js", "$rest/index.jsx",
            "$rest/index.mjs", "$rest/index.vue",
        )
        for (candidate in candidates) {
            val found = dir.findFileByRelativePath(candidate)
            if (found != null && !found.isDirectory) return found
        }
        return null
    }

    /** 读取 package.json 的 types/typings/module/main，用于识别裸包里的 `.d.ts` 或 `.vue`。 */
    private fun resolvePackageEntry(pkg: VirtualFile, subPath: String?): VirtualFile? {
        if (subPath != null) {
            return resolveRelative(pkg, subPath)
        }
        val packageJson = pkg.findChild("package.json") ?: return null
        val text = readText(packageJson) ?: return null
        for (key in listOf("types", "typings", "module", "main")) {
            val value = Regex("\"$key\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1) ?: continue
            val candidate = resolveRelative(pkg, value.removePrefix("./"))
            if (candidate != null) return candidate
        }
        return null
    }

    // ---------------------------------------------------------------------------------------------
    // 导出声明分类
    // ---------------------------------------------------------------------------------------------

    private fun classifyExport(file: VirtualFile, name: String, isDefault: Boolean, depth: Int): VueSymbolKind {
        if (depth > MAX_REEXPORT_DEPTH) return VueSymbolKind.UNKNOWN
        if (file.extension.equals("vue", ignoreCase = true)) {
            return if (isDefault || name.firstOrNull()?.isUpperCase() == true) VueSymbolKind.COMPONENT else VueSymbolKind.UNKNOWN
        }
        val rawText = readText(file) ?: return VueSymbolKind.UNKNOWN
        val text = BLOCK_COMMENT.replace(rawText, "")
        val escaped = Pattern.quote(name)

        if (isDefault) {
            return classifyDefaultExport(file, text, depth)
        }

        // export function / async function
        if (Regex("(?m)\\bexport\\s+(?:declare\\s+)?(?:async\\s+)?function\\s+$escaped\\b").containsMatchIn(text)) {
            return VueSymbolKind.FUNCTION
        }
        // export const / let / var
        val variable = Regex(
            "(?m)\\bexport\\s+(?:declare\\s+)?(?:const|let|var)\\s+$escaped\\b\\s*(?::[^=\\n]+)?=\\s*([^\\n]*)",
        ).find(text)
        if (variable != null) return classifierOfInitializer(variable.groupValues[1])
        // export class / interface / type / enum
        if (Regex("(?m)\\bexport\\s+(?:declare\\s+)?class\\s+$escaped\\b").containsMatchIn(text)) return VueSymbolKind.CLASS
        if (Regex("(?m)\\bexport\\s+(?:declare\\s+)?interface\\s+$escaped\\b").containsMatchIn(text)) return VueSymbolKind.TYPE
        if (Regex("(?m)\\bexport\\s+(?:declare\\s+)?type\\s+$escaped\\b").containsMatchIn(text)) return VueSymbolKind.TYPE
        if (Regex("(?m)\\bexport\\s+(?:declare\\s+)?enum\\s+$escaped\\b").containsMatchIn(text)) return VueSymbolKind.ENUM

        // export { a, b as c } [from '...']
        for (list in EXPORT_LIST.findAll(text)) {
            val from = list.groupValues[2]
            val entries = list.groupValues[1]
            for (item in entries.split(',')) {
                val cleaned = item.trim().removePrefix("type ").trim()
                val parts = cleaned.split(Regex("\\s+as\\s+"))
                val original = parts.getOrNull(0)?.trim() ?: continue
                val exported = (parts.getOrNull(1) ?: original).trim()
                if (exported != name) continue
                if (from.isNotBlank()) {
                    val target = resolveModuleFromText(file, from)
                    if (target != null) {
                        val kind = if (original == "default") {
                            classifyExport(target, name, true, depth + 1)
                        } else {
                            classifyExport(target, original, false, depth + 1)
                        }
                        if (kind != VueSymbolKind.UNKNOWN) return kind
                    } else if (original == "default") {
                        return heuristicKind(name, true, from)
                    }
                } else {
                    val local = classifyLocal(text, original)
                    if (local != VueSymbolKind.UNKNOWN) return local
                }
            }
        }

        // export * from '...' / export * as ns from '...'
        for (star in EXPORT_STAR.findAll(text)) {
            val ns = star.groupValues[1]
            val from = star.groupValues[2]
            if (ns.isNotBlank() && ns == name) return VueSymbolKind.VARIABLE
            if (ns.isBlank()) {
                val target = resolveModuleFromText(file, from)
                if (target != null) {
                    val kind = classifyExport(target, name, false, depth + 1)
                    if (kind != VueSymbolKind.UNKNOWN) return kind
                }
            }
        }
        return VueSymbolKind.UNKNOWN
    }

    private fun classifyDefaultExport(file: VirtualFile, text: String, depth: Int): VueSymbolKind {
        if (Regex("\\bexport\\s+default\\s+(?:async\\s+)?function\\b").containsMatchIn(text)) return VueSymbolKind.FUNCTION
        if (Regex("\\bexport\\s+default\\s+class\\b").containsMatchIn(text)) return VueSymbolKind.CLASS
        if (Regex("\\bexport\\s+default\\s+defineComponent\\b").containsMatchIn(text)) return VueSymbolKind.COMPONENT
        val ident = Regex("\\bexport\\s+default\\s+([A-Za-z_$][\\w$]*)\\s*(?:;|$)").find(text)?.groupValues?.get(1)
        if (ident != null) {
            val local = classifyLocal(text, ident)
            if (local != VueSymbolKind.UNKNOWN) return local
            if (ident.firstOrNull()?.isUpperCase() == true) return VueSymbolKind.COMPONENT
        }
        // export default { ... } / defineStore(...) / defineComponent(...) 等
        val rest = Regex("\\bexport\\s+default\\s+([\\s\\S]*)").find(text)?.groupValues?.get(1)?.trimStart() ?: ""
        return when {
            rest.startsWith("{") -> VueSymbolKind.VARIABLE
            rest.startsWith("defineComponent") -> VueSymbolKind.COMPONENT
            rest.startsWith("function") || rest.startsWith("async function") -> VueSymbolKind.FUNCTION
            rest.startsWith("(") -> VueSymbolKind.FUNCTION
            else -> VueSymbolKind.VARIABLE
        }
    }

    private fun classifyLocal(text: String, name: String): VueSymbolKind {
        val escaped = Pattern.quote(name)
        if (Regex("\\b(?:async\\s+)?function\\s+$escaped\\b").containsMatchIn(text)) return VueSymbolKind.FUNCTION
        if (Regex("\\bclass\\s+$escaped\\b").containsMatchIn(text)) return VueSymbolKind.CLASS
        if (Regex("\\binterface\\s+$escaped\\b").containsMatchIn(text)) return VueSymbolKind.TYPE
        if (Regex("\\btype\\s+$escaped\\b\\s*=").containsMatchIn(text)) return VueSymbolKind.TYPE
        if (Regex("\\benum\\s+$escaped\\b").containsMatchIn(text)) return VueSymbolKind.ENUM
        val variable = Regex(
            "\\b(?:const|let|var)\\s+$escaped\\b\\s*(?::[^=\\n]+)?=\\s*([^\\n]*)",
        ).find(text)
        if (variable != null) return classifierOfInitializer(variable.groupValues[1])
        return VueSymbolKind.UNKNOWN
    }

    /**
     * 根据初始化表达式判断导出：
     *  * `() => ...`、`async () => ...`、`function (...) {}` → 函数；
     *  * `defineComponent(...)` → 组件；
     *  * `defineStore(...)`、对象、字面量、`ref(...)`、`computed(...)` → 变量/常量。
     *
     * 说明：Pinia 的 `export const useUserStore = defineStore(...)` 是**常量**（WebStorm 里显示为
     * 紫色斜体），而被 `export const setThemeTransitionClass = (...) => {}` 导出的箭头函数按函数处理。
     */
    private fun classifierOfInitializer(rawInitializer: String): VueSymbolKind {
        var initializer = rawInitializer.trimStart()
        if (initializer.startsWith("async ")) initializer = initializer.removePrefix("async ").trimStart()
        return when {
            initializer.startsWith("function") -> VueSymbolKind.FUNCTION
            initializer.startsWith("defineComponent") -> VueSymbolKind.COMPONENT
            initializer.startsWith("(") -> VueSymbolKind.FUNCTION
            Regex("""^(?:<[^>]+>\s*)?\([^)]*\)\s*(?::[^=]+)?=>""").containsMatchIn(initializer) -> VueSymbolKind.FUNCTION
            else -> VueSymbolKind.VARIABLE
        }
    }

    private fun resolveModuleFromText(sourceFile: VirtualFile, specifier: String): VirtualFile? {
        if (specifier.startsWith(".")) {
            return resolveRelative(sourceFile.parent ?: return null, specifier)
        }
        // 再导出到裸包的情况：不主动读 node_modules，让调用者使用名称启发式。
        return null
    }
}
