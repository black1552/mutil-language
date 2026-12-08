package io.github.black1552.php

import com.intellij.lang.Commenter

/**
 * PHP comment toggling: `//` and `#` for line comments, `/* ... */` for block comments.
 *
 * The platform's Commenter API distinguishes one "recommended" line prefix
 * ([getLineCommentPrefix]) from the full list ([getLineCommentPrefixes]); PHP has both `//`
 * and `#`, and registering both means Ctrl+/ on a line whose comment style is `#` keeps
 * that style instead of switching the file to `//`.
 */
class PhpCommenter : Commenter {

    override fun getLineCommentPrefix(): String = "//"

    override fun getLineCommentPrefixes(): List<String> = listOf("//", "#")

    override fun getBlockCommentPrefix(): String = "/*"

    override fun getBlockCommentSuffix(): String = "*/"

    override fun getCommentedBlockCommentPrefix(): String? = null

    override fun getCommentedBlockCommentSuffix(): String? = null
}
