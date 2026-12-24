package io.github.black1552.php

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

/** PHP 的 PSI 文件；其下的树被有意设计为扁平结构。 */
class PhpPsiFile(
    viewProvider: FileViewProvider,
    private val type: FileType,
) : PsiFileBase(viewProvider, PhpLanguage) {

    override fun getFileType(): FileType = type

    override fun toString(): String = type.name
}

/**
 * 每个文件只生成一个扁平节点的解析器定义。
 *
 * 插件刻意不提供 PHP 语法：结构、导航、类型和错误均由 phpactor 通过 LSP 提供。
 * PSI 的存在只是为了给平台一个载体，用来挂载词法分析器、注释器、括号匹配器
 * 和 LSP 功能——与插件中 Go 部分采用相同的设计
 * （`io.github.black1552.golang.lang.GoParserDefinitionBase`）。
 */
class PhpParserDefinition : ParserDefinition {

    override fun createLexer(project: Project?): Lexer = PhpLexer()

    override fun createParser(project: Project?): PsiParser = BracketNestingParser(
        mapOf(
            PhpTokenTypes.LPAREN to PhpTokenTypes.RPAREN,
            PhpTokenTypes.LBRACKET to PhpTokenTypes.RBRACKET,
            PhpTokenTypes.LBRACE to PhpTokenTypes.RBRACE,
        ),
        PhpTokenTypes.PAIR,
    )

    override fun getFileNodeType(): IFileElementType = PhpTokenTypes.FILE

    override fun getWhitespaceTokens(): TokenSet = TokenSet.create(TokenType.WHITE_SPACE)

    override fun getCommentTokens(): TokenSet = PhpTokenTypes.COMMENTS

    override fun getStringLiteralElements(): TokenSet = PhpTokenTypes.STRINGS

    override fun createElement(node: ASTNode): PsiElement = ASTWrapperPsiElement(node)

    override fun createFile(viewProvider: FileViewProvider): PsiFile =
        PhpPsiFile(viewProvider, PhpFileType)
}
