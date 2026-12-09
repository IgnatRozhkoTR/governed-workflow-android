package com.ignatrozhko.governedworkflow.terminal.view

import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import com.ignatrozhko.governedworkflow.terminal.core.TerminalInput
import com.ignatrozhko.governedworkflow.terminal.core.TerminalKey

/**
 * Wraps the field's own editor connection, so keyboards and dictation apps edit a real editable they can read back,
 * while [TerminalInputField] forwards each change of its text to the pty once. Only what bypasses the editable is
 * handled here: key events, the editor action, and deletions reaching before the field into text typed elsewhere.
 */
internal class TerminalInputConnection(
    editorConnection: InputConnection,
    private val field: TerminalInputField,
    private val input: TerminalInput,
) : InputConnectionWrapper(editorConnection, false) {

    override fun sendKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_DEL && field.charsBeforeEdit > 0) {
            if (event.action == KeyEvent.ACTION_DOWN) deleteSurroundingTextInCodePoints(1, 0)
            return true
        }
        field.flushPendingText()
        KeyEventMapper.dispatch(event, input)
        if (KeyEventMapper.isEnterPress(event)) field.clearLine()
        return true
    }

    override fun performEditorAction(actionCode: Int): Boolean {
        field.flushPendingText()
        input.pressKey(TerminalKey.Enter)
        field.clearLine()
        return true
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        val beyondField = beforeLength - field.charsBeforeEdit
        super.deleteSurroundingText(beforeLength, afterLength)
        eraseBeforeField(beyondField)
        return true
    }

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean {
        val beyondField = beforeLength - field.codePointsBeforeEdit
        super.deleteSurroundingTextInCodePoints(beforeLength, afterLength)
        eraseBeforeField(beyondField)
        return true
    }

    private fun eraseBeforeField(count: Int) {
        if (count <= 0) return
        field.flushPendingText()
        repeat(count) { input.pressKey(TerminalKey.Backspace) }
    }
}
