package io.github.black1552.python

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import javax.swing.Icon

/**
 * Settings | Editor | Color Scheme | Python 中的 Python 页面。
 *
 * 对插件而言这是可选的，但如果没有它，Python 的颜色键只有手动编辑配色方案
 * XML 的用户才能看到。plugin.xml 需要为它加一行：
 * `<colorSettingsPage implementation="io.github.black1552.python.PythonColorSettingsPage"/>`。
 */
class PythonColorSettingsPage : ColorSettingsPage {

    override fun getIcon(): Icon = PythonIcons.FILE

    override fun getHighlighter(): SyntaxHighlighter = PythonSyntaxHighlighter()

    override fun getDemoText(): String = """
        # A line comment. Python has no separate block comment syntax.

        from dataclasses import dataclass

        MAX_RETRIES = 3
        ENABLED = True
        MISSING = None

        @dataclass
        class Greeter:
            '''A tiny class used by the colouring demo.'''

            name: str = "world"

            def greet(self, guest: str = "gopher") -> str:
                message = f"Hello, {guest}!"
                return message.upper()

        if __name__ == "__main__":
            print(Greeter().greet("world"))
    """.trimIndent()

    override fun getAdditionalHighlightingTagToDescriptorMap(): MutableMap<String, TextAttributesKey>? = null

    override fun getAttributeDescriptors(): Array<AttributesDescriptor> = DESCRIPTORS

    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY

    override fun getDisplayName(): String = "Python"

    private companion object {
        val DESCRIPTORS: Array<AttributesDescriptor> = arrayOf(
            AttributesDescriptor("Comments//Line comment", PythonColors.LINE_COMMENT),
            AttributesDescriptor("Keyword", PythonColors.KEYWORD),
            AttributesDescriptor("Built-in function, type or exception", PythonColors.BUILTIN),
            AttributesDescriptor("Constant", PythonColors.CONSTANT),
            AttributesDescriptor("Identifier", PythonColors.IDENTIFIER),
            AttributesDescriptor("String//String literal", PythonColors.STRING),
            AttributesDescriptor("String//Triple-quoted string", PythonColors.TRIPLE_QUOTED_STRING),
            AttributesDescriptor("Number", PythonColors.NUMBER),
            AttributesDescriptor("Decorator", PythonColors.DECORATOR),
            AttributesDescriptor("Operator", PythonColors.OPERATOR),
            AttributesDescriptor("Braces and operators//Parentheses", PythonColors.PARENTHESES),
            AttributesDescriptor("Braces and operators//Braces", PythonColors.BRACES),
            AttributesDescriptor("Braces and operators//Brackets", PythonColors.BRACKETS),
            AttributesDescriptor("Braces and operators//Comma", PythonColors.COMMA),
            AttributesDescriptor("Braces and operators//Colon", PythonColors.COLON),
            AttributesDescriptor("Braces and operators//Semicolon", PythonColors.SEMICOLON),
            AttributesDescriptor("Braces and operators//Dot", PythonColors.DOT),
            AttributesDescriptor("Bad character", PythonColors.BAD_CHARACTER),
        )
    }
}
