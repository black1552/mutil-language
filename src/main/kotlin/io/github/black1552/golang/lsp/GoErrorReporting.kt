package io.github.black1552.golang.lsp

import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.redhat.devtools.lsp4ij.settings.ErrorReportingKind
import com.redhat.devtools.lsp4ij.settings.LanguageServerSettings
import com.redhat.devtools.lsp4ij.settings.ProjectLanguageServerSettings
import io.github.black1552.golang.settings.GoSettings

/**
 * 将 gopls 的错误响应发送到 LSP 控制台，而不是为每个请求弹出一个气泡通知。
 *
 * 对于任何没有包元数据的文件，gopls 都会返回错误，而标准库的 `builtin.go` 始终是
 * 其中之一：它是一个仅用于文档的伪包，不属于任何构建。打开它——也就是在 `string`
 * 或 `len` 上执行“转到定义”后跳转到的位置——会使该文件的所有功能请求都失败，
 * 因此一次导航就会产生一连串针对 semanticTokens、inlayHint、codeLens 等功能的
 * 气泡通知。
 *
 * 这些错误是真实的，值得保留，但不值得为此打断用户；这与气泡通知自带的
 * “禁用错误报告”链接是同一个开关，只应用一次，
 * 用户永远不必自己去找它。
 */
internal object GoErrorReporting {

    private val LOG = logger<GoErrorReporting>()

    fun sendGoplsErrorsToLog(project: Project) {
        if (project.isDisposed) return
        val settings = GoSettings.getInstance()
        if (!settings.reportGoplsErrorsInLog) return
        if (settings.goplsErrorReportingApplied) return

        runCatching {
            val serverSettings = project.getService(ProjectLanguageServerSettings::class.java) ?: return
            // 如果已有记录就复用它，以便保留跟踪级别和调试端口。
            val target = serverSettings.getLanguageServerSettings(GOPLS_SERVER_ID)
                ?: LanguageServerSettings.LanguageServerDefinitionSettings()
            target.errorReportingKind = ErrorReportingKind.in_log
            serverSettings.updateSettings(GOPLS_SERVER_ID, target)
            settings.goplsErrorReportingApplied = true
            LOG.info("gopls errors will be written to the LSP console instead of notifications.")
        }.onFailure {
            // LSP4IJ 的设置类不提供任何兼容性承诺。失去这项功能只是外观上的退化，
            // 绝不能成为破坏 Go 项目打开流程的理由。
            LOG.info("Could not set gopls error reporting: " + it.message)
        }
    }
}
