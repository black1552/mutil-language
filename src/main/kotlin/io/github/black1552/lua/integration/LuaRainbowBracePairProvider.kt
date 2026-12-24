package io.github.black1552.lua.integration

import com.github.izhangzhihao.rainbow.brackets.provider.BracePairProvider
import com.intellij.lang.BracePair
import io.github.black1552.lua.LuaTokenTypes

/**
 * 可选的 Rainbow Brackets Lite 集成（仅当安装了该插件时才会加载）。
 *
 * 为 Lua 提供 `()`、`[]`、`{}` 三类括号对（函数调用、索引/表构造器、代码块），
 * 让 Rainbow 能为 Lua 文件中的括号着色。
 */
class LuaRainbowBracePairProvider : BracePairProvider {

    override fun pairs(): List<BracePair> = PAIRS

    override fun blackList(): List<BracePair> = emptyList()

    private companion object {
        val PAIRS: List<BracePair> = listOf(
            BracePair(LuaTokenTypes.LPAREN, LuaTokenTypes.RPAREN, false),
            BracePair(LuaTokenTypes.LBRACKET, LuaTokenTypes.RBRACKET, false),
            BracePair(LuaTokenTypes.LBRACE, LuaTokenTypes.RBRACE, false),
        )
    }
}
