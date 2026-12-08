package io.github.black1552.golang.integration

import com.github.izhangzhihao.rainbow.brackets.provider.BracePairProvider
import com.intellij.lang.BracePair
import io.github.black1552.golang.lang.GoLanguage

/**
 * Optional Rainbow Brackets Lite integration (loaded only when that plugin is installed).
 *
 * Rainbow resolves bracket pairs for a language through its own `bracePairProvider`
 * extension point. Without a provider it cannot colour brackets in a language it does not
 * know, which is why Go files looked colourless once this plugin introduced the language.
 * The sibling parser ([io.github.black1552.lang.BracketNestingParser]) produces the nested
 * PSI nodes Rainbow needs to compute the nesting level.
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
