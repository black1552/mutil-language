package io.github.black1552.python

import com.intellij.lang.Commenter

/**
 * Python 注释切换：行注释使用 `#`。
 *
 * Python 没有块注释语法。三引号字符串是注释掉一段代码的惯用方式，也是
 * 插件词法分析器会高亮为 [PythonTokenTypes.TRIPLE_QUOTED_STRING] 的内容，
 * 因此块注释操作会用 `""" ... """` 包裹选区。对 Python 解释器而言它们仍然
 * 是字符串；这只是编辑器提供的便利，而非语义上的注释。
 */
class PythonCommenter : Commenter {

    override fun getLineCommentPrefix(): String = "#"

    override fun getBlockCommentPrefix(): String = "\"\"\""

    override fun getBlockCommentSuffix(): String = "\"\"\""

    override fun getCommentedBlockCommentPrefix(): String? = null

    override fun getCommentedBlockCommentSuffix(): String? = null
}
