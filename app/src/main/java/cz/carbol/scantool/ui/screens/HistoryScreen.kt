package cz.carbol.scantool.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cz.carbol.scantool.R
import cz.carbol.scantool.data.history.HistoryViewModel
import cz.carbol.scantool.data.history.ScanHistoryEntity
import cz.carbol.scantool.ui.components.ScanToolHeader
import cz.carbol.scantool.ui.sharePlainText
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(viewModel: HistoryViewModel) {
    val context = LocalContext.current
    val query by viewModel.query.collectAsStateWithLifecycle()
    val scans by viewModel.items.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    var selectedOcr by remember { mutableStateOf<ScanHistoryEntity?>(null) }

    Column(Modifier.fillMaxSize()) {
        ScanToolHeader(stringResource(R.string.history_title), stringResource(R.string.history_subtitle))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.history_search)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
            )
            IconButton(onClick = { if (scans.isNotEmpty()) confirmClear = true }) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.history_clear))
            }
        }

        if (scans.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        if (query.isBlank()) stringResource(R.string.history_empty) else stringResource(R.string.history_no_results),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(scans, key = ScanHistoryEntity::id) { scan ->
                    HistoryCard(
                        scan = scan,
                        onOpen = { if (scan.format.equals("OCR", ignoreCase = true)) selectedOcr = scan },
                        onCopy = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val label = if (scan.format.equals("OCR", ignoreCase = true)) {
                                context.getString(R.string.ocr_clipboard_label)
                            } else {
                                context.getString(R.string.clipboard_scan_label)
                            }
                            clipboard.setPrimaryClip(ClipData.newPlainText(label, scan.value))
                            Toast.makeText(context, R.string.history_item_copied, Toast.LENGTH_SHORT).show()
                        },
                        onDelete = { viewModel.delete(scan) },
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = { Text(stringResource(R.string.history_clear_text)) },
            confirmButton = {
                TextButton(onClick = { viewModel.clear(); confirmClear = false }) { Text(stringResource(R.string.history_clear_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.history_cancel)) } },
        )
    }
    selectedOcr?.let { item ->
        OcrHistoryDetailDialog(
            item = item,
            onDismiss = { selectedOcr = null },
            onSave = { updated ->
                viewModel.update(updated)
                selectedOcr = updated
            },
            onDelete = {
                viewModel.delete(item)
                selectedOcr = null
            },
        )
    }
}

@Composable
private fun HistoryCard(scan: ScanHistoryEntity, onOpen: () -> Unit, onCopy: () -> Unit, onDelete: () -> Unit) {
    val dateText = remember(scan.scannedAt) { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(scan.scannedAt)) }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(
            enabled = scan.format.equals("OCR", ignoreCase = true),
            onClick = onOpen,
        ),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    scan.value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (scan.format.equals("OCR", ignoreCase = true)) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(scan.format, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Text(dateText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (scan.format.equals("OCR", ignoreCase = true)) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = stringResource(R.string.history_open_detail))
            }
            IconButton(onClick = onCopy) {
                Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.action_copy),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.history_delete_item)) }
        }
    }
}

@Composable
private fun OcrHistoryDetailDialog(
    item: ScanHistoryEntity,
    onDismiss: () -> Unit,
    onSave: (ScanHistoryEntity) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var editing by remember(item.id) { mutableStateOf(false) }
    var confirmDelete by remember(item.id) { mutableStateOf(false) }
    var draft by remember(item.id, item.value) { mutableStateOf(item.value) }
    val dateText = remember(item.scannedAt) {
        DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(item.scannedAt))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_ocr_detail_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(dateText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (editing) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 420.dp),
                        label = { Text(stringResource(R.string.history_ocr_text)) },
                    )
                } else {
                    Text(
                        item.value,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                val displayedText = if (editing) draft else item.value
                Text(
                    stringResource(
                        R.string.ocr_text_stats,
                        displayedText.length,
                        if (displayedText.isEmpty()) 0 else displayedText.lineSequence().count(),
                    ),
                    modifier = Modifier.align(Alignment.End),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!editing) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HistoryDetailAction(Icons.Rounded.ContentCopy, R.string.action_copy) {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.ocr_clipboard_label), item.value))
                            Toast.makeText(context, R.string.ocr_copied, Toast.LENGTH_SHORT).show()
                        }
                        HistoryDetailAction(Icons.Rounded.Share, R.string.action_share) {
                            sharePlainText(context, item.value)
                        }
                        HistoryDetailAction(Icons.Rounded.Edit, R.string.ocr_edit) { editing = true }
                        HistoryDetailAction(Icons.Rounded.Delete, R.string.history_clear_confirm) { confirmDelete = true }
                    }
                }
            }
        },
        confirmButton = {
            if (editing) {
                TextButton(
                    onClick = {
                        onSave(item.copy(value = draft))
                        editing = false
                    },
                    enabled = draft.isNotBlank(),
                ) { Text(stringResource(R.string.history_save_changes)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.history_close)) }
            }
        },
        dismissButton = {
            if (editing) {
                TextButton(onClick = { draft = item.value; editing = false }) {
                    Text(stringResource(R.string.history_cancel))
                }
            }
        },
    )
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.history_delete_ocr_title)) },
            text = { Text(stringResource(R.string.history_delete_ocr_text)) },
            confirmButton = {
                TextButton(onClick = onDelete) { Text(stringResource(R.string.history_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.history_cancel)) }
            },
        )
    }
}

@Composable
private fun HistoryDetailAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: Int,
    onClick: () -> Unit,
) {
    Column(Modifier.width(62.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = stringResource(label), tint = MaterialTheme.colorScheme.primary)
        }
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
