package io.github.black1552.php.codestyle

import com.intellij.application.options.IndentOptionsEditor
import com.intellij.lang.Language
import com.intellij.psi.codeStyle.CodeStyleSettingsCustomizable
import com.intellij.psi.codeStyle.CommonCodeStyleSettings
import com.intellij.psi.codeStyle.LanguageCodeStyleSettingsProvider
import io.github.black1552.php.PhpLanguage

/**
 * 贡献 **Settings | Editor | Code Style | PHP**。
 *
 * 默认值遵循 PSR-12：每级四个空格、不使用制表符、switch 的 case 缩进。
 * 缩进选项会提供给插件的 PHP 格式化器，用于 “Reformat Code”
 * （这里没有类似 gofmt 的格式化器；平台本身也没有原生的 PHP 格式化器）。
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
