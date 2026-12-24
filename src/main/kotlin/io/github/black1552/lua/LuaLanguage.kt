package io.github.black1552.lua

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import javax.swing.Icon

/**
 * 本插件贡献的 Lua 语言。
 *
 * 该 id 必须保持为 "Lua"：plugin.xml 在文件类型、解析器定义、注释器、括号匹配器、折叠、
 * 结构视图、参数信息、调用层级和代码块注册中都用 `language="Lua"` 引用它，
 * 而 LSP4IJ 的 `languageMapping` 也会把同一个 id
 * 解析到 `lua-language-server` 服务器。
 */
object LuaLanguage : Language("Lua") {

    override fun getDisplayName(): String = "Lua"

    private fun readResolve(): Any = LuaLanguage
}

/** Lua 各项贡献所使用的图标，集中放在一处，避免代码与资源不一致。 */
object LuaIcons {

    @JvmField
    val FILE: Icon = IconLoader.getIcon("/icons/lua.svg", LuaIcons::class.java)
}

/**
 * `.lua` 文件类型。扩展名由 plugin.xml 声明；[getDefaultExtension] 只是平台必须
 * 自行选择扩展名时使用的回退。
 */
object LuaFileType : LanguageFileType(LuaLanguage) {

    override fun getName(): String = "Lua"

    override fun getDescription(): String = "Lua source file"

    override fun getDefaultExtension(): String = "lua"

    override fun getIcon(): Icon = LuaIcons.FILE
}
