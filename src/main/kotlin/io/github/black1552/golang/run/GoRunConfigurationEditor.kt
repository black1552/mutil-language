package io.github.black1552.golang.run

import com.intellij.execution.configuration.EnvironmentVariablesData
import com.intellij.execution.configuration.EnvironmentVariablesTextFieldWithBrowseButton
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.COLUMNS_LARGE
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.columns
import com.intellij.ui.dsl.builder.panel
import javax.swing.JComponent

class GoRunConfigurationEditor : SettingsEditor<GoRunConfiguration>() {

    private var command: GoCommand = GoCommand.RUN
    private var target: String = "."
    private var workingDirectory: String = ""
    private var goFlags: String = ""
    private var programArguments: String = ""
    // 无参构造函数已弃用；它唯一的行为就是传入一个 null 项目。
    private val envField = EnvironmentVariablesTextFieldWithBrowseButton(null)

    private val form: DialogPanel = panel {
        row("Command:") {
            comboBox(GoCommand.entries.toList())
                .bindItem({ command }, { command = it ?: GoCommand.RUN })
        }

        row("Package or file:") {
            textField()
                .bindText({ target }, { target = it })
                .columns(COLUMNS_LARGE)
        }.rowComment("A package pattern or a file: <code>.</code>, <code>./...</code>, <code>./cmd/app</code>, <code>main.go</code>.")

        row("Working directory:") {
            textField()
                .bindText({ workingDirectory }, { workingDirectory = it })
                .columns(COLUMNS_LARGE)
        }.rowComment("Leave empty to use the directory holding <code>go.mod</code>.")

        row("go flags:") {
            textField()
                .bindText({ goFlags }, { goFlags = it })
                .columns(COLUMNS_LARGE)
        }.rowComment("Passed before the package, for example <code>-v</code>, <code>-race</code> or <code>-run TestFoo</code>.")

        row("Program arguments:") {
            textField()
                .bindText({ programArguments }, { programArguments = it })
                .columns(COLUMNS_LARGE)
        }.rowComment("Passed after the package. Ignored by <code>go build</code> and <code>go vet</code>.")

        row("Environment variables:") {
            cell(envField).align(AlignX.FILL)
        }
    }

    override fun createEditor(): JComponent = form

    override fun resetEditorFrom(configuration: GoRunConfiguration) {
        command = configuration.command
        target = configuration.target
        workingDirectory = configuration.workingDirectory
        goFlags = configuration.goFlags
        programArguments = configuration.programArguments
        envField.data = configuration.envData
        form.reset()
    }

    override fun applyEditorTo(configuration: GoRunConfiguration) {
        form.apply()
        configuration.command = command
        configuration.target = target
        configuration.workingDirectory = workingDirectory
        configuration.goFlags = goFlags
        configuration.programArguments = programArguments
        configuration.envData = envField.data ?: EnvironmentVariablesData.DEFAULT
    }
}
