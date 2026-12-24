package io.github.black1552.python

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import javax.swing.Icon

/**
 * 本插件提供的 Python 语言。
 *
 * 该 id 刻意取作 "MultiPython" 而不是 "Python"：官方 Python 插件
 * （PyCharm、DataSpell 等）注册了 id 为 "Python" 的语言，同一个 IDE 中若
 * 有两个同 id 的 Language 实例，平台会在每次解析器/高亮器注册时任意挑选
 * 其中一个。保留自己的 id 可以让本插件与官方 Python 插件共存：在安装了
 * 官方 Python 插件时，原生 Python 文件类型会接管 .py 文件，而我们的语言
 * 保持未使用；在不支持 Python 的 IDE 中，则由我们的文件类型和语言被选中。
 * plugin.xml 在文件类型、解析器定义、注释器、括号匹配器、折叠、结构视图、
 * 参数信息、调用层级和代码块注册中都以 `language="MultiPython"` 引用该 id，
 * 而 LSP4IJ 的 `languageMapping` 会把同一个 id 解析到
 * `python-language-server` 服务器（LSP languageId 为 "python"）。
 */
object PythonLanguage : Language("MultiPython") {

    override fun getDisplayName(): String = "Python"

    private fun readResolve(): Any = PythonLanguage
}

/** 供 Python 相关贡献共用的图标，集中放在一处，避免代码与资源不一致。 */
object PythonIcons {

    @JvmField
    val FILE: Icon = IconLoader.getIcon("/icons/python.svg", PythonIcons::class.java)
}

/**
 * `.py` / `.pyi` / `.pyw` 文件类型。plugin.xml 声明了全部三种扩展名；
 * [getDefaultExtension] 只是平台在必须自行选择时使用的回退值。
 */
object PythonFileType : LanguageFileType(PythonLanguage) {

    override fun getName(): String = "Python (Multi Language)"

    override fun getDescription(): String = "Python source file"

    override fun getDefaultExtension(): String = "py"

    override fun getIcon(): Icon = PythonIcons.FILE
}
