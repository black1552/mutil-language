package io.github.black1552.golang.run

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.openapi.util.Ref
import com.intellij.psi.PsiElement

/**
 * 把装订线或上下文菜单中的 "Run 'main'" 变成真正的运行配置，使装订线图标有
 * 可调用的目标，并且结果之后可以编辑。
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
