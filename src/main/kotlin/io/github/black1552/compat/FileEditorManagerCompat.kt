package io.github.black1552.compat

import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import java.lang.reflect.Method

/**
 * 以不依赖平台版本的方式访问 `FileEditorManager.getInstance(project)`。
 *
 * 在较新的平台版本中，`FileEditorManager` 是 Kotlin 代码，`getInstance` 位于其伴生对象中。
 * 针对此类版本编译的 Kotlin 调用点会生成对 `FileEditorManager.Companion` 的访问，
 * 而较旧的 IDE（2025.1，此时该类仍是带普通静态方法的 Java 类）没有该符号——
 * Plugin Verifier 会将其报告为 "Access to unresolved class FileEditorManager.Companion"。
 *
 * 两种平台都为 Java 调用方保留了 JVM 静态方法 `getInstance(Project)`，因此本辅助工具
 * 通过反射调用它：插件字节码中不会出现对伴生对象的引用，且该调用在所有受支持的 IDE 上
 * 都能工作。查找结果会缓存；该方法仅用于启动时，以及在 Go 声明上按 Ctrl+B 时。
 */
object FileEditorManagerCompat {

    private val method: Method by lazy {
        FileEditorManager::class.java.getMethod("getInstance", Project::class.java).apply { isAccessible = true }
    }

    @JvmStatic
    fun getInstance(project: Project): FileEditorManager =
        method.invoke(null, project) as FileEditorManager
}
