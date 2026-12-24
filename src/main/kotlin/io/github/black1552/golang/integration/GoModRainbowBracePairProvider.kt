package io.github.black1552.golang.integration

import com.github.izhangzhihao.rainbow.brackets.provider.BracePairProvider
import com.intellij.lang.BracePair
import io.github.black1552.golang.lang.GoModLanguage
import io.github.black1552.golang.lang.GoWorkLanguage

/**
 * 可选的 Rainbow Brackets Lite 集成（仅当安装了该插件时才会加载）。
 *
 * `go.mod` / `go.work` 使用独立的 Go 方言 token 实例，所以需要单独的提供者；
 * 为其中的 `require (...)`、`replace (...)`、`use (...)` 等括号块着色。
 */
class GoModRainbowBracePairProvider : BracePairProvider {

    override fun pairs(): List<BracePair> = PAIRS

    override fun blackList(): List<BracePair> = emptyList()

    private companion object {
        val PAIRS: List<BracePair> = listOf(
            BracePair(GoModLanguage.tokens.LPAREN, GoModLanguage.tokens.RPAREN, false),
            BracePair(GoModLanguage.tokens.LBRACKET, GoModLanguage.tokens.RBRACKET, false),
            BracePair(GoModLanguage.tokens.LBRACE, GoModLanguage.tokens.RBRACE, false),
        )
    }
}

/** `go.work` 文件的 Rainbow 括号对提供者。 */
class GoWorkRainbowBracePairProvider : BracePairProvider {

    override fun pairs(): List<BracePair> = PAIRS

    override fun blackList(): List<BracePair> = emptyList()

    private companion object {
        val PAIRS: List<BracePair> = listOf(
            BracePair(GoWorkLanguage.tokens.LPAREN, GoWorkLanguage.tokens.RPAREN, false),
            BracePair(GoWorkLanguage.tokens.LBRACKET, GoWorkLanguage.tokens.RBRACKET, false),
            BracePair(GoWorkLanguage.tokens.LBRACE, GoWorkLanguage.tokens.RBRACE, false),
        )
    }
}
