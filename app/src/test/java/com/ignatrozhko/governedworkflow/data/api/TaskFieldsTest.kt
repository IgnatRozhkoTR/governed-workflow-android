package com.ignatrozhko.governedworkflow.data.api

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskFieldsTest {
    private val saved = WorkspaceContext(description = "ticket", notes = "notes", link = "https://tracker.example.com/1")
    private val oldPanel = WorkspaceContext(description = "ticket")

    @Test
    fun changedFields_shouldContainOnlyEditedField_whenOneFieldChanged() {
        val edits = TaskEdits().edit(TaskField.Notes, "new notes", saved)

        assertEquals(mapOf(TaskField.Notes to "new notes"), edits.changedFields(saved))
    }

    @Test
    fun changedFields_shouldBeEmpty_whenTextReturnsToSavedValue() {
        val edits = TaskEdits().edit(TaskField.Ticket, "draft", saved).edit(TaskField.Ticket, "ticket", saved)

        assertTrue(edits.changedFields(saved).isEmpty())
    }

    @Test
    fun changedFields_shouldTrimLinkAndIgnoreSurroundingSpaceOnly() {
        val padded = TaskEdits().edit(TaskField.Link, " https://tracker.example.com/1 ", saved)
        val cleared = TaskEdits().edit(TaskField.Link, "  ", saved)

        assertTrue(padded.changedFields(saved).isEmpty())
        assertEquals(mapOf(TaskField.Link to ""), cleared.changedFields(saved))
    }

    @Test
    fun changedFields_shouldSendTicketOnly_whenPanelIsOld() {
        val edits = TaskEdits().edit(TaskField.Ticket, "t2", saved).edit(TaskField.Notes, "n2", saved)

        assertEquals(mapOf(TaskField.Ticket to "t2"), edits.changedFields(oldPanel))
    }

    @Test
    fun without_shouldKeepTextTypedAfterTheSaveWasSent() {
        val sent = TaskEdits().edit(TaskField.Ticket, "t2", saved).changedFields(saved)
        val typedLater = TaskEdits().edit(TaskField.Ticket, "t3", saved)

        assertEquals("t3", typedLater.without(sent).textOf(TaskField.Ticket, saved))
    }

    @Test
    fun hasNotesAndLink_shouldDependOnTheNotesKey_notItsContent() {
        assertFalse(PanelJson.decodeFromString(WorkspaceContext.serializer(), """{"context":"x"}""").hasNotesAndLink)
        assertTrue(PanelJson.decodeFromString(WorkspaceContext.serializer(), """{"context":"x","notes":"","link":""}""").hasNotesAndLink)
    }

    @Test
    fun updateTaskFields_shouldPutOnlyTheGivenKeys() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))
        server.start()
        val api = PanelApi(server.url("/"), "secret-token", OkHttpClient(), PanelJson)

        api.updateTaskFields(WorkspaceRef("shop", "demo"), mapOf(TaskField.Ticket to "t", TaskField.Link to ""))

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/ws/shop/demo/context", request.path)
        assertEquals("""{"context":"t","link":""}""", request.body.readUtf8())
        server.shutdown()
    }
}
