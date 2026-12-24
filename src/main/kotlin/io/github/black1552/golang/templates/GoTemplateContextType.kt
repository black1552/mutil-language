package io.github.black1552.golang.templates

import com.intellij.codeInsight.template.TemplateActionContext
import com.intellij.codeInsight.template.TemplateContextType
import io.github.black1552.golang.lang.GoDialect

/**
 * Go 文件的实时模板上下文，使 `liveTemplates/Go.xml` 中随插件提供的模板
 * 只在 `.go`、`go.mod` 和 `go.work` 文件中出现。
 *
 * 上下文 id（`GO`）和基础上下文来自 `plugin.xml` 中的 `liveTemplateContext`
 * 注册；构造函数参数是显示名称。
 */
class GoTemplateContextType : TemplateContextType("Go") {

    override fun isInContext(context: TemplateActionContext): Boolean = context.file.language is GoDialect
}
