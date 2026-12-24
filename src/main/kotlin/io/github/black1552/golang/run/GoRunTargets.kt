package io.github.black1552.golang.run

import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiWhiteSpace
import io.github.black1552.golang.lang.GoLanguage
import java.io.File

/**
 * 在文件中的某个位置，装订线和上下文菜单可以提议运行什么。
 *
 * 解析器有意构建的是扁平的 token 树（参见 docs/parser.md），所以并不存在
 * `GoFunctionDeclaration` 可供查询。识别 `func <name>` 转而采用回溯前一个
 * 有意义的 token 的方式，这正是判断“是否可运行”所需要的全部信息。
 */
internal data class GoRunnable(
    val functionName: String,
    val command: GoCommand,
    val goFlags: String,
    val directory: String,
    val suggestedName: String,
)

/** 当 [element] 是函数名 token 时，返回在 [element] 处声明的函数名。 */
internal fun declaredFunctionName(element: PsiElement): String? {
    if (element.language != GoLanguage) return null
    if (element.firstChild != null) return null
    if (element.node?.elementType != GoLanguage.tokens.IDENTIFIER) return null

    val previous = generateSequence(element.prevSibling) { it.prevSibling }
        .firstOrNull { it !is PsiWhiteSpace && it !is PsiComment }
        ?: return null

    // 方法 - func (r Receiver) Name() - 前面是 ')' 而不是 'func'，而且也不值得为
    // 它提供运行配置。
    if (previous.node?.elementType != GoLanguage.tokens.KEYWORD || previous.text != "func") return null
    return element.text
}

/** 当文件以 `package main` 开头时返回 true。 */
internal fun isMainPackage(file: PsiFile): Boolean {
    var seenPackageKeyword = false
    for (child in file.children) {
        if (child is PsiWhiteSpace || child is PsiComment) continue
        if (!seenPackageKeyword) {
            if (child.text != "package") return false
            seenPackageKeyword = true
            continue
        }
        return child.text == "main"
    }
    return false
}

internal fun runnableAt(element: PsiElement): GoRunnable? {
    val name = declaredFunctionName(element) ?: return null
    val file = element.containingFile ?: return null
    val directory = (file.virtualFile ?: file.originalFile.virtualFile)?.parent?.path ?: return null

    return when {
        file.name.endsWith("_test.go") && isTestFunctionName(name) -> GoRunnable(
            functionName = name,
            command = GoCommand.TEST,
            goFlags = testFlagsFor(name),
            directory = directory,
            suggestedName = name,
        )

        name == "main" && isMainPackage(file) -> GoRunnable(
            functionName = name,
            command = GoCommand.RUN,
            goFlags = "",
            directory = directory,
            suggestedName = File(directory).name.ifEmpty { "main" },
        )

        else -> null
    }
}

/**
 * `-run` 接受正则表达式；给它加上锚点，这样 `TestFoo` 就不会同时运行 `TestFooBar`。
 * `-run` 根本不会执行基准测试，因此基准测试使用 `-bench`（并用 `-run ^$` 避开
 * 普通测试）。Fuzz 目标在测试模式下运行其种子语料库。
 */
private fun testFlagsFor(name: String): String =
    if (name.startsWith("Benchmark")) {
        "-run ^\$ -bench ^" + name + "\$"
    } else {
        "-run ^" + name + "\$"
    }

/** `go test` 所定义的 `TestXxx`、`BenchmarkXxx`、`FuzzXxx` 和 `ExampleXxx`。 */
private fun isTestFunctionName(name: String): Boolean {
    val prefix = TEST_PREFIXES.firstOrNull { name.startsWith(it) } ?: return false
    val rest = name.removePrefix(prefix)
    return rest.isEmpty() || !rest.first().isLowerCase()
}

private val TEST_PREFIXES = listOf("Test", "Benchmark", "Fuzz", "Example")
