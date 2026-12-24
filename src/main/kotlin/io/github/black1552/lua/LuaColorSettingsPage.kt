package io.github.black1552.lua

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import javax.swing.Icon

/**
 * Settings | Editor | Color Scheme | Lua 下的 Lua 页面。
 *
 * 对插件来说这是可选的，但没有它，Lua 的颜色键只有手动编辑配色方案 XML 的用户才能看到。
 * plugin.xml 中为此需要一行配置：
 * `<colorSettingsPage implementation="io.github.black1552.lua.LuaColorSettingsPage"/>`。
 */
class LuaColorSettingsPage : ColorSettingsPage {

    override fun getIcon(): Icon = LuaIcons.FILE

    override fun getHighlighter(): SyntaxHighlighter = LuaSyntaxHighlighter()

    override fun getDemoText(): String = """
        -- A line comment.
        --[[ A long comment
             that spans two lines. ]]

        local Greeter = {}
        Greeter.__index = Greeter

        local BANNER = [=[ Hello, Lua! ]=]
        local ENABLED = true
        local MISSING = nil

        function Greeter.new(name)
            local self = setmetatable({}, Greeter)
            self.name = name or "world"
            return self
        end

        function Greeter:greet(guest)
            local message = "Hello, " .. (guest or self.name) .. "!"
            return message
        end

        if ENABLED then
            local greeting = Greeter.new("gopher"):greet("world")
            print(greeting, BANNER, 3.14, 0xFF, 1e3)
        end
    """.trimIndent()

    override fun getAdditionalHighlightingTagToDescriptorMap(): MutableMap<String, TextAttributesKey>? = null

    override fun getAttributeDescriptors(): Array<AttributesDescriptor> = DESCRIPTORS

    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY

    override fun getDisplayName(): String = "Lua"

    private companion object {
        val DESCRIPTORS: Array<AttributesDescriptor> = arrayOf(
            AttributesDescriptor("Comments//Line comment", LuaColors.LINE_COMMENT),
            AttributesDescriptor("Comments//Long comment", LuaColors.BLOCK_COMMENT),
            AttributesDescriptor("Keyword", LuaColors.KEYWORD),
            AttributesDescriptor("Constant", LuaColors.CONSTANT),
            AttributesDescriptor("Identifier", LuaColors.IDENTIFIER),
            AttributesDescriptor("String//Quoted string", LuaColors.STRING),
            AttributesDescriptor("String//Long string", LuaColors.LONG_STRING),
            AttributesDescriptor("Number", LuaColors.NUMBER),
            AttributesDescriptor("Operator", LuaColors.OPERATOR),
            AttributesDescriptor("Braces and operators//Parentheses", LuaColors.PARENTHESES),
            AttributesDescriptor("Braces and operators//Braces", LuaColors.BRACES),
            AttributesDescriptor("Braces and operators//Brackets", LuaColors.BRACKETS),
            AttributesDescriptor("Braces and operators//Comma", LuaColors.COMMA),
            AttributesDescriptor("Braces and operators//Colon", LuaColors.COLON),
            AttributesDescriptor("Braces and operators//Semicolon", LuaColors.SEMICOLON),
            AttributesDescriptor("Braces and operators//Dot", LuaColors.DOT),
            AttributesDescriptor("Bad character", LuaColors.BAD_CHARACTER),
        )
    }
}
