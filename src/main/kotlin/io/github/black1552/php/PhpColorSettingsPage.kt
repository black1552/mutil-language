package io.github.black1552.php

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import javax.swing.Icon

/**
 * The PHP page under Settings | Editor | Color Scheme | PHP.
 *
 * Optional for the plugin, but without it the PHP colour keys are only visible to users who
 * edit the scheme XML by hand. plugin.xml needs one line for it:
 * `<colorSettingsPage implementation="io.github.black1552.php.PhpColorSettingsPage"/>`.
 */
class PhpColorSettingsPage : ColorSettingsPage {

    override fun getIcon(): Icon = PhpIcons.FILE

    override fun getHighlighter(): SyntaxHighlighter = PhpSyntaxHighlighter()

    override fun getDemoText(): String = """
        <?php

        declare(strict_types=1);

        namespace App\Greeting;

        // A line comment, and a hash comment.
        # This is also a line comment.

        /*
         * A block comment.
         */
        final class Greeter implements GreeterInterface
        {
            private array ${'$'}names = ['world', 'gopher'];

            public function greet(string ${'$'}name): string
            {
                return "Hello, ${'$'}name!";
            }
        }
    """.trimIndent()

    override fun getAdditionalHighlightingTagToDescriptorMap(): MutableMap<String, TextAttributesKey>? = null

    override fun getAttributeDescriptors(): Array<AttributesDescriptor> = DESCRIPTORS

    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY

    override fun getDisplayName(): String = "PHP"

    private companion object {
        val DESCRIPTORS: Array<AttributesDescriptor> = arrayOf(
            AttributesDescriptor("Comments//Line comment", PhpColors.LINE_COMMENT),
            AttributesDescriptor("Comments//Block comment", PhpColors.BLOCK_COMMENT),
            AttributesDescriptor("PHP tags", PhpColors.TAG),
            AttributesDescriptor("Keyword", PhpColors.KEYWORD),
            AttributesDescriptor("Constant", PhpColors.CONSTANT),
            AttributesDescriptor("Identifier", PhpColors.IDENTIFIER),
            AttributesDescriptor("Variable", PhpColors.VARIABLE),
            AttributesDescriptor("String//Single quoted", PhpColors.STRING),
            AttributesDescriptor("String//Double quoted", PhpColors.INTERPOLATED_STRING),
            AttributesDescriptor("Number", PhpColors.NUMBER),
            AttributesDescriptor("Operator", PhpColors.OPERATOR),
            AttributesDescriptor("Braces and operators//Parentheses", PhpColors.PARENTHESES),
            AttributesDescriptor("Braces and operators//Braces", PhpColors.BRACES),
            AttributesDescriptor("Braces and operators//Brackets", PhpColors.BRACKETS),
            AttributesDescriptor("Braces and operators//Comma", PhpColors.COMMA),
            AttributesDescriptor("Braces and operators//Semicolon", PhpColors.SEMICOLON),
            AttributesDescriptor("Braces and operators//Dot", PhpColors.DOT),
            AttributesDescriptor("Bad character", PhpColors.BAD_CHARACTER),
        )
    }
}
