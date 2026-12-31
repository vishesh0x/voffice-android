package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R

/**
 * Asks before a save over the file drops content that Voffice cannot keep (the check is in rust/core/src/save_loss.rs).
 * Save a copy keeps the original as it is; Save anyway writes over it.
 */
@Composable
internal fun SaveLossDialog(
    losses: List<documents.core.SaveLoss>,
    onSaveCopy: () -> Unit,
    onSaveAnyway: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_loss_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.save_loss_body))
                Spacer(Modifier.height(8.dp))
                for (l in losses) Text("• " + lossLabel(l))
            }
        },
        confirmButton = { ExTextButton(onClick = onSaveCopy) { Text(stringResource(R.string.save_loss_copy)) } },
        dismissButton = {
            Row {
                ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                ExTextButton(onClick = onSaveAnyway) { Text(stringResource(R.string.save_loss_anyway)) }
            }
        },
    )
}

/** The name of a kind of content, with the count when there is more than one. */
@Composable
private fun lossLabel(l: documents.core.SaveLoss): String {
    val res = when (l.id) {
        "macros" -> R.string.loss_macros
        "custom_xml" -> R.string.loss_custom_xml
        "custom_properties", "document_properties" -> R.string.loss_properties
        "embedded_objects" -> R.string.loss_embedded_objects
        "smartart" -> R.string.loss_smartart
        "charts" -> R.string.loss_charts
        "form_controls", "forms" -> R.string.loss_forms
        "digital_signatures" -> R.string.loss_signatures
        "pivot_tables" -> R.string.loss_pivot_tables
        "excel_tables" -> R.string.loss_excel_tables
        "threaded_comments" -> R.string.loss_threaded_comments
        "external_links" -> R.string.loss_external_links
        "slicers" -> R.string.loss_slicers
        "data_connections" -> R.string.loss_data_connections
        "print_setup" -> R.string.loss_print_setup
        "shapes", "text_boxes" -> R.string.loss_shapes
        "glossary" -> R.string.loss_glossary
        "equations" -> R.string.loss_equations
        "content_controls" -> R.string.loss_content_controls
        "fields" -> R.string.loss_fields
        "headers_footers" -> R.string.loss_headers_footers
        "database_ranges" -> R.string.loss_database_ranges
        "sections" -> R.string.loss_sections
        "indexes" -> R.string.loss_indexes
        "format_changes" -> R.string.loss_format_changes
        "change_history" -> R.string.loss_change_history
        "sheets" -> R.string.loss_sheets
        else -> R.string.loss_other
    }
    val name = stringResource(res)
    val lost = l.before - l.after
    return if (l.before > 1u) "$name ($lost)" else name
}
