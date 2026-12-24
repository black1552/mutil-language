package io.github.black1552.vue.integration

import com.github.izhangzhihao.rainbow.brackets.provider.BracePairProvider
import com.intellij.lang.BracePair
import io.github.black1552.vue.VueTokenTypes

/**
 * 可选的 Rainbow Brackets Lite 集成（仅当安装了该插件时才会加载）。
 *
 * 为 Vue 单文件组件提供括号对：
 *  - 模板插值 `{{ ... }}`（以及插值表达式内部的 `()`、`[]`、`{}`）；
 *  - `<script>` 中的 `()`、`[]`、`{}`；
 *  - `<style>` 中的括号。
 *
 * 模板标签 `< >` 不作为 Rainbow 括号着色，避免整段模板被当作括号层级。
 */
class VueRainbowBracePairProvider : BracePairProvider {

    override fun pairs(): List<BracePair> = PAIRS

    override fun blackList(): List<BracePair> = emptyList()

    private companion object {
        val PAIRS: List<BracePair> = listOf(
            BracePair(VueTokenTypes.LPAREN, VueTokenTypes.RPAREN, false),
            BracePair(VueTokenTypes.LBRACKET, VueTokenTypes.RBRACKET, false),
            BracePair(VueTokenTypes.LBRACE, VueTokenTypes.RBRACE, false),
            BracePair(VueTokenTypes.INTERPOLATION_OPEN, VueTokenTypes.INTERPOLATION_CLOSE, false),
        )
    }
}
