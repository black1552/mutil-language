package io.github.black1552.golang.run

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.openapi.util.Ref
import com.intellij.psi.PsiElement

/**
 * Turns "Run 'main'" in the gutter or the context menu into a real configuration, so the
 * gutter icons have something to invoke and the result is editable afterwards.
 */
class GoRunConfigurationProducer : LazyRunConfigurationProducer<GoRunConfiguration>() {

    override fun getConfigurationFactory(): ConfigurationFactory =
        GoRunConfigurationType.getInstance().configurationFactories.first()

    override fun setupConfigurationFromContext(
        configuration: GoRunConfiguration,
        context: ConfigurationContext,
        sourceElement: Ref<PsiElement>,
    ): Boolean {
        val element = sourceElement.get() ?: return false
        val runnable = runnableAt(element) ?: return false

        configuration.command = runnable.command
        configuration.target = "."
        configuration.workingDirectory = runnable.directory
        configuration.goFlags = runnable.goFlags
        configuration.name = when (runnable.command) {
            GoCommand.TEST -> runnable.suggestedName
            else -> "go run ${runnable.suggestedName}"
        }
        return true
    }

    override fun isConfigurationFromContext(
        configuration: GoRunConfiguration,
        context: ConfigurationContext,
    ): Boolean {
        val element = context.psiLocation ?: return false
        val runnable = runnableAt(element) ?: return false
        return configuration.command == runnable.command &&
            configuration.workingDirectory == runnable.directory &&
            configuration.goFlags == runnable.goFlags
    }
}
