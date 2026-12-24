package io.github.black1552.golang.codestyle

import com.intellij.application.options.IndentOptionsEditor
import com.intellij.lang.Language
import com.intellij.psi.codeStyle.CodeStyleSettingsCustomizable
import com.intellij.psi.codeStyle.CommonCodeStyleSettings
import com.intellij.psi.codeStyle.LanguageCodeStyleSettingsProvider
import io.github.black1552.golang.lang.GoLanguage

/**
 * 提供 **Settings | Editor | Code Style | Go** 设置页。
 *
 * Go 的规范格式是 gofmt，它对制表符和空格有固定偏好；当 gofmt 不可用或用户
 * 明确选择空格时，这里的缩进选项就是插件格式化器（以及编辑器）所采用的设置。
 * 该页面的其余部分则提供平台通用代码样式模型中的标准空格 / 换行 /
 * 空行选项。
 */
class GoLanguageCodeStyleSettingsProvider : LanguageCodeStyleSettingsProvider() {

    override fun getLanguage(): Language = GoLanguage

    override fun getCodeSample(settingsType: SettingsType): String = SAMPLE

    override fun getIndentOptionsEditor(): IndentOptionsEditor = IndentOptionsEditor()

    override fun customizeDefaults(
        commonSettings: CommonCodeStyleSettings,
        indentOptions: CommonCodeStyleSettings.IndentOptions,
    ) {
        // Go 使用制表符书写；gofmt 也会重新输出制表符。续行按 8 列对齐。
        indentOptions.INDENT_SIZE = 4
        indentOptions.TAB_SIZE = 4
        indentOptions.CONTINUATION_INDENT_SIZE = 8
        indentOptions.USE_TAB_CHARACTER = true
        indentOptions.KEEP_INDENTS_ON_EMPTY_LINES = true
        commonSettings.INDENT_CASE_FROM_SWITCH = false
        commonSettings.ALIGN_MULTILINE_PARAMETERS = false
    }

    override fun customizeSettings(
        customizable: CodeStyleSettingsCustomizable,
        settingsType: SettingsType,
    ) {
        when (settingsType) {
            // 缩进字段来自 IndentOptionsEditor。
            SettingsType.INDENT_SETTINGS -> Unit
            else -> customizable.showAllStandardOptions()
        }
    }

    private companion object {
        val SAMPLE = """
            package main

            import (
                "fmt"
                "strings"
            )

            type Greeter struct {
                Name string
                Age  int
            }

            func (g *Greeter) Greet(prefix string) string {
                if strings.TrimSpace(prefix) == "" {
                    return g.Name
                }
                switch g.Age {
                case 0:
                    return prefix + " " + g.Name
                default:
                    return fmt.Sprintf("%s %s (%d)", prefix, g.Name, g.Age)
                }
            }

            func main() {
                g := &Greeter{Name: "Go", Age: 1}
                for i := 0; i < 3; i++ {
                    fmt.Println(g.Greet(strings.Repeat("!", i+1)))
                }
            }
        """.trimIndent()
    }
}
