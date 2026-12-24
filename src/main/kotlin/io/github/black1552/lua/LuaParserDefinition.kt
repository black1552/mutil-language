package io.github.black1552.lua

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

/** Lua 的 PSI 文件；其下的语法树按括号嵌套，除此之外是扁平的。 */
class LuaPsiFile(
    viewProvider: FileViewProvider,
    private val type: FileType,
) : PsiFileBase(viewProvider, LuaLanguage) {

    override fun getFileType(): FileType = type

    override fun toString(): String = type.name
}

/**
 * 本身不含 Lua 语法的解析器定义。
 *
 * 结构、导航、类型和错误均由通过 LSP 提供的 LuaLS 负责。
 * PSI 存在的意义是给平台一个挂载点，以便挂载词法分析器、注释器、括号匹配器、
 * Rainbow Brackets 以及 LSP 功能——设计与 PHP
 * （[io.github.black1552.php.PhpParserDefinition]）以及插件中的 Go 部分相同。
 */
class LuaParserDefinition : ParserDefinition {

    override fun createLexer(project: Project?): Lexer = LuaLexer()

    override fun createParser(project: Project?): PsiParser = BracketNestingParser(
        mapOf(
            LuaTokenTypes.LPAREN to LuaTokenTypes.RPAREN,
            LuaTokenTypes.LBRACKET to LuaTokenTypes.RBRACKET,
            LuaTokenTypes.LBRACE to LuaTokenTypes.RBRACE,
        ),
        LuaTokenTypes.PAIR,
    )

    override fun getFileNodeType(): IFileElementType = LuaTokenTypes.FILE

    override fun getWhitespaceTokens(): TokenSet = TokenSet.create(TokenType.WHITE_SPACE)

    override fun getCommentTokens(): TokenSet = LuaTokenTypes.COMMENTS

    override fun getStringLiteralElements(): TokenSet = LuaTokenTypes.STRINGS

    override fun createElement(node: ASTNode): PsiElement = ASTWrapperPsiElement(node)

    override fun createFile(viewProvider: FileViewProvider): PsiFile =
        LuaPsiFile(viewProvider, LuaFileType)
}
