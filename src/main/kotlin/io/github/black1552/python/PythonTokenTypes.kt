package io.github.black1552.python

import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

/**
 * Python 语言的 token 类型，以及平台需要的 token 集合。
 *
 * 这里只有一种 Python 语言，因此词法分析器、[PythonParserDefinition] 和
 * [PythonSyntaxHighlighter] 共享这些单例 token 类型实例。正是这一点让
 * 高亮与 PSI 对 token 的身份认定保持一致。
 */
object PythonTokenTypes {

    /** 按括号嵌套的 PSI 树的根元素。 */
    val FILE: IFileElementType = IFileElementType(PythonLanguage)

    private fun t(debugName: String): IElementType = IElementType(debugName, PythonLanguage)

    /** 从 `#` 到行尾的注释。Python 没有单独的块注释语法。 */
    val LINE_COMMENT: IElementType = t("LINE_COMMENT")

    // 字面量。三引号字符串有独立的类型，以便配色方案可以给文档字符串
    // 不同于普通字符串字面量的颜色。
    val STRING: IElementType = t("STRING")
    val TRIPLE_QUOTED_STRING: IElementType = t("TRIPLE_QUOTED_STRING")
    val NUMBER: IElementType = t("NUMBER")

    // 名称。
    val KEYWORD: IElementType = t("KEYWORD")
    val BUILTIN: IElementType = t("BUILTIN")
    val CONSTANT: IElementType = t("CONSTANT")
    val IDENTIFIER: IElementType = t("IDENTIFIER")

    /** 装饰器开头的 `@`；用作矩阵乘法的 `@` 仍是 [OPERATOR]。 */
    val DECORATOR: IElementType = t("DECORATOR")

    // 运算符与标点。
    val OPERATOR: IElementType = t("OPERATOR")

    /** 包裹一对平衡括号的复合节点，供能够感知 PSI 的集成使用。 */
    val PAIR: IElementType = t("BRACKET_PAIR")

    val LPAREN: IElementType = t("LPAREN")
    val RPAREN: IElementType = t("RPAREN")
    val LBRACE: IElementType = t("LBRACE")
    val RBRACE: IElementType = t("RBRACE")
    val LBRACKET: IElementType = t("LBRACKET")
    val RBRACKET: IElementType = t("RBRACKET")
    val COMMA: IElementType = t("COMMA")
    val COLON: IElementType = t("COLON")
    val SEMICOLON: IElementType = t("SEMICOLON")
    val DOT: IElementType = t("DOT")

    val COMMENTS: TokenSet = TokenSet.create(LINE_COMMENT)
    val STRINGS: TokenSet = TokenSet.create(STRING, TRIPLE_QUOTED_STRING)
    val NUMBERS: TokenSet = TokenSet.create(NUMBER)
    val KEYWORDS: TokenSet = TokenSet.create(KEYWORD)
    val BUILTINS: TokenSet = TokenSet.create(BUILTIN)
    val CONSTANTS: TokenSet = TokenSet.create(CONSTANT)
}

/**
 * 词法分析器会归类的单词，而不是把它们留作 [PythonTokenTypes.IDENTIFIER]。
 *
 * Python 关键字大小写敏感。`True`、`False`、`None` 及其他内置常量
 * 会被高亮为常量而非关键字，因此它们放在单独的集合中。
 * 软关键字（`match`、`case`、`_`，以及类型别名语句中的 `type`）被有意
 * 不当作关键字处理：没有解析器上下文的词法分析器会把 `re.match(...)` 错误着色。
 */
object PythonKeywords {

    val KEYWORDS: Set<String> = setOf(
        "and", "as", "assert", "async", "await", "break", "class", "continue", "def", "del",
        "elif", "else", "except", "finally", "for", "from", "global", "if", "import", "in",
        "is", "lambda", "nonlocal", "not", "or", "pass", "raise", "return", "try", "while",
        "with", "yield",
    )

    val CONSTANTS: Set<String> = setOf(
        "True", "False", "None", "NotImplemented", "Ellipsis", "__debug__",
    )

    /**
     * 内置函数、类型和异常。对解析器而言它们是普通标识符，可以被遮蔽；
     * 词法分析器仅用该集合赋予它们预定义符号的颜色。
     */
    val BUILTINS: Set<String> = setOf(
        // 函数。
        "abs", "aiter", "all", "anext", "any", "ascii", "bin", "breakpoint", "callable", "chr",
        "classmethod", "compile", "delattr", "dir", "divmod", "enumerate", "eval", "exec",
        "filter", "format", "getattr", "globals", "hasattr", "hash", "help", "hex", "id",
        "input", "isinstance", "issubclass", "iter", "len", "locals", "map", "max", "min",
        "next", "oct", "open", "ord", "pow", "print", "property", "range", "repr", "reversed",
        "round", "setattr", "sorted", "staticmethod", "sum", "super", "vars", "zip",
        "__import__",
        // 类型。
        "bool", "bytearray", "bytes", "complex", "dict", "float", "frozenset", "int", "list",
        "memoryview", "object", "set", "slice", "str", "tuple", "type",
        // 异常与警告。
        "ArithmeticError", "AssertionError", "AttributeError", "BaseException",
        "BlockingIOError", "BrokenPipeError", "BufferError", "BytesWarning",
        "ChildProcessError", "ConnectionAbortedError", "ConnectionError",
        "ConnectionRefusedError", "ConnectionResetError", "DeprecationWarning", "EOFError",
        "EncodingWarning", "EnvironmentError", "Exception", "FileExistsError",
        "FileNotFoundError", "FloatingPointError", "FutureWarning", "GeneratorExit", "IOError",
        "ImportError", "ImportWarning", "IndentationError", "IndexError", "InterruptedError",
        "IsADirectoryError", "KeyError", "KeyboardInterrupt", "LookupError", "MemoryError",
        "ModuleNotFoundError", "NameError", "NotADirectoryError", "NotImplementedError",
        "OSError", "OverflowError", "PendingDeprecationWarning", "PermissionError",
        "ProcessLookupError", "RecursionError", "ReferenceError", "ResourceWarning",
        "RuntimeError", "RuntimeWarning", "StopAsyncIteration", "StopIteration", "SyntaxError",
        "SyntaxWarning", "SystemError", "SystemExit", "TabError", "TimeoutError", "TypeError",
        "UnboundLocalError", "UnicodeDecodeError", "UnicodeEncodeError", "UnicodeError",
        "UnicodeTranslateError", "UnicodeWarning", "UserWarning", "ValueError", "Warning",
        "ZeroDivisionError",
    )
}
