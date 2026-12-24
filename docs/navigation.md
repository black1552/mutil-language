# Navigation

English | [简体中文](navigation.zh-CN.md)

Go to definition, find usages, call hierarchy and type hierarchy are all gopls answering over
LSP. The plugin's job is to make the IDE ask the right question, and there is one place where
that takes real work.

## Ctrl+B on a declaration

In any JetBrains IDE, **Go to Declaration or Usages** does two things. On a usage it jumps to
the declaration. On the declaration itself it shows the usages instead.

The platform decides which by asking the PSI whether the caret sits on a named declaration. This
plugin's PSI is a flat token stream, so there is no such node, and the platform never takes the
usages branch. It asks gopls for a definition instead, gopls answers with the caret's own
position, the platform sees a target it is already on, and reports "Cannot find declaration to go
to".

`GoGotoDeclarationHandler` restores the missing half. It asks the token stream whether the
identifier under the caret is the name in a declaration, which is a syntactic question and
therefore this plugin's half of the split:

| Recognised | How |
| --- | --- |
| `type T`, `func f`, `var v`, `const c` | Previous meaningful token is that keyword |
| `v := ...` | Next meaningful token is `:=` |
| `func (r Receiver) Name(...)` | Walk back over matched parens to the receiver's `(` and find `func` in front of it |

Struct fields and parameters are not recognised. Those need to know which construct encloses
them, and a miss costs nothing beyond the message Ctrl+B gave before.

When it matches, the handler returns a synthetic target whose navigation invokes LSP4IJ's
**LSP Reference(s)** action. That action asks gopls for `textDocument/references` only. The
platform's own Show Usages goes through LSP4IJ's usage searcher instead, which folds
implementations and type definitions in beside the references. On an interface method that means
every other implementer in the standard library appears in the list, which is not what Ctrl+B
means anywhere else.

The work happens in `navigate()`, never in the query, because the platform calls declaration
handlers speculatively while Ctrl is held down.

## The usages popup title

The element the popup opens on is LSP4IJ's synthetic `LSPUsageTriggeredPsiElement`. LSP4IJ
registers a description provider for it `order="last"` that does not answer for the usages type
slot, so the platform falls back to humanising the class name, and the popup is titled
"LSP Usage Triggered Psi Element Task".

`GoUsageTypeDescriptionProvider` answers that slot ahead of it, using only the element's file and
offset, so the popup reads "Type Task", "Method String", "Function New" and so on. Anything it
cannot classify falls through to whoever would have answered anyway.

## Registered per language

LSP4IJ binds some features to `TEXT` and `textmate` only, so a plugin contributing its own
`Language` has to register them itself. The plugin registers folding, structure view, signature
help, call hierarchy, type hierarchy and the code block provider in `plugin.xml`. Everything
else, including completion, diagnostics, hover, rename, formatting, inlay hints and find usages,
is registered globally by LSP4IJ and needs nothing from us.
