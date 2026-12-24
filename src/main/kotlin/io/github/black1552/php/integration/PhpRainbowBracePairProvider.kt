package io.github.black1552.php.integration

import com.github.izhangzhihao.rainbow.brackets.provider.BracePairProvider
import com.intellij.lang.BracePair
import io.github.black1552.php.PhpTokenTypes

/**
 * 可选的 Rainbow Brackets Lite 集成（仅当安装了该插件时才加载）。
 *
 * Rainbow 自带的 PHP 支持仅在存在 JetBrains 的 PHP 插件时才会提供
 * （`php-brackets.xml` 是 Rainbow 的可选依赖配置）。在没有该插件的
 * 统一版/免费版 IDE 中，这个提供者让 Rainbow 能为本插件处理的 PHP 文件
 * 中的括号着色。[io.github.black1552.lang.BracketNestingParser] 中的解析器提供
 * Rainbow 用来计算层级所需的嵌套 PSI 节点。
 */
class PhpRainbowBracePairProvider : BracePairProvider {

    override fun pairs(): List<BracePair> = PAIRS

    override fun blackList(): List<BracePair> = emptyList()

    private companion object {
        val PAIRS: List<BracePair> = listOf(
            BracePair(PhpTokenTypes.LPAREN, PhpTokenTypes.RPAREN, false),
            BracePair(PhpTokenTypes.LBRACKET, PhpTokenTypes.RBRACKET, false),
            BracePair(PhpTokenTypes.LBRACE, PhpTokenTypes.RBRACE, false),
        )
    }
}
