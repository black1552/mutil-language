package io.github.black1552.golang.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.util.xmlb.XmlSerializerUtil

/**
 * 应用级设置。所有项都有可用的默认值，因此只要 `gopls` 在 PATH 或 GOPATH/bin 中，
 * 全新安装无需任何配置。
 */
@Service(Service.Level.APP)
@State(name = "GoLanguageHelper", storages = [Storage("go-language-helper.xml")])
class GoSettings : PersistentStateComponent<GoSettings> {

    /** gopls 语言服务器的总开关。 */
    var enabled: Boolean = true

    /** gopls 的绝对路径。留空表示“自动发现”。 */
    var goplsPath: String = ""

    /** go 可执行文件的绝对路径。留空表示“自动发现”。 */
    var goPath: String = ""

    /** 传给 gopls 的额外命令行参数，以空格分隔。 */
    var goplsArguments: String = ""

    // ---- gopls 选项（通过 workspace/configuration 发送） ----
    var staticcheck: Boolean = false
    var gofumpt: Boolean = false
    var usePlaceholders: Boolean = true
    var completeUnimported: Boolean = true
    var semanticTokens: Boolean = true
    /**
     * 默认开启：`:=` 绑定的推断类型、复合字面量条目填充的字段、位置参数绑定到的名称。
     * 由于本插件没有自己的编译器前端，这是把这些信息显示在屏幕上的唯一方式。
     */
    var inlayHints: Boolean = true

    /**
     * 将 gopls 的错误响应路由到 LSP 控制台，而不是每个错误都弹出一个气泡通知。
     *
     * 否则，只要 `builtin.go` 保持打开（这是一个 gopls 没有元数据的伪包），
     * 导航进入其中后，每个功能请求都会产生一个气泡通知。
     */
    var reportGoplsErrorsInLog: Boolean = true

    /** 在 [reportGoplsErrorsInLog] 被推送到 LSP4IJ 后设置，确保只应用一次。 */
    var goplsErrorReportingApplied: Boolean = false

    /** 合并到生成的 gopls 设置对象中（并覆盖其中对应值）的原始 JSON。 */
    var customSettingsJson: String = ""

    /** 在用户要求不再提醒 gopls 缺失后设置。 */
    var suppressMissingGoplsWarning: Boolean = false

    /**
     * 首次运行时关闭 LSP4IJ 的“*.go 文件有语言服务器支持”横幅。
     *
     * 该横幅会提议根据 LSP4IJ 的模板构建一个 gopls 服务器，这与本插件已经在运行的
     * 服务器重复，并且在 gopls 不在 PATH 上的机器上会失败。LSP4IJ 无法判断这一
     * 建议是多余的：它只识别由自己模板创建的服务器，从不识别插件贡献的服务器。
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
