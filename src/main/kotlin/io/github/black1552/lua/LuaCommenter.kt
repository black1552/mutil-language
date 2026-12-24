package io.github.black1552.lua

import com.intellij.lang.Commenter

/**
 * Lua 的注释切换：行注释使用 `--`，块注释使用 `--[[ ... ]]`。
 *
 * 两种形式都是 Lua 中真正的注释。块注释的后缀就是普通的 `]]`，前缀是 `--[[`，
 * 因此对选中内容按下 Ctrl+Shift+/ 会将其包裹为长注释；
 * 文本中包含 `]]` 的长注释需要使用更高的括号级别（`--[=[ ... ]=]`），这种情况留给用户自行处理。
 */
class LuaCommenter : Commenter {

    override fun getLineCommentPrefix(): String = "--"

    override fun getBlockCommentPrefix(): String = "--[["

    override fun getBlockCommentSuffix(): String = "]]"

    override fun getCommentedBlockCommentPrefix(): String? = null

    override fun getCommentedBlockCommentSuffix(): String? = null
}
