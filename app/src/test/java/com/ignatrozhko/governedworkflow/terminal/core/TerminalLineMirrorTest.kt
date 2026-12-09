package com.ignatrozhko.governedworkflow.terminal.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Field contents are what Android's editor holds after each keyboard call; the mirror decides what the pty gets. */
class TerminalLineMirrorTest {
    private val mirror = TerminalLineMirror()
    private val writes = mutableListOf<TextEdit>()

    @Test
    fun endBatch_shouldWriteDictationOnce_whenComposingUpdatesAndCommitShareBatch() {
        mirror.beginBatch()
        change("hello")
        change("hello wor")
        change("hello world")

        endBatch("hello world")

        assertEquals(listOf(TextEdit(0, "hello world")), writes)
    }

    @Test
    fun onTextChanged_shouldSendEachCharacterOnce_whenComposingIsMirroredBeforeCommit() {
        change("hel")
        change("hello")
        change("hello world")

        assertEquals("hello world", terminalLine())
    }

    @Test
    fun onTextChanged_shouldSendNothing_whenDictationAppSetsTextItAlreadyCommitted() {
        change("hello world")

        change("hello world")

        assertEquals(listOf(TextEdit(0, "hello world")), writes)
    }

    @Test
    fun onTextChanged_shouldSendOnlyTheAddition_whenDictationAppendsToTextAlreadyInField() {
        change("ls")

        change("ls -la")

        assertEquals(TextEdit(0, " -la"), writes.last())
    }

    @Test
    fun onTextChanged_shouldEraseAndRetype_whenAutocorrectReplacesComposingWord() {
        change("git teh")

        change("git the ")

        assertEquals(TextEdit(2, "he "), writes.last())
        assertEquals("git the ", terminalLine())
    }

    @Test
    fun onTextChanged_shouldSendOneBackspace_whenKeyboardDeletesLastCharacter() {
        change("ls")

        change("l")

        assertEquals(TextEdit(1, ""), writes.last())
    }

    @Test
    fun onTextChanged_shouldCountCodePoints_whenRemovingEmoji() {
        change("a😀")

        change("a")

        assertEquals(TextEdit(1, ""), writes.last())
    }

    @Test
    fun reset_shouldStartNextLineFresh_afterEnter() {
        change("pwd")

        mirror.reset()
        change("")
        change("ls")

        assertEquals(listOf(TextEdit(0, "pwd"), TextEdit(0, "ls")), writes)
    }

    @Test
    fun flush_shouldSendPendingTextOnce_whenKeyInterruptsBatch() {
        mirror.beginBatch()
        change("ls")

        writes += mirror.flush("ls")
        endBatch("ls")

        assertEquals(listOf(TextEdit(0, "ls")), writes)
    }

    @Test
    fun isLineBreak_shouldBeTrue_onlyForLoneLineBreaks() {
        assertTrue(TextEdit(0, "\n").isLineBreak)
        assertTrue(TextEdit(0, "\r\n").isLineBreak)
        assertFalse(TextEdit(0, "ls\n").isLineBreak)
        assertFalse(TextEdit(0, "").isLineBreak)
    }

    @Test
    fun isMultiLine_shouldBeTrue_whenTextSpansLines() {
        assertTrue(TextEdit(0, "first\nsecond").isMultiLine)
        assertFalse(TextEdit(0, "\n").isMultiLine)
        assertFalse(TextEdit(0, "one line").isMultiLine)
    }

    @Test
    fun between_shouldNotSplitSurrogatePair_whenEmojiChanges() {
        assertEquals(TextEdit(1, "😁"), TextEdit.between("😀", "😁"))
    }

    private fun change(fieldText: String) {
        mirror.onTextChanged(fieldText).takeUnless(TextEdit::isEmpty)?.let(writes::add)
    }

    private fun endBatch(fieldText: String) {
        mirror.endBatch(fieldText).takeUnless(TextEdit::isEmpty)?.let(writes::add)
    }

    /** Replays the writes onto a line editor, as the shell would show them. */
    private fun terminalLine(): String {
        val line = StringBuilder()
        writes.forEach { edit ->
            repeat(edit.deleteCount) { line.delete(line.offsetByCodePoints(line.length, -1), line.length) }
            line.append(edit.insert)
        }
        return line.toString()
    }
}
