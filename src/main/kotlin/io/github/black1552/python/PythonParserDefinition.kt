package io.github.black1552.python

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

/** Python 的 PSI 文件；其下的树按括号嵌套，除此之外是扁平的。 */
class PythonPsiFile(
    viewProvider: FileViewProvider,
    private val type: FileType,
) : PsiFileBase(viewProvider, PythonLanguage) {

    override fun getFileType(): FileType = type

    override fun toString(): String = type.name
}

/**
 * 自身不带 Python 语法的解析器定义。
 *
 * 结构、导航、类型和错误由 basedpyright / pyright 通过 LSP 提供。
 * PSI 存在只是为了给平台一个载体，用来挂载词法分析器、注释器、括号匹配器、
 * Rainbow Brackets 和 LSP 功能——与 PHP
 * （[io.github.black1552.php.PhpParserDefinition]）以及插件中 Go 部分的设计相同。
 */
class PythonParserDefinition : ParserDefinition {

    override fun createLexer(project: Project?): Lexer = PythonLexer()

    override fun createParser(project: Project?): PsiParser = BracketNestingParser(
        mapOf(
            PythonTokenTypes.LPAREN to PythonTokenTypes.RPAREN,
            PythonTokenTypes.LBRACKET to PythonTokenTypes.RBRACKET,
            PythonTokenTypes.LBRACE to PythonTokenTypes.RBRACE,
        ),
        PythonTokenTypes.PAIR,
    )

    override fun getFileNodeType(): IFileElementType = PythonTokenTypes.FILE

    override fun getWhitespaceTokens(): TokenSet = TokenSet.create(TokenType.WHITE_SPACE)

    override fun getCommentTokens(): TokenSet = PythonTokenTypes.COMMENTS

    override fun getStringLiteralElements(): TokenSet = PythonTokenTypes.STRINGS

    override fun createElement(node: ASTNode): PsiElement = ASTWrapperPsiElement(node)

    override fun createFile(viewProvider: FileViewProvider): PsiFile =
        PythonPsiFile(viewProvider, PythonFileType)
}
