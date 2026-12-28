package com.ignatrozhko.governedworkflow.data.api

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The user-editable task fields; the ticket is still `context` on the wire. */
enum class TaskField(val wireName: String) { Ticket("context"), Notes("notes"), Link("link") }

/** A panel without `notes` in its response would accept notes and a link and silently drop them. */
val WorkspaceContext.hasNotesAndLink: Boolean get() = notes != null

fun WorkspaceContext.savedText(field: TaskField): String = when (field) {
    TaskField.Ticket -> description
    TaskField.Notes -> notes.orEmpty()
    TaskField.Link -> link
}

/** Unsaved text per field; a field is present only while it differs from what the panel has. */
data class TaskEdits(private val texts: Map<TaskField, String> = emptyMap()) {
    fun textOf(field: TaskField, saved: WorkspaceContext): String = texts[field] ?: saved.savedText(field)

    fun edit(field: TaskField, text: String, saved: WorkspaceContext): TaskEdits =
        TaskEdits(if (text == saved.savedText(field)) texts - field else texts + (field to text))

    /** Exactly what a save sends: there is no version check, so an untouched field must not be written. */
    fun changedFields(saved: WorkspaceContext): Map<TaskField, String> = texts
        .filterKeys { it == TaskField.Ticket || saved.hasNotesAndLink }
        .mapValues { (field, text) -> normalized(field, text) }
        .filter { (field, text) -> text != saved.savedText(field) }

    fun without(sent: Map<TaskField, String>): TaskEdits =
        TaskEdits(texts.filterNot { (field, text) -> sent[field] == normalized(field, text) })

    private fun normalized(field: TaskField, text: String) = if (field == TaskField.Link) text.trim() else text
}

suspend fun PanelApi.updateTaskFields(workspace: WorkspaceRef, fields: Map<TaskField, String>) {
    val body = buildJsonObject { fields.forEach { (field, text) -> put(field.wireName, text) } }
    send("PUT", PanelPaths.workspace(baseUrl, workspace, "context"), body)
}
