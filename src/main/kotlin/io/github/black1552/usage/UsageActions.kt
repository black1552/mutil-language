package io.github.black1552.usage

import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.ActionUiKind
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.editor.Editor

/**
 * 打开 [offset] 处声明的用法弹窗。
 *
 * 先把编辑器光标移到声明处（LSP4IJ 的引用操作会读取光标位置），然后执行第一个可用的操作：
 * LSP4IJ 的 `LSP.GotoReference`（仅查找引用，由 gopls 应答）、平台的 `ShowUsages`，
 * 最后是 `FindUsages`。
 *
 * `ActionUtil.performAction` + `AnActionEvent.createEvent` 是 `ActionUtil.invokeAction`
 * 的非弃用替代方案；`createFromAnAction` 已弃用并将在 2026.3 移除，因此未使用。
 */
internal object UsageActions {

    private val USAGE_ACTIONS: List<String> = listOf("LSP.GotoReference", "ShowUsages", "FindUsages")

    fun showUsages(editor: Editor, offset: Int) {
        if (editor.isDisposed) return
        editor.caretModel.moveToOffset(offset.coerceIn(0, editor.document.textLength))
        val action = USAGE_ACTIONS.firstNotNullOfOrNull { ActionManager.getInstance().getAction(it) } ?: return
        val dataContext = DataManager.getInstance().getDataContext(editor.contentComponent)
        // UNKNOWN 不是弹窗位置，因此 UI 类型为 NONE（即 invokeAction 之前计算出的值）。
        val event = AnActionEvent.createEvent(
            action,
            dataContext,
            null,
            ActionPlaces.UNKNOWN,
            ActionUiKind.NONE,
            null,
        )
        ActionUtil.performAction(action, event)
    }
}
