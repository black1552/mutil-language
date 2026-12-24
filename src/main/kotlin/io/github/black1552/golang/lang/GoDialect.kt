package io.github.black1552.golang.lang

import com.intellij.lang.Language
import io.github.black1552.golang.psi.GoTokenTypes

/**
 * 本插件提供的三种类 Go 语言的基类。
 *
 * 词法分析器 / 高亮器所需的一切都由方言自身携带，
 * 因此 `go`、`go.mod` 和 `go.work` 可以共用一个词法分析器实现。
 */
abstract class GoDialect(
    id: String,
    private val displayName: String,
    val keywords: Set<String>,
    val builtins: Set<String> = emptySet(),
    val constants: Set<String> = emptySet(),
    val supportsRawStrings: Boolean = true,
    val supportsRunes: Boolean = true,
) : Language(id) {

    /** token 类型按语言划分，因此也按方言划分。 */
    val tokens: GoTokenTypes by lazy { GoTokenTypes(this) }

    override fun getDisplayName(): String = displayName
}

object GoLanguage : GoDialect(
    id = "Go",
    displayName = "Go",
    keywords = setOf(
        "break", "case", "chan", "const", "continue", "default", "defer", "else",
        "fallthrough", "for", "func", "go", "goto", "if", "import", "interface",
        "map", "package", "range", "return", "select", "struct", "switch", "type", "var",
    ),
    builtins = setOf(
        // 预声明的函数
        "append", "cap", "clear", "close", "complex", "copy", "delete", "imag",
        "len", "make", "max", "min", "new", "panic", "print", "println", "real", "recover",
        // 预声明的类型
        "any", "bool", "byte", "comparable", "complex64", "complex128", "error",
        "float32", "float64", "int", "int8", "int16", "int32", "int64", "rune",
        "string", "uint", "uint8", "uint16", "uint32", "uint64", "uintptr",
    ),
    constants = setOf("true", "false", "iota", "nil"),
) {
    private fun readResolve(): Any = GoLanguage
}

object GoModLanguage : GoDialect(
    id = "go.mod",
    displayName = "Go module file",
    keywords = setOf("module", "go", "require", "replace", "exclude", "retract", "toolchain", "godebug", "tool", "ignore"),
    constants = setOf("indirect"),
    supportsRawStrings = false,
    supportsRunes = false,
) {
    private fun readResolve(): Any = GoModLanguage
}

object GoWorkLanguage : GoDialect(
    id = "go.work",
    displayName = "Go workspace file",
    keywords = setOf("go", "use", "replace", "toolchain", "godebug"),
    supportsRawStrings = false,
    supportsRunes = false,
) {
    private fun readResolve(): Any = GoWorkLanguage
}
