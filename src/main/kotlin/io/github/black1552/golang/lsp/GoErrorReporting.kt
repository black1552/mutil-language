package io.github.black1552.golang.lsp

import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.redhat.devtools.lsp4ij.settings.ErrorReportingKind
import com.redhat.devtools.lsp4ij.settings.LanguageServerSettings
import com.redhat.devtools.lsp4ij.settings.ProjectLanguageServerSettings
import io.github.black1552.golang.settings.GoSettings

/**
 * Sends gopls' error responses to the LSP console instead of a balloon per request.
 *
 * gopls answers with an error for any file it has no package metadata for, and the standard
 * library's `builtin.go` is permanently one of those: it is a documentation-only pseudo
 * package that belongs to no build. Opening it - which is where "go to definition" on `string`
 * or `len` lands - makes every feature request for that file fail, so one navigation produces
 * a stream of balloons for semanticTokens, inlayHint, codeLens and the rest.
 *
 * The errors are real and worth keeping, just not worth interrupting for; this is the same
 * switch as the balloon's own "Disable error reporting" link, applied once so the user is
 * never the one who has to find it.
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
            // Reuse the existing record when there is one, so trace level and debug port survive.
            val target = serverSettings.getLanguageServerSettings(GOPLS_SERVER_ID)
                ?: LanguageServerSettings.LanguageServerDefinitionSettings()
            target.errorReportingKind = ErrorReportingKind.in_log
            serverSettings.updateSettings(GOPLS_SERVER_ID, target)
            settings.goplsErrorReportingApplied = true
            LOG.info("gopls errors will be written to the LSP console instead of notifications.")
        }.onFailure {
            // LSP4IJ's settings classes carry no compatibility promise. Losing this is a
            // cosmetic regression, never a reason to break opening a Go project.
            LOG.info("Could not set gopls error reporting: " + it.message)
        }
    }
}
