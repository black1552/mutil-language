package io.github.black1552.vue

import com.intellij.lang.Commenter

/**
 * Vue 的注释切换。
 *
 * `<script>` 中使用 JS 的 `//` 行注释与 `/* ... */` 块注释；模板中标准的 HTML 注释是
 * `<!-- ... -->`。单行切换采用 `//`（在脚本里最常用），块注释采用 `/* ... */`。
 * 需要模板 HTML 注释时可直接输入 `<!-- -->`，词法分析器会整段高亮为 HTML 注释。
 */
class VueCommenter : Commenter {

    override fun getLineCommentPrefix(): String = "//"

    override fun getBlockCommentPrefix(): String = "/*"

    override fun getBlockCommentSuffix(): String = "*/"

    override fun getCommentedBlockCommentPrefix(): String? = null

    override fun getCommentedBlockCommentSuffix(): String? = null
}
