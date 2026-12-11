package io.github.black1552.golang.highlight

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import io.github.black1552.golang.lang.GoIcons
import io.github.black1552.golang.lang.GoLanguage
import javax.swing.Icon

class GoColorSettingsPage : ColorSettingsPage {

    override fun getIcon(): Icon = GoIcons.FILE

    override fun getHighlighter(): SyntaxHighlighter = GoSyntaxHighlighter(GoLanguage)

    override fun getDemoText(): String = """
        // Package main is a demo.
        package main

        import "fmt"

        /* Block comment */
        const answer = 42

        type Greeter interface {
            Greet(name string) (string, error)
        }

        func main() {
            names := []string{"world", "gopher"}
            for i, name := range names {
                if i > 0 && name != "" {
                    fmt.Printf("%d: hello, %s", i, name)
                }
            }
            var ok bool = true
            _ = ok
            _ = nil
        }
    """.trimIndent()

    override fun getAdditionalHighlightingTagToDescriptorMap(): MutableMap<String, TextAttributesKey>? = null

    override fun getAttributeDescriptors(): Array<AttributesDescriptor> = DESCRIPTORS

    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY

    override fun getDisplayName(): String = "Go"

    private companion object {
        val DESCRIPTORS = arrayOf(
            AttributesDescriptor("Comments//Line comment", GoColors.LINE_COMMENT),
            AttributesDescriptor("Comments//Block comment", GoColors.BLOCK_COMMENT),
            AttributesDescriptor("Keyword", GoColors.KEYWORD),
            AttributesDescriptor("Predeclared identifier", GoColors.BUILTIN),
            AttributesDescriptor("Predeclared constant", GoColors.CONSTANT),
            AttributesDescriptor("Identifier", GoColors.IDENTIFIER),
            AttributesDescriptor("String", GoColors.STRING),
            AttributesDescriptor("String//Format verb (fmt/log)", GoColors.FORMAT_VERB),
            AttributesDescriptor("Rune", GoColors.CHAR),
            AttributesDescriptor("Number", GoColors.NUMBER),
            AttributesDescriptor("Operator", GoColors.OPERATOR),
            AttributesDescriptor("Braces and operators//Parentheses", GoColors.PARENTHESES),
            AttributesDescriptor("Braces and operators//Braces", GoColors.BRACES),
            AttributesDescriptor("Braces and operators//Brackets", GoColors.BRACKETS),
            AttributesDescriptor("Braces and operators//Comma", GoColors.COMMA),
            AttributesDescriptor("Braces and operators//Semicolon", GoColors.SEMICOLON),
            AttributesDescriptor("Braces and operators//Dot", GoColors.DOT),
            AttributesDescriptor("Bad character", GoColors.BAD_CHARACTER),
        )
    }
}
