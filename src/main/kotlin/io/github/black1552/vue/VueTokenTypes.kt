package io.github.black1552.vue

import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

/**
 * Vue 单文件组件的词法单元类型。
 *
 * 一个 `.vue` 文件包含三种上下文：HTML 模板、`<script>` 中的 JS/TS、`<style>` 中的 CSS。
 * 词法分析器按上下文产生不同的 token；这里统一声明它们的单例实例，供词法分析器、
 * [VueParserDefinition] 与 [VueSyntaxHighlighter] 共用，保证高亮和 PSI 对 token 身份一致。
 */
object VueTokenTypes {

    /** 按括号嵌套的 PSI 树的根元素。 */
    val FILE: IFileElementType = IFileElementType(VueLanguage)

    private fun t(debugName: String): IElementType = IElementType(debugName, VueLanguage)

    // 注释：HTML 注释、JS 行注释、块注释（JS/CSS 共用）。
    val HTML_COMMENT: IElementType = t("HTML_COMMENT")
    val LINE_COMMENT: IElementType = t("LINE_COMMENT")
    val BLOCK_COMMENT: IElementType = t("BLOCK_COMMENT")

    // 字面量。ATTRIBUTE_VALUE 是模板标签属性值的引号字符串（用 HTML/XML 属性值颜色），
    // STRING 是 <script>、插值表达式与 <style> 中的字符串。
    val STRING: IElementType = t("STRING")
    val ATTRIBUTE_VALUE: IElementType = t("ATTRIBUTE_VALUE")
    val NUMBER: IElementType = t("NUMBER")

    // 模板词法单元。
    val TAG_NAME: IElementType = t("TAG_NAME")
    val ATTRIBUTE: IElementType = t("ATTRIBUTE")
    val TAG_DELIMITER: IElementType = t("TAG_DELIMITER")
    /** `{{` 与 `}}` 分开成对，供 Rainbow Brackets / 括号匹配 / 嵌套 PSI 使用。 */
    val INTERPOLATION_OPEN: IElementType = t("INTERPOLATION_OPEN")
    val INTERPOLATION_CLOSE: IElementType = t("INTERPOLATION_CLOSE")
    val TEXT: IElementType = t("TEXT")

    // 脚本/样式中的名称与关键字。
    val KEYWORD: IElementType = t("KEYWORD")
    val CONSTANT: IElementType = t("CONSTANT")
    val IDENTIFIER: IElementType = t("IDENTIFIER")
    /** TypeScript 脚本中的内建类型名（`string`、`number`、`any` 等）；JS 脚本中它们是普通标识符。 */
    val TYPE_NAME: IElementType = t("TYPE_NAME")

    // 运算符与标点。
    val OPERATOR: IElementType = t("OPERATOR")
    val PUNCTUATION: IElementType = t("PUNCTUATION")

    /** 包裹一对平衡括号的复合节点，供能感知 PSI 的集成使用。 */
    val PAIR: IElementType = t("BRACKET_PAIR")

    val LPAREN: IElementType = t("LPAREN")
    val RPAREN: IElementType = t("RPAREN")
    val LBRACE: IElementType = t("LBRACE")
    val RBRACE: IElementType = t("RBRACE")
    val LBRACKET: IElementType = t("LBRACKET")
    val RBRACKET: IElementType = t("RBRACKET")
    val COMMA: IElementType = t("COMMA")
    val COLON: IElementType = t("COLON")
    val SEMICOLON: IElementType = t("SEMICOLON")
    val DOT: IElementType = t("DOT")

    val COMMENTS: TokenSet = TokenSet.create(HTML_COMMENT, LINE_COMMENT, BLOCK_COMMENT)
    val STRINGS: TokenSet = TokenSet.create(STRING, ATTRIBUTE_VALUE)
    val NUMBERS: TokenSet = TokenSet.create(NUMBER)
    val KEYWORDS: TokenSet = TokenSet.create(KEYWORD)
    val CONSTANTS: TokenSet = TokenSet.create(CONSTANT)
}

/**
 * `<script>` 中按关键字高亮、而不是保留为普通标识符的单词。
 *
 * 词法分析器会读取 `<script>` 开始标签的 `lang` 属性：
 *  * 没有 `lang`、`lang="js"`、`lang="jsx"` → 只使用 [JS_KEYWORDS]（JavaScript 高亮）；
 *  * `lang="ts"`、`lang="tsx"` → 额外使用 [TS_KEYWORDS] 与 [TS_TYPES]（TypeScript 高亮）。
 *
 * 这样 `vue + js` 与 `vue + ts` 的脚本会按各自的代码方式自动着色；`true`、`false`、`null`、
 * `undefined` 等字面量单独作为常量处理。Vue 的模板指令（`v-if`、`@click` 等）在模板中按属性高亮。
 */
object VueKeywords {

    /** JavaScript / ECMAScript 关键字（JS、JSX、Vue 模板表达式共用）。 */
    val JS_KEYWORDS: Set<String> = setOf(
        "as", "async", "await", "break", "case", "catch", "class", "const", "continue",
        "debugger", "default", "delete", "do", "else", "export", "extends", "finally", "for",
        "from", "function", "get", "if", "import", "in", "instanceof", "let", "new", "of",
        "return", "set", "static", "super", "switch", "this", "throw", "try", "typeof", "var",
        "void", "while", "with", "yield",
    )

    /** 仅 TypeScript 才有的关键字；在普通 `<script>` 中这些词保持标识符颜色。 */
    val TS_KEYWORDS: Set<String> = setOf(
        "abstract", "asserts", "declare", "enum", "implements", "infer", "interface", "is",
        "keyof", "namespace", "out", "override", "package", "private", "protected", "public",
        "readonly", "satisfies", "type", "unique", "using",
    )

    /** TypeScript 内建类型名；仅在 TS 脚本中按类型名着色。 */
    val TS_TYPES: Set<String> = setOf(
        "any", "bigint", "boolean", "never", "number", "object", "string", "symbol", "unknown",
    )

    /** 兼容旧调用：模板插值与表达式使用的 JavaScript 关键字集合。 */
    val KEYWORDS: Set<String> = JS_KEYWORDS

    val CONSTANTS: Set<String> = setOf("true", "false", "null", "undefined", "NaN", "Infinity")
}
