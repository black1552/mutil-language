package io.github.black1552.golang.run

import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiWhiteSpace
import io.github.black1552.golang.lang.GoLanguage
import java.io.File

/**
 * What the gutter and the context menu can offer to run at a given place in a file.
 *
 * The parser builds a flat tree of tokens on purpose (see docs/parser.md), so there is no
 * `GoFunctionDeclaration` to ask. Recognising `func <name>` is a look-behind to the previous
 * meaningful token instead, which is all that "is this runnable" needs.
 */
internal data class GoRunnable(
    val functionName: String,
    val command: GoCommand,
    val goFlags: String,
    val directory: String,
    val suggestedName: String,
)

/** The name of the function declared at [element], when [element] is its name token. */
internal fun declaredFunctionName(element: PsiElement): String? {
    if (element.language != GoLanguage) return null
    if (element.firstChild != null) return null
    if (element.node?.elementType != GoLanguage.tokens.IDENTIFIER) return null

    val previous = generateSequence(element.prevSibling) { it.prevSibling }
        .firstOrNull { it !is PsiWhiteSpace && it !is PsiComment }
        ?: return null

    // A method - func (r Receiver) Name() - is preceded by ')', not by 'func', and there is
    // no run configuration worth offering for one.
    if (previous.node?.elementType != GoLanguage.tokens.KEYWORD || previous.text != "func") return null
    return element.text
}

/** True when the file opens with `package main`. */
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
 * `-run` takes a regular expression; anchor it so `TestFoo` does not also run `TestFooBar`.
 * Benchmarks are not executed by `-run` at all, so they use `-bench` (and `-run ^$` to keep
 * the ordinary tests out of the way). Fuzz targets run their seed corpus in test mode.
 */
private fun testFlagsFor(name: String): String =
    if (name.startsWith("Benchmark")) {
        "-run ^\$ -bench ^" + name + "\$"
    } else {
        "-run ^" + name + "\$"
    }

/** `TestXxx`, `BenchmarkXxx`, `FuzzXxx` and `ExampleXxx`, as `go test` defines them. */
private fun isTestFunctionName(name: String): Boolean {
    val prefix = TEST_PREFIXES.firstOrNull { name.startsWith(it) } ?: return false
    val rest = name.removePrefix(prefix)
    return rest.isEmpty() || !rest.first().isLowerCase()
}

private val TEST_PREFIXES = listOf("Test", "Benchmark", "Fuzz", "Example")
