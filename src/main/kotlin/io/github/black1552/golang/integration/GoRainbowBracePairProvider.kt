package io.github.black1552.golang.integration

import com.github.izhangzhihao.rainbow.brackets.provider.BracePairProvider
import com.intellij.lang.BracePair
import io.github.black1552.golang.lang.GoLanguage

/**
 * 可选的 Rainbow Brackets Lite 集成（仅当安装了该插件时才会加载）。
 *
 * Rainbow 通过自己的 `bracePairProvider` 扩展点为语言解析括号对。若没有提供者，
 * 它就无法为不认识的语言给括号着色，这也是本插件引入 Go 语言后 Go 文件曾看起来
 * 毫无颜色的原因。配套的解析器
 * （[io.github.black1552.lang.BracketNestingParser]）会生成 Rainbow 计算嵌套层级
 * 所需的嵌套 PSI 节点。
 */
class GoRainbowBracePairProvider : BracePairProvider {

    override fun pairs(): List<BracePair> = PAIRS

    override fun blackList(): List<BracePair> = emptyList()

    private companion object {
        val PAIRS: List<BracePair> = listOf(
            BracePair(GoLanguage.tokens.LPAREN, GoLanguage.tokens.RPAREN, false),
            BracePair(GoLanguage.tokens.LBRACKET, GoLanguage.tokens.RBRACKET, false),
            BracePair(GoLanguage.tokens.LBRACE, GoLanguage.tokens.RBRACE, false),
        )
    }
}
