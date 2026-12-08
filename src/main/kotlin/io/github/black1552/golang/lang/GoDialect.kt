package io.github.black1552.golang.lang

import com.intellij.lang.Language
import io.github.black1552.golang.psi.GoTokenTypes

/**
 * Base class for the three Go-ish languages this plugin contributes.
 *
 * Everything the lexer / highlighter needs is carried by the dialect itself,
 * so `go`, `go.mod` and `go.work` can share one lexer implementation.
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

    /** Token types are per-language, hence per-dialect. */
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
        // predeclared functions
        "append", "cap", "clear", "close", "complex", "copy", "delete", "imag",
        "len", "make", "max", "min", "new", "panic", "print", "println", "real", "recover",
        // predeclared types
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
