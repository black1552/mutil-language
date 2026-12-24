package io.github.black1552.golang.editor

import com.intellij.psi.ElementDescriptionLocation
import com.intellij.psi.ElementDescriptionProvider
import com.intellij.psi.PsiElement
import com.intellij.usageView.UsageViewTypeLocation
import io.github.black1552.golang.lang.GoLanguage

/**
 * 把用法弹窗的标题设为“Type Task”，而不是“LSP Usage Triggered Psi Element Task”。
 *
 * 弹窗打开时所在的元素是 LSP4IJ 合成的 `LSPUsageTriggeredPsiElement`。
 * LSP4IJ 自带的描述提供者注册为 `order="last"`，且对类型槽位返回空，
 * 于是平台回退为将该类名人性化显示——这就是实际看到的内容。
 *
 * 这里只用到元素的文件和偏移量，二者都是公开的，因此不依赖 LSP4IJ 内部实现：
 * 任何位于 Go 声明名称上的元素都会按其声明内容获得标题，其他所有元素
 * 仍交由原本会处理它们的提供者。
 */
class GoUsageTypeDescriptionProvider : ElementDescriptionProvider {

    override fun getElementDescription(
        element: PsiElement,
        location: ElementDescriptionLocation,
    ): String? {
        if (location !is UsageViewTypeLocation) return null

        val file = element.containingFile ?: return null
        if (file.language != GoLanguage) return null

        val leaf = file.findElementAt(element.textOffset) ?: return null
        return GoDeclarations.kindAt(leaf)?.displayName
    }
}
