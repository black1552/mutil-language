package io.github.black1552.vue

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import javax.swing.Icon

/**
 * 本插件自带的 Vue 语言。
 *
 * 语言 id 刻意使用 `MultiVue` 而不是 `Vue`：官方 Vue 插件（以及 Vue Lite）会注册 `Vue` /
 * `VueLite` 语言，使用独立 id 让本插件可以独立提供 `.vue` 文件支持而不必安装其他 Vue 插件，
 * 也避免和官方 Vue 插件争抢同一个 Language 实例。文件类型名称同样带 (Multi Language) 后缀。
 *
 * plugin.xml 中的 fileType、parserDefinition、高亮器、注释器、括号匹配器、折叠、参数提示、
 * 结构视图、调用层次、代码块以及 LSP4IJ 的 languageMapping 都引用这个 id。
 */
object VueLanguage : Language("MultiVue") {

    override fun getDisplayName(): String = "Vue"

    private fun readResolve(): Any = VueLanguage
}

/** Vue 相关图标集中放在这里，避免代码和资源路径漂移。 */
object VueIcons {

    @JvmField
    val FILE: Icon = IconLoader.getIcon("/icons/vue.svg", VueIcons::class.java)
}

/**
 * `.vue` 单文件组件类型：模板（HTML）、`<script>`（JS/TS）与 `<style>`（CSS）都放在同一个文件里。
 * plugin.xml 声明 `vue` 扩展名；[getDefaultExtension] 只是平台需要自行挑选时的回退。
 */
object VueFileType : LanguageFileType(VueLanguage) {

    override fun getName(): String = "Vue (Multi Language)"

    override fun getDescription(): String = "Vue single-file component (Multi Language)"

    override fun getDefaultExtension(): String = "vue"

    override fun getIcon(): Icon = VueIcons.FILE
}
