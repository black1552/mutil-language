package io.github.black1552.golang.lang

import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import io.github.black1552.golang.psi.GoParserDefinitionBase
import javax.swing.Icon

object GoIcons {
    @JvmField
    val FILE: Icon = IconLoader.getIcon("/icons/go.svg", GoIcons::class.java)

    @JvmField
    val MOD_FILE: Icon = IconLoader.getIcon("/icons/gomod.svg", GoIcons::class.java)

    @JvmField
    val WORK_FILE: Icon = IconLoader.getIcon("/icons/gowork.svg", GoIcons::class.java)
}

object GoFileType : LanguageFileType(GoLanguage) {
    override fun getName(): String = "Go"
    override fun getDescription(): String = "Go source file"
    override fun getDefaultExtension(): String = "go"
    override fun getIcon(): Icon = GoIcons.FILE
}

object GoModFileType : LanguageFileType(GoModLanguage) {
    override fun getName(): String = "Go module"
    override fun getDescription(): String = "Go module file"
    override fun getDefaultExtension(): String = "mod"
    override fun getIcon(): Icon = GoIcons.MOD_FILE
}

object GoWorkFileType : LanguageFileType(GoWorkLanguage) {
    override fun getName(): String = "Go workspace"
    override fun getDescription(): String = "Go workspace file"
    override fun getDefaultExtension(): String = "work"
    override fun getIcon(): Icon = GoIcons.WORK_FILE
}

class GoParserDefinition : GoParserDefinitionBase(GoLanguage, GoFileType)

class GoModParserDefinition : GoParserDefinitionBase(GoModLanguage, GoModFileType)

class GoWorkParserDefinition : GoParserDefinitionBase(GoWorkLanguage, GoWorkFileType)
