package com.hrshd1eux.imava.ui.albums

import android.content.Context
import android.content.ContentUris
import android.provider.MediaStore
import android.net.Uri
import androidx.compose.ui.res.stringResource
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.core.util.findActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.OutlinedCard
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.automirrored.rounded.ViewList
import com.hrshd1eux.imava.ui.common.ScrubAlbumDialog
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.defaultMinSize
import coil.compose.AsyncImage
import com.hrshd1eux.imava.data.media.BucketInfo
import com.hrshd1eux.imava.ui.MainViewModel
import com.hrshd1eux.imava.ui.timeline.TimelineScreen

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    onStorageDoctorClick: () -> Unit = {}
) {
    val favorites by viewModel.favorites.collectAsState()
    val trashed by viewModel.trashed.collectAsState()
    val hidden by viewModel.hidden.collectAsState()
    val videosCount by viewModel.videosCount.collectAsState()
    val smartAlbumCounts by viewModel.smartAlbumCounts.collectAsState()
    val throwbackMemories by viewModel.throwbackMemories.collectAsState()

    val context = LocalContext.current
    var showHiddenLockedDialog by remember { mutableStateOf(false) }

    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }

    val systemFolderNames = remember { setOf("Camera", "Screenshots", "Download", "WhatsApp Images", "WhatsApp Video", "Pictures", "Movies", "DCIM", "Instagram", "Snapchat", "Telegram") }
    var activeOptionsBucket by remember { mutableStateOf<BucketInfo?>(null) }
    var bucketToMoveAll by remember { mutableStateOf<BucketInfo?>(null) }
    var showDeleteAlbumConfirm by remember { mutableStateOf(false) }
    var bucketToScrub by remember { mutableStateOf<BucketInfo?>(null) }
    var isScrubbingAlbum by remember { mutableStateOf(false) }
    var scrubProgressCurrent by remember { mutableStateOf(0) }
    var scrubProgressTotal by remember { mutableStateOf(0) }

    val visibleBuckets by viewModel.visibleBuckets.collectAsState()
    val pinnedBucketIds by viewModel.pinnedBucketIds.collectAsState()
    val customAlbumCovers by viewModel.customAlbumCovers.collectAsState()
    val albumSortOrder by viewModel.albumSortOrder.collectAsState()
    val albumLayoutMode by viewModel.albumLayoutMode.collectAsState()
    val vaultConfigVersion by viewModel.vaultConfigVersion.collectAsState()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsState()

    val resolveAlbumCount = remember {
        { bucket: BucketInfo -> bucket.count }
    }

    val resolveAlbumCoverUri = remember(customAlbumCovers) {
        { bucket: BucketInfo ->
            if (bucket.count <= 0) {
                null
            } else {
                val customMediaId = customAlbumCovers[bucket.id]
                val customUri = if (customMediaId != null) {
                    ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), customMediaId)
                } else null
                customUri ?: bucket.coverUri
            }
        }
    }

    var showSortMenu by remember { mutableStateOf(false) }
    var showLayoutMenu by remember { mutableStateOf(false) }

    val pinnedBuckets = remember(visibleBuckets, pinnedBucketIds) {
        visibleBuckets.filter { pinnedBucketIds.contains(it.id.toString()) }
    }
    val unpinnedBuckets = remember(visibleBuckets, pinnedBucketIds) {
        visibleBuckets.filter { !pinnedBucketIds.contains(it.id.toString()) }
    }

    val configuration = LocalConfiguration.current
    val isWideScreen = configuration.screenWidthDp >= 600
    val activeCategory by viewModel.currentCategoryNameFlow.collectAsState()
    val activeBucketId = viewModel.currentBucketId

    LaunchedEffect(isWideScreen, visibleBuckets) {
        if (isWideScreen && viewModel.currentBucketId == null && viewModel.currentCategoryName == null) {
            visibleBuckets.firstOrNull()?.let { firstBucket ->
                viewModel.selectBucket(firstBucket.id, firstBucket.name, firstBucket.mergedBucketIds, navigateToPhotos = false)
            }
        }
    }

    val openBucket: (BucketInfo) -> Unit = { bucket ->
        if (com.hrshd1eux.imava.core.util.AppLockManager.isAlbumLocked(context, bucket.id, bucket.name, bucket.path)) {
            com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
                activity = context,
                title = context.getString(R.string.album_locked_title),
                subtitle = context.getString(R.string.album_auth_open_fmt, bucket.name),
                onSuccess = {
                    com.hrshd1eux.imava.core.util.AppLockManager.markAlbumUnlockedForSession(bucket.id)
                    viewModel.selectBucket(bucket.id, bucket.name, bucket.mergedBucketIds, navigateToPhotos = !isWideScreen)
                },
                onError = { err ->
                    android.widget.Toast.makeText(context, context.getString(R.string.album_locked_err_fmt, err), android.widget.Toast.LENGTH_SHORT).show()
                }
            )
        } else {
            viewModel.selectBucket(bucket.id, bucket.name, bucket.mergedBucketIds, navigateToPhotos = !isWideScreen)
        }
    }

    val vaultPrefs = remember(context) { context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE) }
    val isStealthMode = remember(vaultConfigVersion, isVaultUnlocked) { vaultPrefs.getBoolean("vault_stealth_mode", false) }
    val isVaultDisabled = remember(vaultConfigVersion, isVaultUnlocked) { vaultPrefs.getBoolean("vault_disabled", false) }
    val isPinConfigured = remember(vaultConfigVersion, isVaultUnlocked) {
        vaultPrefs.getString("vault_pin_hash", null) != null || vaultPrefs.getString("vault_pin", null) != null
    }
    val lockVersion by com.hrshd1eux.imava.core.util.AppLockManager.lockStateVersion.collectAsState()
    val lockSnapshot = remember(lockVersion, vaultConfigVersion) {
        com.hrshd1eux.imava.core.util.AppLockManager.getLockedSnapshot(context)
    }

    val storageStats by viewModel.storageBreakdown.collectAsState()
    val isDeepScanning by viewModel.isDeepScanning.collectAsState()
    val lastDeepScanCount by viewModel.lastDeepScanCount.collectAsState()
    val lastDeepScanTimestamp by viewModel.lastDeepScanTimestamp.collectAsState()
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var hasAllFilesAccess by remember {
        mutableStateOf(
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R ||
                android.os.Environment.isExternalStorageManager()
        )
    }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasAllFilesAccess =
                    android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R ||
                        android.os.Environment.isExternalStorageManager()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
    var bucketToWiFiDrop by remember { mutableStateOf<BucketInfo?>(null) }

    val numCols = when (albumLayoutMode) {
        MainViewModel.AlbumLayoutMode.LIST -> 1
        MainViewModel.AlbumLayoutMode.GRID_2 -> 2
        MainViewModel.AlbumLayoutMode.GRID_3 -> 3
        MainViewModel.AlbumLayoutMode.GRID_4 -> 4
    }

    val albumsListContent = @Composable {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = if (isWideScreen) 32.dp else 100.dp)
        ) {

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = MaterialTheme.shapes.medium
                        )
                        .clickable { viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Search }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.action_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    com.hrshd1eux.imava.ui.common.AutoFitText(
                        text = stringResource(R.string.search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        minFontSize = 10.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }


            if (throwbackMemories.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.padding(bottom = 16.dp)) {
                        com.hrshd1eux.imava.ui.timeline.MemoriesStoriesHeader(
                            memories = throwbackMemories,
                            onStoryClick = { story ->
                                viewModel.activeMemoryStory = story
                            },
                            onDismiss = {
                                viewModel.dismissMemoriesFor24Hours()
                            }
                        )
                    }
                }
            }


            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .clickable { onStorageDoctorClick() }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(R.string.doctor_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = stringResource(R.string.doctor_analyze, storageStats.formattedTotal),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.doctor_photos_count, storageStats.photosCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = storageStats.formattedPhotos,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.doctor_videos_count, storageStats.videosCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = storageStats.formattedVideos,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.doctor_vault_count, storageStats.vaultCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = storageStats.formattedVault,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.doctor_trash_count, storageStats.trashCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = storageStats.formattedTrash,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (!hasAllFilesAccess) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .clickable(enabled = !isDeepScanning) {
                            com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                            viewModel.triggerDeepScan(forceFullScan = false)
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.settings_deep_scan_started),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isDeepScanning) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = stringResource(R.string.albums_quick_scan_cd),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.albums_deep_scan_banner_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    isDeepScanning -> stringResource(R.string.scanning_device)
                                    !hasAllFilesAccess -> stringResource(R.string.albums_deep_scan_permission_hint)
                                    lastDeepScanTimestamp > 0L || lastDeepScanCount > 0 ->
                                        stringResource(R.string.albums_deep_scan_banner_cached_fmt, lastDeepScanCount)
                                    else -> stringResource(R.string.albums_deep_scan_banner_desc)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!hasAllFilesAccess && !isDeepScanning) {
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                                    try {
                                        val intent = android.content.Intent(
                                            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION
                                        ).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        try {
                                            context.startActivity(
                                                android.content.Intent(
                                                    android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION
                                                )
                                            )
                                        } catch (e: Exception) {
                                            android.widget.Toast.makeText(
                                                context,
                                                context.getString(R.string.settings_storage_open_error_fmt, e.message ?: ""),
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_grant_access),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }


            item {
                AlbumRowItem(
                    icon = Icons.Rounded.Favorite,
                    title = stringResource(R.string.category_favorites),
                    count = favorites.size,
                    isSelected = isWideScreen && activeCategory == "Favorites",
                    onClick = {
                        viewModel.currentBucketId = null
                        viewModel.currentBucketName = null
                        viewModel.currentCategoryName = "Favorites"
                        if (!isWideScreen) {
                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                        }
                    }
                )
            }


            item {
                AlbumRowItem(
                    icon = Icons.Rounded.PlayCircle,
                    title = stringResource(R.string.category_videos),
                    count = videosCount,
                    isSelected = isWideScreen && activeCategory == "Videos",
                    onClick = {
                        viewModel.currentBucketId = null
                        viewModel.currentBucketName = null
                        viewModel.currentCategoryName = "Videos"
                        if (!isWideScreen) {
                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                        }
                    }
                )
            }


            if (!isStealthMode) {
                item {
                    val unlockVaultTitle = stringResource(R.string.unlock_vault_title)
                    val unlockVaultSubtitle = stringResource(R.string.unlock_vault_desc)
                    AlbumRowItem(
                        icon = if (isVaultDisabled || !isPinConfigured) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        title = stringResource(R.string.category_vault),
                        count = hidden.size,
                        isSelected = isWideScreen && activeCategory == "Hidden Vault",
                        onClick = {
                            if (isVaultDisabled || !isPinConfigured) {
                                viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.VaultSetup
                                return@AlbumRowItem
                            }

                            val activity = context.findActivity()
                            val isBiometricEnabled = vaultPrefs.getBoolean("vault_biometric_enabled", false)
                            if (isBiometricEnabled && activity != null) {
                                com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
                                    activity = activity,
                                    title = unlockVaultTitle,
                                    subtitle = unlockVaultSubtitle,
                                    onSuccess = {
                                        viewModel.unlockVault()
                                        viewModel.currentBucketId = null
                                        viewModel.currentBucketName = null
                                        viewModel.currentCategoryName = "Hidden Vault"
                                        if (!isWideScreen) {
                                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                                        }
                                    },
                                    onError = { _ ->
                                        showHiddenLockedDialog = true
                                    }
                                )
                            } else {
                                showHiddenLockedDialog = true
                            }
                        }
                    )
                }
            }


            item {
                val isTrashLocked = com.hrshd1eux.imava.core.util.AppLockManager.isTrashLocked(context)
                val isTrashConfigured = com.hrshd1eux.imava.core.util.AppLockManager.isTrashLockActive(context)
                val unlockTrashTitle = stringResource(R.string.unlock_trash_title)
                val unlockTrashSubtitle = stringResource(R.string.unlock_trash_desc)
                val trashSubtitle = if (isTrashConfigured && isTrashLocked) {
                    stringResource(R.string.trash_locked_subtitle)
                } else if (storageStats.trashBytes > 0) {
                    storageStats.formattedTrash
                } else if (isTrashConfigured) {
                    stringResource(R.string.trash_unlocked_subtitle)
                } else null

                AlbumRowItem(
                    icon = Icons.Rounded.Delete,
                    title = stringResource(R.string.category_trash),
                    count = if (isTrashLocked) 0 else trashed.size,
                    subtitle = trashSubtitle,
                    actionLabel = if (isTrashLocked) stringResource(R.string.label_locked) else null,
                    actionIcon = if (isTrashLocked) Icons.Rounded.Lock else null,
                    isSelected = isWideScreen && activeCategory == "Trash",
                    onClick = {
                        if (isTrashLocked) {
                            val activity = context.findActivity()
                            if (activity != null) {
                                com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
                                    activity = activity,
                                    title = unlockTrashTitle,
                                    subtitle = unlockTrashSubtitle,
                                    onSuccess = {
                                        com.hrshd1eux.imava.core.util.AppLockManager.markTrashUnlockedForSession()
                                        com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                        viewModel.currentBucketId = null
                                        viewModel.currentBucketName = null
                                        viewModel.currentCategoryName = "Trash"
                                        if (!isWideScreen) {
                                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                                        }
                                    },
                                    onError = { err ->
                                        android.widget.Toast.makeText(context, context.getString(R.string.trash_locked_err_fmt, err), android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                )
                            } else {
                                android.widget.Toast.makeText(context, context.getString(R.string.trash_biometric_required), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            viewModel.currentBucketId = null
                            viewModel.currentBucketName = null
                            viewModel.currentCategoryName = "Trash"
                            if (!isWideScreen) {
                                viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                            }
                        }
                    }
                )
            }


            item {
                AlbumRowItem(
                    icon = Icons.Rounded.CleaningServices,
                    title = stringResource(R.string.duplicate_finder_title),
                    count = 0,
                    subtitle = stringResource(R.string.duplicate_finder_desc),
                    onClick = {
                        viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.DuplicateFinder
                    }
                )
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.smart_albums_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            item {
                AlbumRowItem(
                    icon = Icons.Rounded.Videocam,
                    title = stringResource(R.string.smart_album_huge_videos),
                    count = smartAlbumCounts.hugeVideos,
                    isSelected = isWideScreen && activeCategory == "Smart:HugeVideos",
                    onClick = {
                        viewModel.currentBucketId = null
                        viewModel.currentBucketName = null
                        viewModel.currentCategoryName = "Smart:HugeVideos"
                        if (!isWideScreen) {
                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                        }
                    }
                )
            }

            item {
                AlbumRowItem(
                    icon = Icons.Rounded.BurstMode,
                    title = stringResource(R.string.smart_album_burst_shots),
                    count = smartAlbumCounts.burstShots,
                    isSelected = isWideScreen && activeCategory == "Smart:BurstShots",
                    onClick = {
                        viewModel.currentBucketId = null
                        viewModel.currentBucketName = null
                        viewModel.currentCategoryName = "Smart:BurstShots"
                        if (!isWideScreen) {
                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                        }
                    }
                )
            }

            item {
                AlbumRowItem(
                    icon = Icons.Rounded.DateRange,
                    title = stringResource(R.string.smart_album_this_year),
                    count = smartAlbumCounts.thisYear,
                    isSelected = isWideScreen && activeCategory == "Smart:ThisYear",
                    onClick = {
                        viewModel.currentBucketId = null
                        viewModel.currentBucketName = null
                        viewModel.currentCategoryName = "Smart:ThisYear"
                        if (!isWideScreen) {
                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                        }
                    }
                )
            }

            item {
                AlbumRowItem(
                    icon = Icons.Rounded.Screenshot,
                    title = stringResource(R.string.smart_album_screenshots),
                    count = smartAlbumCounts.screenshots,
                    isSelected = isWideScreen && activeCategory == "Smart:Screenshots",
                    onClick = {
                        viewModel.currentBucketId = null
                        viewModel.currentBucketName = null
                        viewModel.currentCategoryName = "Smart:Screenshots"
                        if (!isWideScreen) {
                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                        }
                    }
                )
            }

            item {
                AlbumRowItem(
                    icon = Icons.AutoMirrored.Rounded.Label,
                    title = stringResource(R.string.smart_album_tagged),
                    count = smartAlbumCounts.tagged,
                    isSelected = isWideScreen && activeCategory == "Smart:Tagged",
                    onClick = {
                        viewModel.currentBucketId = null
                        viewModel.currentBucketName = null
                        viewModel.currentCategoryName = "Smart:Tagged"
                        if (!isWideScreen) {
                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                        }
                    }
                )
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(modifier = Modifier.height(12.dp))
            }


            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.albums_count_format, visibleBuckets.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {

                        IconButton(
                            onClick = {
                                com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                                viewModel.triggerDeepScan(forceFullScan = false)
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(R.string.settings_deep_scan_started),
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            },
                            enabled = !isDeepScanning
                        ) {
                            if (isDeepScanning) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = stringResource(R.string.albums_quick_scan_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Box {
                            IconButton(onClick = { showLayoutMenu = true }) {
                                Icon(
                                    imageVector = if (numCols == 1) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                    contentDescription = stringResource(R.string.album_change_layout_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showLayoutMenu,
                                onDismissRequest = { showLayoutMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.layout_list_view)) },
                                    onClick = {
                                        viewModel.setAlbumLayoutMode(MainViewModel.AlbumLayoutMode.LIST)
                                        showLayoutMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.layout_grid_2)) },
                                    onClick = {
                                        viewModel.setAlbumLayoutMode(MainViewModel.AlbumLayoutMode.GRID_2)
                                        showLayoutMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.layout_grid_3)) },
                                    onClick = {
                                        viewModel.setAlbumLayoutMode(MainViewModel.AlbumLayoutMode.GRID_3)
                                        showLayoutMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.layout_grid_4)) },
                                    onClick = {
                                        viewModel.setAlbumLayoutMode(MainViewModel.AlbumLayoutMode.GRID_4)
                                        showLayoutMenu = false
                                    }
                                )
                            }
                        }


                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = stringResource(R.string.album_sort_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sort_name_asc)) },
                                    leadingIcon = if (albumSortOrder == MainViewModel.AlbumSortOrder.NAME_ASC) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                    } else null,
                                    onClick = {
                                        viewModel.setAlbumSortOrder(MainViewModel.AlbumSortOrder.NAME_ASC)
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sort_count_desc)) },
                                    leadingIcon = if (albumSortOrder == MainViewModel.AlbumSortOrder.COUNT_DESC) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                    } else null,
                                    onClick = {
                                        viewModel.setAlbumSortOrder(MainViewModel.AlbumSortOrder.COUNT_DESC)
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sort_recent)) },
                                    leadingIcon = if (albumSortOrder == MainViewModel.AlbumSortOrder.RECENT) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                    } else null,
                                    onClick = {
                                        viewModel.setAlbumSortOrder(MainViewModel.AlbumSortOrder.RECENT)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }


            if (pinnedBuckets.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.album_pinned_section),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                if (numCols == 1) {
                    items(pinnedBuckets, key = { it.id }) { bucket ->
                        val liveCount = resolveAlbumCount(bucket)
                        val coverUri = resolveAlbumCoverUri(bucket)
                        val isBucketSelected = isWideScreen && activeCategory == null && (activeBucketId == bucket.id || (bucket.mergedBucketIds.isNotEmpty() && activeBucketId in bucket.mergedBucketIds))
                        AlbumRowItem(
                            icon = Icons.Rounded.Folder,
                            coverUri = coverUri,
                            fallbackCoverUris = if (customAlbumCovers[bucket.id] != null) listOfNotNull(bucket.coverUri) + bucket.fallbackCoverUris else bucket.fallbackCoverUris,
                            title = bucket.name,
                            count = liveCount,
                            subtitle = if (bucket.paths.size > 1) stringResource(R.string.folder_locations, bucket.paths.size) else null,
                            actionIcon = Icons.Rounded.PushPin,
                            isSelected = isBucketSelected,
                            onClick = { openBucket(bucket) },
                            onLongClick = { activeOptionsBucket = bucket }
                        )
                    }
                } else {
                    val chunkedPinned = pinnedBuckets.chunked(numCols)
                    items(chunkedPinned, key = { row -> row.map { it.id }.joinToString("-") }) { rowBuckets ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowBuckets.forEach { bucket ->
                                val coverUri = resolveAlbumCoverUri(bucket)
                                val isBucketSelected = isWideScreen && activeCategory == null && (activeBucketId == bucket.id || (bucket.mergedBucketIds.isNotEmpty() && activeBucketId in bucket.mergedBucketIds))
                                Box(modifier = Modifier.weight(1f)) {
                                    AlbumGridCard(
                                        bucket = bucket,
                                        coverUri = coverUri,
                                        isPinned = true,
                                        isLocked = lockSnapshot.isConfiguredLocked(bucket.id, bucket.name, bucket.path),
                                        isSelected = isBucketSelected,
                                        onClick = { openBucket(bucket) },
                                        onLongClick = { activeOptionsBucket = bucket },
                                        layoutMode = albumLayoutMode
                                    )
                                }
                            }
                            for (i in rowBuckets.size until numCols) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            if (visibleBuckets.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.no_albums_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                if (numCols == 1) {
                    items(unpinnedBuckets, key = { it.id }) { bucket ->
                        val liveCount = resolveAlbumCount(bucket)
                        val coverUri = resolveAlbumCoverUri(bucket)
                        val isBucketSelected = isWideScreen && activeCategory == null && (activeBucketId == bucket.id || (bucket.mergedBucketIds.isNotEmpty() && activeBucketId in bucket.mergedBucketIds))
                        AlbumRowItem(
                            icon = Icons.Rounded.Folder,
                            coverUri = coverUri,
                            fallbackCoverUris = if (customAlbumCovers[bucket.id] != null) listOfNotNull(bucket.coverUri) + bucket.fallbackCoverUris else bucket.fallbackCoverUris,
                            title = bucket.name,
                            count = liveCount,
                            subtitle = if (bucket.paths.size > 1) stringResource(R.string.folder_locations, bucket.paths.size) else null,
                            isSelected = isBucketSelected,
                            onClick = { openBucket(bucket) },
                            onLongClick = { activeOptionsBucket = bucket }
                        )
                    }
                } else {
                    val chunkedUnpinned = unpinnedBuckets.chunked(numCols)
                    items(chunkedUnpinned, key = { row -> row.map { it.id }.joinToString("-") }) { rowBuckets ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowBuckets.forEach { bucket ->
                                val coverUri = resolveAlbumCoverUri(bucket)
                                val isBucketSelected = isWideScreen && activeCategory == null && (activeBucketId == bucket.id || (bucket.mergedBucketIds.isNotEmpty() && activeBucketId in bucket.mergedBucketIds))
                                Box(modifier = Modifier.weight(1f)) {
                                    AlbumGridCard(
                                        bucket = bucket,
                                        coverUri = coverUri,
                                        isPinned = false,
                                        isLocked = lockSnapshot.isConfiguredLocked(bucket.id, bucket.name, bucket.path),
                                        isSelected = isBucketSelected,
                                        onClick = { openBucket(bucket) },
                                        onLongClick = { activeOptionsBucket = bucket },
                                        layoutMode = albumLayoutMode
                                    )
                                }
                            }
                            for (i in rowBuckets.size until numCols) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .width(360.dp)
                        .fillMaxHeight()
                ) {
                    albumsListContent()
                }

                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    val activeTitle = when {
                        activeCategory == "Favorites" -> stringResource(R.string.category_favorites)
                        activeCategory == "Videos" -> stringResource(R.string.category_videos)
                        activeCategory == "Trash" -> stringResource(R.string.category_trash)
                        activeCategory == "Hidden Vault" -> stringResource(R.string.category_vault)
                        activeCategory == "Smart:HugeVideos" -> stringResource(R.string.smart_album_huge_videos)
                        activeCategory == "Smart:BurstShots" -> stringResource(R.string.smart_album_burst_shots)
                        activeCategory == "Smart:ThisYear" -> stringResource(R.string.smart_album_this_year)
                        activeCategory == "Smart:Screenshots" -> stringResource(R.string.smart_album_screenshots)
                        activeCategory == "Smart:Tagged" -> stringResource(R.string.smart_album_tagged)
                        activeCategory != null -> activeCategory!!
                        viewModel.currentBucketName != null -> viewModel.currentBucketName
                        else -> null
                    }

                    if (activeTitle != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = activeTitle,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val count = when (activeCategory) {
                                        "Favorites" -> favorites.size
                                        "Videos" -> videosCount
                                        "Trash" -> trashed.size
                                        "Hidden Vault" -> hidden.size
                                        "Smart:HugeVideos" -> smartAlbumCounts.hugeVideos
                                        "Smart:BurstShots" -> smartAlbumCounts.burstShots
                                        "Smart:ThisYear" -> smartAlbumCounts.thisYear
                                        "Smart:Screenshots" -> smartAlbumCounts.screenshots
                                        "Smart:Tagged" -> smartAlbumCounts.tagged
                                        else -> activeBucketId?.let { bId -> visibleBuckets.find { it.id == bId }?.count } ?: 0
                                    }
                                    Text(
                                        text = stringResource(R.string.items_count_fmt, count),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                if (activeCategory == "Trash") {
                                    Button(
                                        onClick = { showEmptyTrashConfirm = true },
                                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.empty_trash))
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        TimelineScreen(
                            viewModel = viewModel,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    modifier = Modifier.size(64.dp)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.dual_pane_select_album),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        } else {
            albumsListContent()
        }

        if (activeOptionsBucket != null) {
            val bucket = activeOptionsBucket!!
            val isCustomAlbum = !systemFolderNames.contains(bucket.name)
            val isPinned = pinnedBucketIds.contains(bucket.id.toString())

            val isAlbumLockedConfigured = com.hrshd1eux.imava.core.util.AppLockManager.isAlbumConfiguredLocked(context, bucket.id, bucket.name, bucket.path)
            val isAutoScrub = viewModel.isAutoScrubEnabled(bucket.id)
            val isRootSystemAlbum = bucket.name.equals("Camera", ignoreCase = true) ||
                    bucket.name.equals("DCIM", ignoreCase = true) ||
                    bucket.name.equals("Pictures", ignoreCase = true) ||
                    bucket.name.equals("Download", ignoreCase = true) ||
                    bucket.name.equals("Downloads", ignoreCase = true) ||
                    bucket.name.equals("Movies", ignoreCase = true) ||
                    bucket.name.equals("Screenshots", ignoreCase = true) ||
                    bucket.path.equals(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES).absolutePath, ignoreCase = true) ||
                    bucket.path.equals(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DCIM).absolutePath, ignoreCase = true) ||
                    bucket.path.equals(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS).absolutePath, ignoreCase = true) ||
                    bucket.path.equals(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES).absolutePath, ignoreCase = true)

            AlertDialog(
                onDismissRequest = { activeOptionsBucket = null },
                shape = RoundedCornerShape(24.dp),
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bucket.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = stringResource(R.string.items_count_fmt, bucket.count),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Section 1: Organization
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(6.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            viewModel.togglePinBucket(bucket.id)
                                            activeOptionsBucket = null
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.PushPin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(if (isPinned) stringResource(R.string.album_unpin) else stringResource(R.string.album_pin_top), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(stringResource(R.string.album_pin_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 8.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            viewModel.excludeBucket(bucket.id)
                                            activeOptionsBucket = null
                                            android.widget.Toast.makeText(context, context.getString(R.string.album_hidden_toast), android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stringResource(R.string.album_exclude), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(stringResource(R.string.album_exclude_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }

                                if (bucket.count > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 8.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                val b = bucket
                                                activeOptionsBucket = null
                                                bucketToMoveAll = b
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(stringResource(R.string.album_move_all_out), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text(stringResource(R.string.album_move_all_out_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }

                                if (isCustomAlbum) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 8.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                activeOptionsBucket = null
                                                viewModel.shareAlbum(context, bucket.id, bucket.name)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(stringResource(R.string.album_share), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text(stringResource(R.string.album_share_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        // Section 2: Privacy & Protection
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(6.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (isAlbumLockedConfigured) {
                                                com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
                                                    activity = context,
                                                    title = context.getString(R.string.album_unlock_title),
                                                    subtitle = context.getString(R.string.album_unlock_subtitle_fmt, bucket.name),
                                                    onSuccess = {
                                                        com.hrshd1eux.imava.core.util.AppLockManager.unlockAlbum(context, bucket.id, bucket.name, bucket.path)
                                                        viewModel.refreshAll()
                                                        activeOptionsBucket = null
                                                        android.widget.Toast.makeText(context, context.getString(R.string.album_unlocked_toast), android.widget.Toast.LENGTH_SHORT).show()
                                                    },
                                                    onError = { err ->
                                                        android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show()
                                                    }
                                                )
                                            } else {
                                                com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
                                                    activity = context,
                                                    title = context.getString(R.string.album_lock_title),
                                                    subtitle = context.getString(R.string.album_lock_subtitle_fmt, bucket.name),
                                                    onSuccess = {
                                                        com.hrshd1eux.imava.core.util.AppLockManager.lockAlbum(context, bucket.id, bucket.name, bucket.path)
                                                        viewModel.refreshAll()
                                                        activeOptionsBucket = null
                                                        android.widget.Toast.makeText(context, context.getString(R.string.album_locked_bio_toast), android.widget.Toast.LENGTH_SHORT).show()
                                                    },
                                                    onError = { err ->
                                                        android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show()
                                                    }
                                                )
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isAlbumLockedConfigured) Icons.Rounded.LockOpen else Icons.Rounded.Fingerprint,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(if (isAlbumLockedConfigured) stringResource(R.string.album_unlock) else stringResource(R.string.album_lock_bio), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(if (isAlbumLockedConfigured) stringResource(R.string.album_unlock_desc) else stringResource(R.string.album_lock_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 8.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val b = bucket
                                            activeOptionsBucket = null
                                            bucketToScrub = b
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stringResource(R.string.album_scrub_meta), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(stringResource(R.string.album_scrub_meta_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 8.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val newState = viewModel.toggleAutoScrubBucket(bucket.id)
                                            activeOptionsBucket = null
                                            com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                            android.widget.Toast.makeText(
                                                context,
                                                if (newState) context.getString(R.string.auto_scrub_enabled_toast, bucket.name) else context.getString(R.string.auto_scrub_disabled_toast, bucket.name),
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stringResource(R.string.album_auto_scrub), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(if (isAutoScrub) stringResource(R.string.album_auto_scrub_on) else stringResource(R.string.album_auto_scrub_off), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 8.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val b = bucket
                                            activeOptionsBucket = null
                                            bucketToWiFiDrop = b
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.WifiTethering, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stringResource(R.string.album_wifi_drop), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(stringResource(R.string.album_wifi_drop_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        // Section 3: Danger Zone (Custom Albums only)
                        if (!isRootSystemAlbum) {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            showDeleteAlbumConfirm = true
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stringResource(R.string.delete_album), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                                        Text(stringResource(R.string.album_delete_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error.copy(alpha = 0.8f))
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeOptionsBucket = null }) { Text(stringResource(R.string.action_done)) }
                }
            )

            if (showEmptyTrashConfirm) {
                AlertDialog(
                    onDismissRequest = { showEmptyTrashConfirm = false },
                    icon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    title = { Text(stringResource(R.string.album_empty_trash_title)) },
                    text = { Text(stringResource(R.string.album_empty_trash_desc)) },
                    confirmButton = {
                        Button(
                            onClick = {
                                showEmptyTrashConfirm = false
                                viewModel.emptyTrash(context)
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(stringResource(R.string.empty_trash))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showEmptyTrashConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
                    }
                )
            }

            if (showDeleteAlbumConfirm) {
                AlertDialog(
                    onDismissRequest = { showDeleteAlbumConfirm = false },
                    icon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    title = { Text(stringResource(R.string.album_delete_confirm_title, bucket.name)) },
                    text = {
                        Column {
                            if (bucket.paths.size > 1) {
                                Text(
                                    text = stringResource(R.string.album_unifies_locations_fmt, bucket.paths.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                            Text(stringResource(R.string.album_delete_choose_desc))
                            Spacer(modifier = Modifier.height(16.dp))

                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    showDeleteAlbumConfirm = false
                                    viewModel.deleteAlbum(context, bucket.id, bucket.name, bucket.path, deleteMedia = false)
                                    activeOptionsBucket = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Text(stringResource(R.string.album_delete_only), style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        stringResource(R.string.album_delete_only_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    showDeleteAlbumConfirm = false
                                    viewModel.deleteAlbum(context, bucket.id, bucket.name, bucket.path, deleteMedia = true)
                                    activeOptionsBucket = null
                                },
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Text(stringResource(R.string.album_delete_media), style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        stringResource(R.string.album_delete_media_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onError.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { showDeleteAlbumConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
                    }
                )
            }
        }

        if (bucketToScrub != null) {
            val b = bucketToScrub!!
            ScrubAlbumDialog(
                albumName = b.name,
                itemCount = b.count,
                isScrubbing = isScrubbingAlbum,
                progressCurrent = scrubProgressCurrent,
                progressTotal = scrubProgressTotal,
                onDismiss = {
                    if (!isScrubbingAlbum) {
                        bucketToScrub = null
                    }
                },
                onConfirmScrub = { options ->
                    isScrubbingAlbum = true
                    scrubProgressCurrent = 0
                    scrubProgressTotal = b.count
                    viewModel.scrubAlbumMetadata(
                        context = context,
                        bucketId = b.id,
                        options = options,
                        onProgress = { current, total ->
                            scrubProgressCurrent = current
                            scrubProgressTotal = total
                        },
                        onComplete = { count ->
                            isScrubbingAlbum = false
                            bucketToScrub = null
                            if (count > 0) {
                                com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                android.widget.Toast.makeText(context, context.getString(R.string.toast_sanitized_count_album, count, b.name), android.widget.Toast.LENGTH_LONG).show()
                            } else {
                                android.widget.Toast.makeText(context, context.getString(R.string.toast_no_sanitization_needed, b.name), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            )
        }

        if (bucketToWiFiDrop != null) {
            val b = bucketToWiFiDrop!!
            val allVisible by viewModel.visibleMediaItems.collectAsState()
            val albumItems = remember(b, allVisible) {
                allVisible.filter { it.bucketId == b.id || (b.mergedBucketIds.isNotEmpty() && it.bucketId in b.mergedBucketIds) }
            }
            com.hrshd1eux.imava.ui.p2p.ImavaDropDialog(
                itemsToShare = albumItems,
                onDismissRequest = { bucketToWiFiDrop = null }
            )
        }

        if (bucketToMoveAll != null) {
            val b = bucketToMoveAll!!
            val allBuckets by viewModel.buckets.collectAsState()
            com.hrshd1eux.imava.ui.common.MoveCopyAlbumDialog(
                buckets = allBuckets,
                isCopy = false,
                currentBucketId = b.id,
                currentBucketIds = b.mergedBucketIds.toSet(),
                currentBucketPath = b.path,
                onDismiss = { bucketToMoveAll = null },
                onConfirm = { targetDir, isCopy ->
                    bucketToMoveAll = null
                    viewModel.moveOrCopyAlbumMedia(
                        context = context,
                        bucketId = b.id,
                        mergedBucketIds = b.mergedBucketIds,
                        targetDirectory = targetDir,
                        isCopy = isCopy
                    )
                }
            )
        }

        FloatingActionButton(
            onClick = { showCreateAlbumDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .padding(bottom = 80.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Icon(imageVector = Icons.Rounded.CreateNewFolder, contentDescription = stringResource(R.string.album_create_cd))
        }

        if (showCreateAlbumDialog) {
            AlertDialog(
                onDismissRequest = { 
                    showCreateAlbumDialog = false 
                    newAlbumName = ""
                },
                title = { Text(stringResource(R.string.create_new_album)) },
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
                            if (newAlbumName.isNotBlank()) {
                                viewModel.createEmptyAlbum(context, newAlbumName.trim())
                                showCreateAlbumDialog = false
                                newAlbumName = ""
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_create))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { 
                            showCreateAlbumDialog = false 
                            newAlbumName = ""
                        }
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (showHiddenLockedDialog) {
            com.hrshd1eux.imava.ui.vault.VaultUnlockDialog(
                onDismiss = { showHiddenLockedDialog = false },
                onUnlockSuccess = {
                    viewModel.unlockVault()
                    showHiddenLockedDialog = false
                    viewModel.currentBucketId = null
                    viewModel.currentBucketName = null
                    viewModel.currentCategoryName = "Hidden Vault"
                    viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                },
                onUnlockDecoy = {
                    viewModel.unlockDecoyVault(context)
                    showHiddenLockedDialog = false
                    viewModel.currentBucketId = null
                    viewModel.currentBucketName = null
                    viewModel.currentCategoryName = "Hidden Vault"
                    viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                }
            )
        }
    }
}

private fun buildCoverImageRequest(
    context: Context,
    coverUri: Uri,
    sizePx: Int
): coil.request.ImageRequest =
    coil.request.ImageRequest.Builder(context)
        .data(coverUri)
        .crossfade(false)
        .allowHardware(true)
        .size(sizePx, sizePx)
        .precision(coil.size.Precision.INEXACT)
        .diskCachePolicy(coil.request.CachePolicy.ENABLED)
        .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
        .build()

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumGridCard(
    bucket: BucketInfo,
    coverUri: Uri?,
    isPinned: Boolean,
    isLocked: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    layoutMode: MainViewModel.AlbumLayoutMode
) {
    val context = LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val coverCandidates = remember(coverUri, bucket.fallbackCoverUris) {
        (listOfNotNull(coverUri) + bucket.fallbackCoverUris).distinct()
    }
    var coverIndex by remember(coverCandidates) { mutableStateOf(0) }
    val activeCoverUri = coverCandidates.getOrNull(coverIndex)
    val coverRequest = remember(activeCoverUri) {
        activeCoverUri?.let { buildCoverImageRequest(context, it, 320) }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isSelected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
                } else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    onLongClick()
                }
            ),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (coverRequest != null) {
                    AsyncImage(
                        model = coverRequest,
                        contentDescription = bucket.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        onError = {
                            if (coverIndex < coverCandidates.size) {
                                coverIndex += 1
                            }
                        }
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                }

                if (isPinned) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = stringResource(R.string.album_pinned_section),
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                if (isLocked) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(if (isPinned) Alignment.TopStart else Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.label_locked), modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .defaultMinSize(
                        minHeight = when (layoutMode) {
                            MainViewModel.AlbumLayoutMode.GRID_4 -> 44.dp
                            MainViewModel.AlbumLayoutMode.GRID_3 -> 50.dp
                            else -> 56.dp
                        }
                    )
            ) {
                com.hrshd1eux.imava.ui.common.AutoFitText(
                    text = bucket.name,
                    style = when (layoutMode) {
                        MainViewModel.AlbumLayoutMode.GRID_4 -> MaterialTheme.typography.labelSmall
                        MainViewModel.AlbumLayoutMode.GRID_3 -> MaterialTheme.typography.bodySmall
                        else -> MaterialTheme.typography.bodyMedium
                    }.copy(
                        lineHeight = when (layoutMode) {
                            MainViewModel.AlbumLayoutMode.GRID_4 -> 13.sp
                            MainViewModel.AlbumLayoutMode.GRID_3 -> 15.sp
                            else -> 18.sp
                        }
                    ),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    minFontSize = when (layoutMode) {
                        MainViewModel.AlbumLayoutMode.GRID_4 -> 9.sp
                        MainViewModel.AlbumLayoutMode.GRID_3 -> 10.sp
                        else -> 11.sp
                    },
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitleText = when {
                    layoutMode == MainViewModel.AlbumLayoutMode.GRID_4 -> "${bucket.count}"
                    layoutMode == MainViewModel.AlbumLayoutMode.GRID_3 -> if (bucket.paths.size > 1) "${bucket.count} (${bucket.paths.size})" else "${bucket.count}"
                    else -> if (bucket.paths.size > 1) stringResource(R.string.album_count_locations_fmt, bucket.count, bucket.paths.size) else "${bucket.count}"
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumRowItem(
    icon: ImageVector,
    coverUri: Uri? = null,
    title: String,
    count: Int,
    subtitle: String? = null,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    fallbackCoverUris: List<Uri> = emptyList()
) {
    val context = LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val rowCandidates = remember(coverUri, fallbackCoverUris) {
        (listOfNotNull(coverUri) + fallbackCoverUris).distinct()
    }
    var rowCoverIndex by remember(rowCandidates) { mutableStateOf(0) }
    val activeRowCover = rowCandidates.getOrNull(rowCoverIndex)
    val rowCoverRequest = remember(activeRowCover) {
        activeRowCover?.let { buildCoverImageRequest(context, it, 160) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (isSelected) {
                    Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                        .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                } else Modifier
            )
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            onLongClick()
                        }
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                }
            )
            .padding(vertical = 10.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rowCoverRequest != null) {
            AsyncImage(
                model = rowCoverRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                onError = {
                    if (rowCoverIndex < rowCandidates.size) {
                        rowCoverIndex += 1
                    }
                }
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.shapes.small
                    )
                    .padding(10.dp)
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (actionLabel != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (actionIcon != null) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (actionIcon != null) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (count > 0 || subtitle == null) {
                    Text(
                        text = if (subtitle != null && count == 0) stringResource(R.string.album_scan_label) else count.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
