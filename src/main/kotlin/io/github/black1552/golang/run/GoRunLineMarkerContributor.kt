package io.github.black1552.golang.run

import com.intellij.execution.lineMarker.ExecutorAction
import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.icons.AllIcons
import com.intellij.psi.PsiElement

/** 出现在 `func main()` 和每个测试函数旁边的绿色箭头。 */
class GoRunLineMarkerContributor : RunLineMarkerContributor() {

    override fun getInfo(element: PsiElement): Info? {
        val runnable = runnableAt(element) ?: return null
        return Info(
            AllIcons.RunConfigurations.TestState.Run,
            ExecutorAction.getActions(0),
        ) { "${runnable.command.displayName} ${runnable.functionName}" }
    }
}
