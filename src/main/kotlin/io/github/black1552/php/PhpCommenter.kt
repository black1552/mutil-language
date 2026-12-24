package io.github.black1552.php

import com.intellij.lang.Commenter

/**
 * PHP 注释切换：行注释使用 `//` 和 `#`，块注释使用 `/* ... */`。
 *
 * 平台的 Commenter API 区分一个“推荐”行前缀（[getLineCommentPrefix]）
 * 和完整列表（[getLineCommentPrefixes]）；PHP 同时有 `//` 和 `#`，
 * 两者都注册意味着对采用 `#` 风格注释的行按 Ctrl+/ 时会保留该风格，
 * 而不会把文件切换成 `//`。
 */
class PhpCommenter : Commenter {

    override fun getLineCommentPrefix(): String = "//"

    override fun getLineCommentPrefixes(): List<String> = listOf("//", "#")

    override fun getBlockCommentPrefix(): String = "/*"

    override fun getBlockCommentSuffix(): String = "*/"

    override fun getCommentedBlockCommentPrefix(): String? = null

    override fun getCommentedBlockCommentSuffix(): String? = null
}
