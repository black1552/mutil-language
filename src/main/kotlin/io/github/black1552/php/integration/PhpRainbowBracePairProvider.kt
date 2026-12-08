package io.github.black1552.php.integration

import com.github.izhangzhihao.rainbow.brackets.provider.BracePairProvider
import com.intellij.lang.BracePair
import io.github.black1552.php.PhpTokenTypes

/**
 * Optional Rainbow Brackets Lite integration (loaded only when that plugin is installed).
 *
 * Rainbow's own PHP support is contributed only when JetBrains' PHP plugin is present
 * (`php-brackets.xml` is an optional dependency config of Rainbow). In the unified/free IDE
 * that plugin is absent, so this provider lets Rainbow colour brackets in the PHP files
 * from this plugin. The parser in [io.github.black1552.lang.BracketNestingParser] provides
 * the nested PSI nodes Rainbow uses to compute levels.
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
