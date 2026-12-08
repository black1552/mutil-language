package io.github.black1552.golang.psi

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.extapi.psi.PsiFileBase
import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.lang.PsiParser
import com.intellij.lexer.Lexer
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet
import io.github.black1552.golang.lang.GoDialect
import io.github.black1552.golang.lexer.GoLexer
import io.github.black1552.lang.BracketNestingParser

/** PSI file for every dialect; the tree below it is intentionally flat. */
class GoPsiFile(
    viewProvider: FileViewProvider,
    dialect: GoDialect,
    private val type: FileType,
) : PsiFileBase(viewProvider, dialect) {

    override fun getFileType(): FileType = type

    override fun toString(): String = type.name
}

/**
 * A parser definition that produces a single flat node per file.
 *
 * The plugin deliberately has no Go grammar: structure, navigation and errors are
 * answered by gopls over LSP. The PSI exists so that the platform has something to
 * hang the lexer, the commenter and the LSP features on.
 */
abstract class GoParserDefinitionBase(
    private val dialect: GoDialect,
    private val fileType: LanguageFileType,
) : ParserDefinition {

    override fun createLexer(project: Project?): Lexer = GoLexer(dialect)

    override fun createParser(project: Project?): PsiParser = BracketNestingParser(
        mapOf(
            dialect.tokens.LPAREN to dialect.tokens.RPAREN,
            dialect.tokens.LBRACKET to dialect.tokens.RBRACKET,
            dialect.tokens.LBRACE to dialect.tokens.RBRACE,
        ),
        dialect.tokens.PAIR,
    )

    override fun getFileNodeType(): IFileElementType = dialect.tokens.FILE

    override fun getCommentTokens(): TokenSet = dialect.tokens.COMMENTS

    override fun getStringLiteralElements(): TokenSet = dialect.tokens.STRINGS

    override fun createElement(node: ASTNode): PsiElement = ASTWrapperPsiElement(node)

    override fun createFile(viewProvider: FileViewProvider): PsiFile =
        GoPsiFile(viewProvider, dialect, fileType)
}
