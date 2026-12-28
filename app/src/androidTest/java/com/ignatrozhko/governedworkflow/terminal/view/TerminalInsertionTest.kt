package com.ignatrozhko.governedworkflow.terminal.view

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ignatrozhko.governedworkflow.MainActivity
import com.ignatrozhko.governedworkflow.terminal.core.StickyModifiers
import com.ignatrozhko.governedworkflow.terminal.core.TerminalInputController
import com.ignatrozhko.governedworkflow.terminal.core.TerminalSession
import com.ignatrozhko.governedworkflow.terminal.core.TerminalTarget
import com.ignatrozhko.governedworkflow.ui.terminal.TerminalPane
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Inserts text the way dictation tools do, through real accessibility calls and the keyboard's connection, and checks
 * both what such a tool reads back and what reached the pty: a tool that cannot find its text inserts it again.
 */
@RunWith(AndroidJUnit4::class)
class TerminalInsertionTest {
    private val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation: UiAutomation = instrumentation.uiAutomation
    private val pty = EchoPty()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val session = TerminalSession(TerminalTarget.NamedSession("test"), pty.opener, scope)
    private val input = TerminalInputController(session, MutableStateFlow(StickyModifiers()))
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var hostView: TerminalHostView

    private val field: TerminalInputField get() = hostView.descendants().filterIsInstance<TerminalInputField>().single()

    @Before
    fun openTerminal() {
        includeUnimportantViews()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                TerminalPane(session, input, FONT_SIZE, onFontSizeChanged = {}, onHostView = { view -> view?.let { hostView = it } })
            }
        }
        session.connect()
        waitUntil("terminal connected and focused") { pty.isOpen && focusedNode()?.isEditable == true }
        pty.print("ready")
        waitUntil("emulator started") { isEmulatorReady() }
    }

    @After
    fun closeTerminal() {
        scenario.close()
        session.close()
        scope.cancel()
    }

    @Test
    fun focusLookup_shouldFindInputField_afterServiceReadWholeScreen() {
        val nodes = readWholeScreen()

        assertEquals(EDIT_TEXT_CLASS, focusedNode()?.className)
        assertEquals(listOf(EDIT_TEXT_CLASS), nodes.filter { it.isFocused }.map { it.className.toString() })
        assertEquals(listOf(EDIT_TEXT_CLASS), nodes.filter { it.isEditable }.map { it.className.toString() })
    }

    @Test
    fun setText_shouldBeReadableAndReachPtyOnce_whenSingleLine() = assertSetTextLandsOnce(DICTATION, DICTATION)

    @Test
    fun setText_shouldBeReadableAndReachPtyOnce_whenMultiLine() = assertSetTextLandsOnce(MULTI_LINE, MULTI_LINE_PASTE)

    @Test
    fun setText_shouldBeReadableAndReachPtyOnce_whenLongerThanSingleLineLimit() = assertSetTextLandsOnce(LONG_TEXT, LONG_TEXT)

    @Test
    fun paste_shouldBeReadableAndReachPtyOnce_whenMultiLine() {
        readWholeScreen()
        copy(MULTI_LINE)

        assertTrue(requireFocusedNode().performAction(AccessibilityNodeInfo.ACTION_PASTE))

        assertReadBack(MULTI_LINE)
        assertPtyReceived(MULTI_LINE_PASTE)
    }

    @Test
    fun commitText_shouldBeReadableAndReachPtyOnce_whenMultiLine() {
        readWholeScreen()

        type { commitText(MULTI_LINE, 1) }

        assertReadBack(MULTI_LINE)
        assertPtyReceived(MULTI_LINE_PASTE)
    }

    @Test
    fun commitText_shouldReachPtyTwice_whenUserRepeatsTheSameText() {
        type { commitText(DICTATION, 1) }
        type { commitText(DICTATION, 1) }

        assertReadBack(DICTATION + DICTATION)
        assertPtyReceived(DICTATION + DICTATION)
    }

    @Test
    fun commitText_shouldReachPtyOnce_whileOutputArrivesAndScreenRotates() {
        val fieldBefore = field
        try {
            automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
            repeat(OUTPUT_CHUNKS) { pty.print("output $it\r\n") }
            type { commitText(DICTATION, 1) }
            repeat(OUTPUT_CHUNKS) { pty.print("output $it\r\n") }

            assertReadBack(DICTATION)
            assertPtyReceived(DICTATION)
            assertEquals(fieldBefore, field)
        } finally {
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        }
    }

    @Test
    fun composing_shouldEndUpAsCorrectedWord_whenKeyboardAutocorrects() {
        type {
            setComposingText("te", 1)
            setComposingText("teh", 1)
            commitText("the ", 1)
        }

        assertPtyReceived("teh$DELETE${DELETE}he ")
    }

    @Test
    fun backspace_shouldReachPty_whenDeletingPastTheFieldIntoShellText() {
        type {
            commitText("a", 1)
            deleteSurroundingText(1, 0)
            deleteSurroundingText(1, 0)
            sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
        }

        assertPtyReceived("a$DELETE$DELETE$DELETE")
    }

    @Test
    fun enter_shouldSubmitAndEmptyTheField_forEveryWayKeyboardsSendIt() {
        val enters = listOf<InputConnection.() -> Unit>(
            { sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)) },
            { performEditorAction(EditorInfo.IME_ACTION_UNSPECIFIED) },
            { commitText("\n", 1) },
        )

        enters.forEach { pressEnter ->
            type {
                commitText("ls", 1)
                pressEnter()
            }
            assertEquals("", onMain { field.text.toString() })
        }

        assertPtyReceived("ls\r".repeat(enters.size))
    }

    @Test
    fun arrowKeys_shouldReachPtyAndKeepTheField() {
        type {
            commitText("ls", 1)
            sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        }

        assertPtyReceived("ls\u001b[D")
        assertReadBack("ls")
    }

    private fun assertSetTextLandsOnce(text: String, expectedWrites: String) {
        readWholeScreen()
        val arguments = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }

        assertTrue(requireFocusedNode().performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments))

        assertReadBack(text)
        assertPtyReceived(expectedWrites)
    }

    private fun assertReadBack(expected: String) {
        val node = requireFocusedNode()
        waitUntil("field to read back the inserted text") { node.refresh() && node.text?.toString() == expected }
    }

    /** Waits a little past the first match so that a second, duplicate write would be seen. */
    private fun assertPtyReceived(expected: String) {
        waitUntil("pty to receive the text") { pty.received.length >= expected.length }
        SystemClock.sleep(SETTLE_MS)
        assertEquals(expected, pty.received)
    }

    /** Reading every node fills the service's node cache, which then answers the focus lookup, as in a real service. */
    private fun readWholeScreen(): List<AccessibilityNodeInfo> {
        fun collect(node: AccessibilityNodeInfo): List<AccessibilityNodeInfo> =
            listOf(node) + (0 until node.childCount).mapNotNull(node::getChild).flatMap(::collect)
        SystemClock.sleep(SETTLE_MS)
        return collect(checkNotNull(automation.rootInActiveWindow) { "No active window" })
    }

    private fun focusedNode(): AccessibilityNodeInfo? = automation.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

    private fun requireFocusedNode(): AccessibilityNodeInfo = checkNotNull(focusedNode()) { "No node has input focus" }

    private fun type(keystrokes: InputConnection.() -> Unit) = onMain {
        checkNotNull(field.onCreateInputConnection(EditorInfo())).keystrokes()
    }

    private fun copy(text: String) = onMain {
        field.context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("test", text))
    }

    private fun isEmulatorReady(): Boolean {
        val webView = hostView.descendants().filterIsInstance<android.webkit.WebView>().single()
        var isReady = false
        onMain { webView.evaluateJavascript("!!window.gw && document.body.innerText.includes('ready')") { isReady = it == "true" } }
        SystemClock.sleep(POLL_MS)
        return onMain { isReady }
    }

    private fun includeUnimportantViews() {
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        }
    }

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return checkNotNull(result).getOrThrow()
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
        while (!condition()) {
            check(SystemClock.uptimeMillis() < deadline) { "Timed out waiting for $what; pty received '${pty.received.take(200)}'" }
            SystemClock.sleep(POLL_MS)
        }
    }

    private fun View.descendants(): List<View> =
        listOf(this) + ((this as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { group.getChildAt(it).descendants() } }.orEmpty())

    private companion object {
        const val EDIT_TEXT_CLASS = "android.widget.EditText"
        const val DICTATION = "hello world "
        const val MULTI_LINE = "first line\nsecond line"
        const val MULTI_LINE_PASTE = "\u001b[200~first line\rsecond line\u001b[201~"
        const val DELETE = "\u007f"
        const val FONT_SIZE = 13
        const val OUTPUT_CHUNKS = 50
        const val TIMEOUT_MS = 10_000L
        const val SETTLE_MS = 500L
        const val POLL_MS = 50L
        val LONG_TEXT = "hello ".repeat(1_000)
    }
}
