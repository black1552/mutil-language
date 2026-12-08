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

/** PSI file for PHP; the tree below it is intentionally flat. */
class PhpPsiFile(
    viewProvider: FileViewProvider,
    private val type: FileType,
) : PsiFileBase(viewProvider, PhpLanguage) {

    override fun getFileType(): FileType = type

    override fun toString(): String = type.name
}

/**
 * A parser definition that produces a single flat node per file.
 *
 * The plugin deliberately has no PHP grammar: structure, navigation, types and errors are
 * answered by phpactor over LSP. The PSI exists so the platform has something to hang the
 * lexer, the commenter, the brace matcher and the LSP features on - the same design as the
 * Go half of the plugin (`io.github.black1552.golang.lang.GoParserDefinitionBase`).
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
