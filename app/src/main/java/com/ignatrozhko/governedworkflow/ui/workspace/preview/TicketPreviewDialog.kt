package com.ignatrozhko.governedworkflow.ui.workspace.preview

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ignatrozhko.governedworkflow.R
import com.ignatrozhko.governedworkflow.ui.workspace.common.SecondaryText

/** Full-screen reading view of [source] as it stands in the editor; Back and the close button dismiss it. */
@Composable
fun TicketPreviewDialog(title: String, source: String, onDismiss: () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding()) {
                PreviewHeader(title, onDismiss)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                if (source.isBlank()) {
                    SecondaryText(stringResource(R.string.preview_empty), Modifier.padding(16.dp))
                } else {
                    PreviewBody(source, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun PreviewHeader(title: String, onDismiss: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        IconButton(onDismiss) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.preview_close)) }
    }
}

@Composable
private fun PreviewBody(source: String, modifier: Modifier) {
    var notice by remember(source) { mutableStateOf<PreviewNotice?>(null) }
    val palette = previewPalette()
    Column(modifier) {
        notice?.let { SecondaryText(stringResource(it.messageRes), Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
        key(source, palette) {
            AndroidView(
                factory = { context -> TicketPreviewWebView(context, source, palette) { notice = it } },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onRelease = { it.destroy() },
            )
        }
    }
}

private val PreviewNotice.messageRes: Int
    get() = when (this) {
        PreviewNotice.Malformed -> R.string.preview_malformed
        PreviewNotice.Entities -> R.string.preview_entities
        PreviewNotice.TooDeep -> R.string.preview_too_deep
        PreviewNotice.Failed -> R.string.preview_failed
    }

@Composable
private fun previewPalette(): PreviewPalette {
    val scheme = MaterialTheme.colorScheme
    return PreviewPalette(
        mapOf(
            "text" to scheme.onBackground,
            "dim" to scheme.onSurfaceVariant,
            "line" to scheme.outline,
            "code" to scheme.surfaceVariant,
            "link" to scheme.primary,
        ).mapValues { it.value.toCssHex() },
    )
}

private fun Color.toCssHex() = "#%06X".format(toArgb() and 0xFFFFFF)
