package io.github.black1552.compat

import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import java.lang.reflect.Method

/**
 * Version-independent access to `FileEditorManager.getInstance(project)`.
 *
 * In recent platform versions `FileEditorManager` is Kotlin code and `getInstance` lives in its
 * companion object. Kotlin call sites compiled against such a version emit a
 * `FileEditorManager.Companion` access, which older IDEs (2025.1, where the class is still Java
 * with a plain static method) do not have - the Plugin Verifier reports that as "Access to
 * unresolved class FileEditorManager.Companion".
 *
 * Both platforms keep the JVM static `getInstance(Project)` method for Java callers, so this
 * helper invokes it reflectively: no companion reference ends up in the plugin bytecode and the
 * call works on every supported IDE. The lookup is cached; the method is only used on startup
 * and when Ctrl+B is pressed on a Go declaration.
 */
object FileEditorManagerCompat {

    private val method: Method by lazy {
        FileEditorManager::class.java.getMethod("getInstance", Project::class.java).apply { isAccessible = true }
    }

    @JvmStatic
    fun getInstance(project: Project): FileEditorManager =
        method.invoke(null, project) as FileEditorManager
}
