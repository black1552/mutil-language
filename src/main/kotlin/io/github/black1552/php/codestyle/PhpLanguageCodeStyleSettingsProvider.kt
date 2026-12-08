package io.github.black1552.php.codestyle

import com.intellij.application.options.IndentOptionsEditor
import com.intellij.lang.Language
import com.intellij.psi.codeStyle.CodeStyleSettingsCustomizable
import com.intellij.psi.codeStyle.CommonCodeStyleSettings
import com.intellij.psi.codeStyle.LanguageCodeStyleSettingsProvider
import io.github.black1552.php.PhpLanguage

/**
 * Contributes **Settings | Editor | Code Style | PHP**.
 *
 * Defaults follow PSR-12: four spaces per level, no tab characters, switch cases indented.
 * The indentation options feed the plugin's PHP formatter, which is used for "Reformat Code"
 * (PHP has no gofmt-like formatter here; the platform has no native PHP formatter either).
 */
class PhpLanguageCodeStyleSettingsProvider : LanguageCodeStyleSettingsProvider() {

    override fun getLanguage(): Language = PhpLanguage

    override fun getCodeSample(settingsType: SettingsType): String = SAMPLE

    override fun getIndentOptionsEditor(): IndentOptionsEditor = IndentOptionsEditor()

    override fun customizeDefaults(
        commonSettings: CommonCodeStyleSettings,
        indentOptions: CommonCodeStyleSettings.IndentOptions,
    ) {
        indentOptions.INDENT_SIZE = 4
        indentOptions.TAB_SIZE = 4
        indentOptions.CONTINUATION_INDENT_SIZE = 4
        indentOptions.USE_TAB_CHARACTER = false
        indentOptions.KEEP_INDENTS_ON_EMPTY_LINES = true
        commonSettings.INDENT_CASE_FROM_SWITCH = true
        commonSettings.ALIGN_MULTILINE_PARAMETERS = false
    }

    override fun customizeSettings(
        customizable: CodeStyleSettingsCustomizable,
        settingsType: SettingsType,
    ) {
        when (settingsType) {
            SettingsType.INDENT_SETTINGS -> Unit
            else -> customizable.showAllStandardOptions()
        }
    }

    private companion object {
        val SAMPLE = """
            <?php

            declare(strict_types=1);

            namespace App;

            final class Greeter
            {
                public function __construct(
                    private readonly string ${'$'}name,
                    private readonly int ${'$'}age = 0,
                ) {
                }

                public function greet(string ${'$'}prefix): string
                {
                    if (trim(${'$'}prefix) === '') {
                        return ${'$'}this->name;
                    }

                    return match (${'$'}this->age) {
                        0 => ${'$'}prefix . ' ' . ${'$'}this->name,
                        default => sprintf('%s %s (%d)', ${'$'}prefix, ${'$'}this->name, ${'$'}this->age),
                    };
                }
            }

            foreach ([new Greeter('PHP', 1)] as ${'$'}greeter) {
                echo ${'$'}greeter->greet('Hello') . PHP_EOL;
            }
        """.trimIndent()
    }
}
