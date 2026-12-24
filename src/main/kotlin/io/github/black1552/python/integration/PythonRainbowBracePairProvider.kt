package io.github.black1552.python.integration

import com.github.izhangzhihao.rainbow.brackets.provider.BracePairProvider
import com.intellij.lang.BracePair
import io.github.black1552.python.PythonTokenTypes

/**
 * 可选的 Rainbow Brackets Lite 集成（仅当安装了该插件时才会加载）。
 *
 * 为 Python 提供 `()`、`[]`、`{}` 三类括号对，让 Rainbow 能为 Python 的调用、列表、
 * 字典、集合与推导式中的括号着色。[io.github.black1552.lang.BracketNestingParser]
 * 生成的嵌套 PSI 节点供 Rainbow 计算括号层级。
 */
class PythonRainbowBracePairProvider : BracePairProvider {

    override fun pairs(): List<BracePair> = PAIRS

    override fun blackList(): List<BracePair> = emptyList()

    private companion object {
        val PAIRS: List<BracePair> = listOf(
            BracePair(PythonTokenTypes.LPAREN, PythonTokenTypes.RPAREN, false),
            BracePair(PythonTokenTypes.LBRACKET, PythonTokenTypes.RBRACKET, false),
            BracePair(PythonTokenTypes.LBRACE, PythonTokenTypes.RBRACE, false),
        )
    }
}
