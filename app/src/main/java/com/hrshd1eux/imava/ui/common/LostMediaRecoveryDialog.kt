package com.hrshd1eux.imava.ui.common

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestorePage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.core.util.HapticUtil
import com.hrshd1eux.imava.core.util.LostMediaScanReport

@Composable
fun LostMediaRecoveryDialog(
    report: LostMediaScanReport?,
    isRunning: Boolean,
    onRescan: () -> Unit,
    onRestoreTrashFiles: () -> Unit,
    onSalvagePreviews: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = { if (!isRunning) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.RestorePage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.recovery_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isRunning || report == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.recovery_scanning_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    val totalTrashOnSystem = report.mediaStoreTrashCount + report.imavaTrashCount + report.oemTrashFiles.size
                    val nothingFoundAtAll = report.autoRecoveredTotal == 0 &&
                        report.restoredTrashFilesCount == 0 &&
                        report.salvagedPreviewFilesCount == 0 &&
                        totalTrashOnSystem == 0 &&
                        report.previewCacheFiles.isEmpty()

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.recovery_auto_restored_header),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.recovery_unhidden_flags_fmt, report.unhiddenFlagsRestored),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = stringResource(R.string.recovery_pending_published_fmt, report.pendingPublishedCount),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = stringResource(R.string.recovery_reindexed_files_fmt, report.reindexedFilesCount),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (totalTrashOnSystem > 0 || report.restoredTrashFilesCount > 0) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.recovery_trash_sources_header),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(
                                        R.string.recovery_trash_counts_fmt,
                                        report.mediaStoreTrashCount + report.imavaTrashCount,
                                        report.oemTrashFiles.size
                                    ),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (report.oemTrashFiles.isNotEmpty()) {
                                    Button(
                                        onClick = {
                                            HapticUtil.performClick(context)
                                            onRestoreTrashFiles()
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.recovery_restored_trash_toast_fmt, report.oemTrashFiles.size),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(stringResource(R.string.recovery_restore_trash_btn_fmt, report.oemTrashFiles.size))
                                    }
                                }
                            }
                        }
                    }

                    if (report.previewCacheFiles.isNotEmpty() || report.salvagedPreviewFilesCount > 0) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.recovery_preview_header),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.recovery_preview_count_fmt, report.previewCacheFiles.size),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = stringResource(R.string.recovery_preview_caveat),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (report.previewCacheFiles.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = {
                                            HapticUtil.performClick(context)
                                            onSalvagePreviews()
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.recovery_salvaged_previews_toast_fmt, report.previewCacheFiles.size),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(stringResource(R.string.recovery_salvage_previews_btn_fmt, report.previewCacheFiles.size))
                                    }
                                }
                            }
                        }
                    }

                    if (nothingFoundAtAll) {
                        Text(
                            text = stringResource(R.string.recovery_nothing_found_honest),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!isRunning) {
                TextButton(onClick = onRescan) {
                    Text(stringResource(R.string.recovery_rescan_btn))
                }
            }
        },
        dismissButton = {
            if (!isRunning) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_done))
                }
            }
        }
    )
}
