package com.ignatrozhko.governedworkflow.terminal.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import androidx.core.widget.doAfterTextChanged
import com.ignatrozhko.governedworkflow.terminal.core.TerminalInput
import com.ignatrozhko.governedworkflow.terminal.core.TerminalLineMirror
import com.ignatrozhko.governedworkflow.terminal.core.TextEdit
import com.ignatrozhko.governedworkflow.ui.common.readClipboardText

/**
 * The terminal's text field as the system sees it. Being a real, unobscured EditText is what lets keyboards, dictation
 * apps such as Wispr Flow and accessibility services recognise an ordinary focused editable field: they look for that
 * node to show their UI, insert text through the input connection, paste or set-text, and read the text back to check
 * that it landed. The field therefore keeps the line typed since the last Enter, and [TerminalLineMirror] sends each
 * change of it to the pty once; multi-line text goes to [onInsertedText] so it arrives as a bracketed paste.
 */
@SuppressLint("ViewConstructor")
internal class TerminalInputField(
    context: Context,
    private val input: TerminalInput,
    private val onInsertedText: (String) -> Unit,
) : EditText(context) {
    private val lineMirror = TerminalLineMirror()

    /** Where the keyboard's deletions start: the cursor, or the start of the word being composed. */
    val charsBeforeEdit: Int
        get() = listOf(selectionStart, selectionEnd, BaseInputConnection.getComposingSpanStart(text))
            .filter { it >= 0 }
            .minOrNull() ?: 0

    val codePointsBeforeEdit: Int get() = Character.codePointCount(text, 0, charsBeforeEdit)

    init {
        background = null
        setTextColor(Color.TRANSPARENT)
        setHintTextColor(Color.TRANSPARENT)
        hint = ACCESSIBLE_NAME
        isCursorVisible = false
        isSaveEnabled = false
        isLongClickable = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        inputType = FIELD_INPUT_TYPE
        imeOptions = TERMINAL_IME_OPTIONS
        doAfterTextChanged { send(lineMirror.onTextChanged(it.toString())) }
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val editorConnection = super.onCreateInputConnection(outAttrs) ?: return null
        outAttrs.inputType = TERMINAL_INPUT_TYPE
        outAttrs.imeOptions = TERMINAL_IME_OPTIONS
        return TerminalInputConnection(editorConnection, this, input)
    }

    override fun onBeginBatchEdit() {
        lineMirror.beginBatch()
    }

    override fun onEndBatchEdit() {
        send(lineMirror.endBatch(text.toString()))
    }

    fun flushPendingText() {
        send(lineMirror.flush(text.toString()))
    }

    /** Enter submitted the line, so the next one starts empty for the keyboard as well as the shell. */
    fun clearLine() {
        lineMirror.reset()
        BaseInputConnection.removeComposingSpans(text)
        text.clear()
    }

    /** Replaces the text in place like a keyboard edit, so the open input connection survives; only the change is sent. */
    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        if (action != AccessibilityNodeInfo.ACTION_SET_TEXT) return super.performAccessibilityAction(action, arguments)
        val newText = arguments?.getCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE) ?: ""
        text.replace(0, text.length, newText)
        setSelection(text.length)
        return true
    }

    /** Covers the paste menu, the keyboard's paste and accessibility ACTION_PASTE, which the framework routes here. */
    override fun onTextContextMenuItem(id: Int): Boolean {
        if (id != android.R.id.paste && id != android.R.id.pasteAsPlainText) return super.onTextContextMenuItem(id)
        val pasted = readClipboardText(context)
        if (pasted.isNotEmpty()) replaceSelection(pasted)
        return true
    }

    private fun replaceSelection(replacement: String) {
        val start = minOf(selectionStart, selectionEnd).coerceAtLeast(0)
        val end = maxOf(selectionStart, selectionEnd).coerceAtLeast(start)
        text.replace(start, end, replacement)
    }

    private fun send(edit: TextEdit) {
        if (edit.isEmpty) return
        repeat(edit.deleteCount) { input.sendRaw(BACKSPACE) }
        if (edit.isMultiLine) onInsertedText(edit.insert) else input.typeText(edit.insert)
        if (edit.isLineBreak) clearLine()
    }

    private companion object {
        const val ACCESSIBLE_NAME = "Terminal input"
        const val BACKSPACE = "\u007f"

        /**
         * Plain text without suggestions: no autocorrect rewriting what is sent to the shell. Deliberately not a
         * password variation and without IME_FLAG_NO_PERSONALIZED_LEARNING, which make keyboards switch to
         * incognito and dictation apps treat the field as sensitive and stay away.
         */
        const val TERMINAL_INPUT_TYPE = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS

        /**
         * A single-line EditText reports line breaks as spaces and cuts its text at 5000 characters, so an app reading
         * back a dictated paragraph finds something else than it inserted and inserts it again. Keyboards still see
         * [TERMINAL_INPUT_TYPE], which keeps their Enter key submitting the line.
         */
        const val FIELD_INPUT_TYPE = TERMINAL_INPUT_TYPE or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        const val TERMINAL_IME_OPTIONS = EditorInfo.IME_FLAG_NO_FULLSCREEN or
            EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_ACTION_NONE
    }
}
