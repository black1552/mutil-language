package io.github.black1552.php

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import javax.swing.Icon

/**
 * The PHP language contributed by this plugin.
 *
 * The id must stay "PHP": plugin.xml refers to it with `language="PHP"` in the file type,
 * parser definition, commenter, brace matcher, folding, structure view, parameter info,
 * call hierarchy and code block registrations, and LSP4IJ's `languageMapping` resolves the
 * same id to the `phpactor` server.
 */
object PhpLanguage : Language("PHP") {

    override fun getDisplayName(): String = "PHP"

    private fun readResolve(): Any = PhpLanguage
}

/** Icons used by the PHP contributions, in one place so code and resources cannot drift. */
object PhpIcons {

    @JvmField
    val FILE: Icon = IconLoader.getIcon("/icons/php.svg", PhpIcons::class.java)
}

/**
 * `.php` / `.phtml` file type. plugin.xml declares both extensions; [getDefaultExtension]
 * is only the fallback the platform uses when it has to pick one itself.
 */
object PhpFileType : LanguageFileType(PhpLanguage) {

    override fun getName(): String = "PHP"

    override fun getDescription(): String = "PHP source file"

    override fun getDefaultExtension(): String = "php"

    override fun getIcon(): Icon = PhpIcons.FILE
}
