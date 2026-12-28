package com.hrshd1eux.imava.ui.common

import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.data.media.BucketInfo
import java.io.File

@Composable
fun MoveCopyAlbumDialog(
    buckets: List<BucketInfo>,
    isCopy: Boolean,
    currentBucketId: Long? = null,
    currentBucketIds: Set<Long> = emptySet(),
    currentBucketPath: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (targetDirectory: File, isCopy: Boolean) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var selectedTargetDir by remember { mutableStateOf<File?>(null) }
    var selectedTargetKey by remember { mutableStateOf<String?>(null) }
    var currentIsCopy by remember { mutableStateOf(isCopy) }

    val canonicalPathOf = remember {
        { f: File ->
            try { f.canonicalPath.lowercase(java.util.Locale.ROOT) }
            catch (_: Exception) { f.absolutePath.lowercase(java.util.Locale.ROOT) }
        }
    }

    val excludedBucketIds = remember(currentBucketId, currentBucketIds) {
        buildSet {
            currentBucketId?.let(::add)
            addAll(currentBucketIds)
        }
    }
    val excludedBucketPath = remember(currentBucketPath, buckets, excludedBucketIds) {
        val raw = currentBucketPath ?: buckets.firstOrNull {
            it.id in excludedBucketIds || it.mergedBucketIds.any { id -> id in excludedBucketIds }
        }?.path
        raw?.let { canonicalPathOf(File(it)) }
    }

    if (showCreateAlbumDialog) {
        var newAlbumName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateAlbumDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = stringResource(R.string.new_album),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { newAlbumName = it },
                    label = { Text(stringResource(R.string.album_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newAlbumName.trim()
                        if (name.isNotBlank()) {
                            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                            val newDir = File(picturesDir, name)
                            newDir.mkdirs()
                            try {
                                val userPrefs = context.getSharedPreferences("user_albums", android.content.Context.MODE_PRIVATE)
                                val currentSet = userPrefs.getStringSet("created_albums", emptySet()) ?: emptySet()
                                val updatedSet = currentSet.toMutableSet().apply { add(name) }
                                userPrefs.edit().putStringSet("created_albums", updatedSet).apply()
                            } catch (_: Exception) {}
                            showCreateAlbumDialog = false
                            onConfirm(newDir, currentIsCopy)
                        }
                    },
                    enabled = newAlbumName.isNotBlank()
                ) {
                    Text(stringResource(R.string.create_and_select))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateAlbumDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = if (currentIsCopy) Icons.Rounded.ContentCopy else Icons.AutoMirrored.Rounded.DriveFileMove,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = if (currentIsCopy) stringResource(R.string.copy_to_album) else stringResource(R.string.move_to_album),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Segmented Toggle Box: Move vs Copy
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (!currentIsCopy) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { currentIsCopy = false }
                                .padding(vertical = 8.dp),
                            shadowElevation = if (!currentIsCopy) 2.dp else 0.dp
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
                                    contentDescription = null,
                                    tint = if (!currentIsCopy) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_move),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (!currentIsCopy) FontWeight.Bold else FontWeight.Normal,
                                    color = if (!currentIsCopy) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (currentIsCopy) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { currentIsCopy = true }
                                .padding(vertical = 8.dp),
                            shadowElevation = if (currentIsCopy) 2.dp else 0.dp
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = if (currentIsCopy) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_copy),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (currentIsCopy) FontWeight.Bold else FontWeight.Normal,
                                    color = if (currentIsCopy) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Create New Album Card
                Card(
                    onClick = { showCreateAlbumDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "+ ${stringResource(R.string.create_new_album)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(modifier = Modifier.height(10.dp))

                val picturesRoot = remember {
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                }
                val cameraRoot = remember {
                    File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera")
                }
                val downloadsRoot = remember {
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                }

                data class QuickDestination(
                    val key: String,
                    val title: String,
                    val subtitle: String,
                    val directory: File,
                    val canonicalPath: String
                )

                val picTitle = stringResource(R.string.move_dest_pictures_title)
                val picDesc = stringResource(R.string.move_dest_pictures_desc)
                val camTitle = stringResource(R.string.move_dest_camera_title)
                val camDesc = stringResource(R.string.move_dest_camera_desc)
                val dlTitle = stringResource(R.string.move_dest_downloads_title)
                val dlDesc = stringResource(R.string.move_dest_downloads_desc)

                val quickDestinations = remember(excludedBucketPath, picTitle, camTitle, dlTitle) {
                    listOf(
                        QuickDestination("quick_pictures", picTitle, picDesc, picturesRoot, canonicalPathOf(picturesRoot)),
                        QuickDestination("quick_camera", camTitle, camDesc, cameraRoot, canonicalPathOf(cameraRoot)),
                        QuickDestination("quick_downloads", dlTitle, dlDesc, downloadsRoot, canonicalPathOf(downloadsRoot))
                    ).filter { dest ->
                        excludedBucketPath == null || !dest.canonicalPath.equals(excludedBucketPath, ignoreCase = true)
                    }
                }
                val quickCanonicalPaths = remember(quickDestinations) {
                    quickDestinations.map { it.canonicalPath }.toSet()
                }

                // Exclude Vault/Trash, active album(s), and folders already surfaced in Quick Destinations
                val validBuckets = remember(buckets, excludedBucketIds, excludedBucketPath, quickCanonicalPaths) {
                    buckets.filter { bucket ->
                        if (bucket.name == "Hidden Vault" || bucket.name == "Trash") return@filter false
                        val matchesExcludedId = bucket.id in excludedBucketIds ||
                            bucket.mergedBucketIds.any { it in excludedBucketIds }
                        if (matchesExcludedId) return@filter false
                        val bucketCanon = bucket.path?.let { canonicalPathOf(File(it)) }
                        if (excludedBucketPath != null && bucketCanon == excludedBucketPath) return@filter false
                        if (bucketCanon != null && bucketCanon in quickCanonicalPaths) return@filter false
                        true
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (quickDestinations.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.move_quick_destinations),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(quickDestinations, key = { it.key }) { dest ->
                            val isSelected = selectedTargetKey == dest.key
                            DestinationCardRow(
                                title = dest.title,
                                subtitle = dest.subtitle,
                                isSelected = isSelected,
                                onClick = {
                                    selectedTargetKey = dest.key
                                    selectedTargetDir = dest.directory
                                }
                            )
                        }
                    }

                    if (validBuckets.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.move_other_albums),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = if (quickDestinations.isNotEmpty()) 4.dp else 0.dp)
                            )
                        }
                        items(validBuckets, key = { it.id }) { bucket ->
                            val key = "bucket_${bucket.id}"
                            val isSelected = selectedTargetKey == key
                            val bucketDir = if (!bucket.path.isNullOrBlank()) {
                                File(bucket.path)
                            } else {
                                File(picturesRoot, bucket.name)
                            }
                            DestinationCardRow(
                                title = bucket.name,
                                subtitle = "${bucket.count}",
                                isSelected = isSelected,
                                onClick = {
                                    selectedTargetKey = key
                                    selectedTargetDir = bucketDir
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dir = selectedTargetDir ?: return@Button
                    onConfirm(dir, currentIsCopy)
                },
                enabled = selectedTargetDir != null
            ) {
                Text(if (currentIsCopy) stringResource(R.string.action_copy) else stringResource(R.string.action_move))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun DestinationCardRow(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            RadioButton(
                selected = isSelected,
                onClick = onClick
            )
        }
    }
}
