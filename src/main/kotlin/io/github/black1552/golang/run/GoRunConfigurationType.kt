package io.github.black1552.golang.run

import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.ConfigurationType
import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.openapi.project.Project
import io.github.black1552.golang.lang.GoIcons
import javax.swing.Icon

/**
 * The `go` subcommands worth a run configuration. Everything else is better served by a
 * terminal, so the list is deliberately short.
 */
enum class GoCommand(
    val subcommand: String,
    val displayName: String,
    /** `go run`/`go test` accept arguments after the package; `go build`/`go vet` do not. */
    val takesProgramArguments: Boolean,
    /** Fixed flags inserted between the subcommand and the target (e.g. `-cover`). */
    val defaultFlags: String = "",
) {
    RUN("run", "go run", true),
    BUILD("build", "go build", false),
    TEST("test", "go test", true),
    TEST_COVER("test", "go test -cover", true, "-cover"),
    VET("vet", "go vet", false),
    ;

    override fun toString(): String = displayName
}

class GoRunConfigurationType : ConfigurationType {

    override fun getDisplayName(): String = "Go"

    override fun getConfigurationTypeDescription(): String =
        "Run go run, go build, go test and go vet"

    override fun getIcon(): Icon = GoIcons.FILE

    override fun getId(): String = ID

    override fun getConfigurationFactories(): Array<ConfigurationFactory> =
        arrayOf(GoRunConfigurationFactory(this))

    companion object {
        const val ID: String = "GoLanguageHelperRunConfiguration"

        fun getInstance(): GoRunConfigurationType =
            ConfigurationTypeUtil.findConfigurationType(GoRunConfigurationType::class.java)
    }
}

class GoRunConfigurationFactory(type: ConfigurationType) : ConfigurationFactory(type) {

    override fun getId(): String = "Go"

    override fun getName(): String = "Go"

    override fun createTemplateConfiguration(project: Project): RunConfiguration =
        GoRunConfiguration(project, this, "Go")
}
