package io.github.black1552.vue

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.extapi.psi.PsiFileBase
import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.lang.PsiParser
import com.intellij.lexer.Lexer
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet
import io.github.black1552.lang.BracketNestingParser

/** Vue 的 PSI 文件；下面的树是扁平的，只按括号嵌套。 */
class VuePsiFile(
    viewProvider: FileViewProvider,
    private val type: FileType,
) : PsiFileBase(viewProvider, VueLanguage) {

    override fun getFileType(): FileType = type

    override fun toString(): String = type.name
}

/**
 * Vue 的解析器定义：不实现完整语法，只生成扁平、按括号嵌套的 PSI 树。
 *
 * 模板/脚本/样式的语义由 vue-language-server 通过 LSP 回答；这里存在的意义是让平台能把
 * 词法分析器、高亮器、注释器、括号匹配器和 LSP 相关功能挂到一个真正的 Language 上。
 */
class VueParserDefinition : ParserDefinition {

    override fun createLexer(project: Project?): Lexer = VueLexer()

    override fun createParser(project: Project?): PsiParser = BracketNestingParser(
        mapOf(
            VueTokenTypes.LPAREN to VueTokenTypes.RPAREN,
            VueTokenTypes.LBRACKET to VueTokenTypes.RBRACKET,
            VueTokenTypes.LBRACE to VueTokenTypes.RBRACE,
            VueTokenTypes.INTERPOLATION_OPEN to VueTokenTypes.INTERPOLATION_CLOSE,
        ),
        VueTokenTypes.PAIR,
    )

    override fun getFileNodeType(): IFileElementType = VueTokenTypes.FILE

    override fun getWhitespaceTokens(): TokenSet = TokenSet.create(TokenType.WHITE_SPACE)

    override fun getCommentTokens(): TokenSet = VueTokenTypes.COMMENTS

    override fun getStringLiteralElements(): TokenSet = VueTokenTypes.STRINGS

    override fun createElement(node: ASTNode): PsiElement = ASTWrapperPsiElement(node)

    override fun createFile(viewProvider: FileViewProvider): PsiFile =
        VuePsiFile(viewProvider, VueFileType)
}
