package io.github.black1552.golang.editor

import com.intellij.psi.ElementDescriptionLocation
import com.intellij.psi.ElementDescriptionProvider
import com.intellij.psi.PsiElement
import com.intellij.usageView.UsageViewTypeLocation
import io.github.black1552.golang.lang.GoLanguage

/**
 * Titles the usages popup "Type Task" rather than "LSP Usage Triggered Psi Element Task".
 *
 * The element the popup is opened on is LSP4IJ's synthetic `LSPUsageTriggeredPsiElement`.
 * LSP4IJ's own description provider is registered `order="last"` and returns nothing for the
 * type slot, so the platform falls back to humanising that class name - which is what shows.
 *
 * Only the element's file and offset are used, both public, so this does not depend on LSP4IJ
 * internals: any element sitting on a Go declaration name gets titled by what it declares, and
 * everything else falls through to whoever would have answered anyway.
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
