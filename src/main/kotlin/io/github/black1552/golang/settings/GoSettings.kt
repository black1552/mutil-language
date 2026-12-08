package io.github.black1552.golang.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.util.xmlb.XmlSerializerUtil

/**
 * Application level settings. Everything has a working default, so a fresh
 * install needs no configuration as long as `gopls` is on the PATH or in GOPATH/bin.
 */
@Service(Service.Level.APP)
@State(name = "GoLanguageHelper", storages = [Storage("go-language-helper.xml")])
class GoSettings : PersistentStateComponent<GoSettings> {

    /** Master switch for the gopls language server. */
    var enabled: Boolean = true

    /** Absolute path to gopls. Empty means "discover automatically". */
    var goplsPath: String = ""

    /** Absolute path to the go binary. Empty means "discover automatically". */
    var goPath: String = ""

    /** Extra command line arguments passed to gopls, space separated. */
    var goplsArguments: String = ""

    // ---- gopls options (sent via workspace/configuration) ----
    var staticcheck: Boolean = false
    var gofumpt: Boolean = false
    var usePlaceholders: Boolean = true
    var completeUnimported: Boolean = true
    var semanticTokens: Boolean = true
    /**
     * On by default: the inferred type of a `:=` binding, the field a composite literal entry
     * fills in, the name a positional argument binds to. Without a compiler front end of its
     * own, this plugin has no other way to put that information on screen.
     */
    var inlayHints: Boolean = true

    /**
     * Route gopls' error responses to the LSP console rather than a balloon each.
     *
     * Navigating into `builtin.go` - a pseudo package gopls has no metadata for - otherwise
     * produces a balloon per feature request for as long as the file stays open.
     */
    var reportGoplsErrorsInLog: Boolean = true

    /** Set once [reportGoplsErrorsInLog] has been pushed into LSP4IJ, so it is applied once. */
    var goplsErrorReportingApplied: Boolean = false

    /** Raw JSON merged into (and overriding) the generated gopls settings object. */
    var customSettingsJson: String = ""

    /** Set once the user asked not to be reminded that gopls is missing. */
    var suppressMissingGoplsWarning: Boolean = false

    /**
     * Turn off LSP4IJ's "*.go files are supported by language servers" banner on first run.
     *
     * That banner offers to build a gopls server from LSP4IJ's template, which duplicates the
     * one this plugin already runs and fails on any machine where gopls is not on the PATH.
     * LSP4IJ cannot tell the suggestion is redundant: it only recognises servers created from
     * its own templates, never ones contributed by a plugin.
     */
    var suppressLspServerSuggestions: Boolean = true

    override fun getState(): GoSettings = this

    override fun loadState(state: GoSettings) {
        XmlSerializerUtil.copyBean(state, this)
    }

    companion object {
        @JvmStatic
        fun getInstance(): GoSettings =
            ApplicationManager.getApplication().getService(GoSettings::class.java)
    }
}
