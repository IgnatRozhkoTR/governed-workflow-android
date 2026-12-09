package com.ignatrozhko.governedworkflow.terminal.core

/** What to send so the terminal line matches the input field: erase [deleteCount] characters, then type [insert]. */
data class TextEdit(val deleteCount: Int, val insert: String) {
    val isEmpty: Boolean get() = deleteCount == 0 && insert.isEmpty()

    /** A lone line break is the keyboard's Enter key and submits the line. */
    val isLineBreak: Boolean get() = insert.isNotEmpty() && insert.all(::isLineBreakChar)

    /** Text spanning lines, such as a dictated paragraph, must arrive as a paste so its breaks do not submit early. */
    val isMultiLine: Boolean get() = !isLineBreak && insert.any(::isLineBreakChar)

    companion object {
        val NONE = TextEdit(0, "")

        fun between(from: String, to: String): TextEdit {
            var common = 0
            while (common < from.length && common < to.length && from[common] == to[common]) common++
            if (common > 0 && Character.isHighSurrogate(from[common - 1]) && common < from.length) common--
            val removed = from.substring(common)
            return TextEdit(removed.codePointCount(0, removed.length), to.substring(common))
        }

        private fun isLineBreakChar(char: Char): Boolean = char == '\n' || char == '\r'
    }
}

/**
 * Keeps the pty line in step with the terminal's input field. The field holds what was typed since the last Enter, so
 * keyboards and dictation apps can read their text back, and the pty receives every change exactly once, as the
 * difference from what it was sent last. Changes made inside an IME batch edit are sent together when the batch ends.
 */
class TerminalLineMirror {
    private var sent = ""
    private var isBatching = false

    fun beginBatch() {
        isBatching = true
    }

    fun endBatch(text: String): TextEdit {
        isBatching = false
        return flush(text)
    }

    fun onTextChanged(text: String): TextEdit = if (isBatching) TextEdit.NONE else flush(text)

    /** Sends whatever is pending even inside a batch, so a key sent straight to the pty lands after the text before it. */
    fun flush(text: String): TextEdit = TextEdit.between(sent, text).also { sent = text }

    /** The line was submitted, so the pty starts an empty one. */
    fun reset() {
        sent = ""
    }
}
