package com.ignatrozhko.governedworkflow.ui.workspace.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.ignatrozhko.governedworkflow.R
import com.ignatrozhko.governedworkflow.data.api.TaskField
import com.ignatrozhko.governedworkflow.data.api.TicketLink
import com.ignatrozhko.governedworkflow.data.api.WorkspaceContext
import com.ignatrozhko.governedworkflow.data.api.hasNotesAndLink
import com.ignatrozhko.governedworkflow.ui.common.LabeledField
import com.ignatrozhko.governedworkflow.ui.common.OutlinedActionButton
import com.ignatrozhko.governedworkflow.ui.common.PrimaryButton
import com.ignatrozhko.governedworkflow.ui.common.openExternalLink
import com.ignatrozhko.governedworkflow.ui.workspace.common.SecondaryText
import com.ignatrozhko.governedworkflow.ui.workspace.preview.TicketPreviewDialog

/** Ticket, Notes and Link with one Save; an older panel gets the ticket alone. */
@Composable
fun TaskFieldsForm(saved: WorkspaceContext, viewModel: SettingsViewModel, isBusy: Boolean, onSaved: () -> Unit) {
    val linkProblem = TicketLink.problemWith(viewModel.taskEdits.textOf(TaskField.Link, saved))
    val canSave = viewModel.taskEdits.changedFields(saved).let { it.isNotEmpty() && (TaskField.Link !in it || linkProblem == null) }
    val savedMessage = stringResource(R.string.task_saved)
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DocumentField(TaskField.Ticket, saved, viewModel, isBusy)
        if (saved.hasNotesAndLink) {
            DocumentField(TaskField.Notes, saved, viewModel, isBusy)
            LinkField(viewModel.taskEdits.textOf(TaskField.Link, saved), linkProblem, isBusy) { viewModel.editTask(TaskField.Link, it, saved) }
        } else {
            SecondaryText(stringResource(R.string.task_panel_outdated))
        }
        PrimaryButton(stringResource(R.string.task_save), { viewModel.saveTask(saved, savedMessage, onSaved) }, isEnabled = canSave && !isBusy)
    }
    viewModel.previewedField?.let { field ->
        TicketPreviewDialog(stringResource(field.labelRes), viewModel.taskEdits.textOf(field, saved)) { viewModel.previewedField = null }
    }
}

@Composable
private fun DocumentField(field: TaskField, saved: WorkspaceContext, viewModel: SettingsViewModel, isBusy: Boolean) {
    val label = stringResource(field.labelRes)
    LabeledField(
        label,
        viewModel.taskEdits.textOf(field, saved),
        { viewModel.editTask(field, it, saved) },
        isSingleLine = false,
        minLines = DOCUMENT_MIN_LINES,
        maxLines = DOCUMENT_MAX_LINES,
        isEnabled = !isBusy,
    )
    OutlinedActionButton(stringResource(R.string.task_preview, label), { viewModel.previewedField = field })
}

@Composable
private fun LinkField(link: String, problem: TicketLink.Problem?, isBusy: Boolean, onChange: (String) -> Unit) {
    val context = LocalContext.current
    LabeledField(
        stringResource(TaskField.Link.labelRes),
        link,
        onChange,
        isMono = true,
        isEnabled = !isBusy,
        isError = problem != null,
        supportingText = problem?.let { stringResource(it.messageRes) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
    )
    if (TicketLink.canOpen(link)) {
        OutlinedActionButton(stringResource(R.string.task_open_link), { context.openExternalLink(link.trim().toUri()) })
    }
}

private val TaskField.labelRes: Int
    get() = when (this) {
        TaskField.Ticket -> R.string.task_ticket
        TaskField.Notes -> R.string.task_notes
        TaskField.Link -> R.string.task_link
    }

private val TicketLink.Problem.messageRes: Int
    get() = when (this) {
        TicketLink.Problem.NotHttpUrl -> R.string.task_link_invalid
        TicketLink.Problem.TooLong -> R.string.task_link_too_long
    }

private const val DOCUMENT_MIN_LINES = 4
private const val DOCUMENT_MAX_LINES = 10
