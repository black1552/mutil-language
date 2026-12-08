package io.github.black1552.golang.codestyle

import com.intellij.application.options.IndentOptionsEditor
import com.intellij.lang.Language
import com.intellij.psi.codeStyle.CodeStyleSettingsCustomizable
import com.intellij.psi.codeStyle.CommonCodeStyleSettings
import com.intellij.psi.codeStyle.LanguageCodeStyleSettingsProvider
import io.github.black1552.golang.lang.GoLanguage

/**
 * Contributes **Settings | Editor | Code Style | Go**.
 *
 * Go's canonical formatting is gofmt, which is opinionated about tabs and spacing; the
 * indentation options here are what the plugin's formatter (and the editor) use when gofmt is
 * not available or when the user explicitly chooses spaces. The rest of the page exposes the
 * standard spacing / wrapping / blank-line options from the platform's common code style model.
 */
class GoLanguageCodeStyleSettingsProvider : LanguageCodeStyleSettingsProvider() {

    override fun getLanguage(): Language = GoLanguage

    override fun getCodeSample(settingsType: SettingsType): String = SAMPLE

    override fun getIndentOptionsEditor(): IndentOptionsEditor = IndentOptionsEditor()

    override fun customizeDefaults(
        commonSettings: CommonCodeStyleSettings,
        indentOptions: CommonCodeStyleSettings.IndentOptions,
    ) {
        // Go is written with tabs; gofmt re-emits tabs. Continuation lines align at 8.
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
            // The indentation fields come from the IndentOptionsEditor.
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
