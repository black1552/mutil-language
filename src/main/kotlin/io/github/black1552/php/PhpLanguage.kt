package io.github.black1552.php

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import javax.swing.Icon

/**
 * 本插件提供的 PHP 语言。
 *
 * 该 id 必须保持为 "PHP"：plugin.xml 在文件类型、解析器定义、注释器、括号匹配器、
 * 折叠、结构视图、参数信息、调用层级和代码块注册中都以 `language="PHP"` 引用它，
 * 而 LSP4IJ 的 `languageMapping` 会把同一个 id 解析到 `phpactor` 服务器。
 */
object PhpLanguage : Language("PHP") {

    override fun getDisplayName(): String = "PHP"

    private fun readResolve(): Any = PhpLanguage
}

/** 供 PHP 相关贡献共用的图标，集中放在一处，避免代码与资源不一致。 */
object PhpIcons {

    @JvmField
    val FILE: Icon = IconLoader.getIcon("/icons/php.svg", PhpIcons::class.java)
}

/**
 * `.php` / `.phtml` 文件类型。plugin.xml 声明了这两种扩展名；[getDefaultExtension]
 * 只是平台在必须自行选择时使用的回退值。
 */
object PhpFileType : LanguageFileType(PhpLanguage) {

    override fun getName(): String = "PHP"

    override fun getDescription(): String = "PHP source file"

    override fun getDefaultExtension(): String = "php"

    override fun getIcon(): Icon = PhpIcons.FILE
}
