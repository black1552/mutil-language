package io.github.black1552.golang.templates

import com.intellij.codeInsight.template.TemplateContextType
import com.intellij.psi.PsiFile
import io.github.black1552.golang.lang.GoDialect

/**
 * The live template context for Go files, so the templates shipped in
 * `liveTemplates/Go.xml` are offered in `.go`, `go.mod` and `go.work` files only.
 */
class GoTemplateContextType : TemplateContextType("GO", "Go") {

    override fun isInContext(file: PsiFile, offset: Int): Boolean = file.language is GoDialect
}
