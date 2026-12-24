package io.github.black1552.vue

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import javax.swing.Icon

/**
 * Settings | Editor | Color Scheme | Vue 页面，让用户可以单独调整 Vue 模板/脚本/样式的配色键。
 * 插件中由 `colorSettingsPage` 扩展点注册。
 */
class VueColorSettingsPage : ColorSettingsPage {

    override fun getIcon(): Icon = VueIcons.FILE

    override fun getHighlighter(): SyntaxHighlighter = VueSyntaxHighlighter()

    override fun getDemoText(): String = """
        <template>
          <!-- 模板注释 -->
          <div class="card" :title="title" @click="increment">
            <h2>{{ heading }}</h2>
            <p v-if="visible">Count: {{ count }}</p>
          </div>
        </template>

        <script setup lang="ts">
        import { computed, ref } from 'vue'

        const count = ref(0)
        const visible = true
        const heading = computed(() => 'Vue ' + count.value)

        function increment(): void {
          count.value += 1
        }
        </script>

        <style scoped>
        .card {
          color: #41b883;
          padding: 12px;
          font-size: 14px;
        }
        </style>
    """.trimIndent()

    override fun getAdditionalHighlightingTagToDescriptorMap(): MutableMap<String, TextAttributesKey>? = null

    override fun getAttributeDescriptors(): Array<AttributesDescriptor> = DESCRIPTORS

    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY

    override fun getDisplayName(): String = "Vue"

    private companion object {
        val DESCRIPTORS: Array<AttributesDescriptor> = arrayOf(
            AttributesDescriptor("Tag name", VueColors.TAG_NAME),
            AttributesDescriptor("Attribute name", VueColors.ATTRIBUTE),
            AttributesDescriptor("Attribute value", VueColors.ATTRIBUTE_VALUE),
            AttributesDescriptor("Tag delimiter", VueColors.TAG_DELIMITER),
            AttributesDescriptor("Component", VueColors.COMPONENT),
            AttributesDescriptor("Function", VueColors.FUNCTION),
            AttributesDescriptor("Method", VueColors.METHOD),
            AttributesDescriptor("Variable / constant", VueColors.VARIABLE),
            AttributesDescriptor("Parameter", VueColors.PARAMETER),
            AttributesDescriptor("Property", VueColors.PROPERTY),
            AttributesDescriptor("Type", VueColors.TYPE),
            AttributesDescriptor("Enum member", VueColors.ENUM_MEMBER),
            AttributesDescriptor("Interpolation", VueColors.INTERPOLATION),
            AttributesDescriptor("Keyword", VueColors.KEYWORD),
            AttributesDescriptor("Constant", VueColors.CONSTANT),
            AttributesDescriptor("String", VueColors.STRING),
            AttributesDescriptor("Number", VueColors.NUMBER),
            AttributesDescriptor("Identifier", VueColors.IDENTIFIER),
            AttributesDescriptor("Comments//Line comment", VueColors.LINE_COMMENT),
            AttributesDescriptor("Comments//Block comment", VueColors.BLOCK_COMMENT),
            AttributesDescriptor("Comments//HTML comment", VueColors.HTML_COMMENT),
            AttributesDescriptor("Operator", VueColors.OPERATOR),
            AttributesDescriptor("Braces", VueColors.BRACES),
            AttributesDescriptor("Parentheses", VueColors.PARENS),
            AttributesDescriptor("Brackets", VueColors.BRACKETS),
            AttributesDescriptor("Comma", VueColors.COMMA),
            AttributesDescriptor("Semicolon", VueColors.SEMICOLON),
            AttributesDescriptor("Dot", VueColors.DOT),
        )
    }
}
