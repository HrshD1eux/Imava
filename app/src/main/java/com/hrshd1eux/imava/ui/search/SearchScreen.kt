package com.hrshd1eux.imava.ui.search

import android.content.Context
import com.hrshd1eux.imava.core.util.findActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.hrshd1eux.imava.ui.common.ImavaTestTags
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.model.formattedDuration
import com.hrshd1eux.imava.data.model.isVideo
import com.hrshd1eux.imava.ui.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val advancedFilter by viewModel.advancedFilterState.collectAsState()
    var showAdvancedFilterDialog by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) {}
            .clipToBounds()
    ) {
        BackHandler {
            viewModel.setSearchQuery("")
            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Albums
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag(ImavaTestTags.SCREEN_SEARCH)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    viewModel.setSearchQuery("")
                    viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Albums
                }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    placeholder = {
                        com.hrshd1eux.imava.ui.common.AutoFitText(
                            text = stringResource(R.string.search_placeholder),
                            maxLines = 1,
                            minFontSize = 10.sp
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.search_clear_cd))
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
                var showSecretVaultUnlockDialog by remember { mutableStateOf(false) }
                val context = LocalContext.current

                LaunchedEffect(searchQuery) {
                    val prefs = context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE)
                    val secretTrigger = prefs.getString("vault_secret_trigger", "#vault") ?: "#vault"
                    val isVaultDisabled = prefs.getBoolean("vault_disabled", false)
                    val isStealthMode = prefs.getBoolean("vault_stealth_mode", false)
                    val isBiometricEnabled = prefs.getBoolean("vault_biometric_enabled", false)
                    val query = searchQuery.trim()
                    if (isStealthMode && !isVaultDisabled && query.isNotEmpty() && query == secretTrigger.trim()) {
                        val activity = context.findActivity()
                        if (isBiometricEnabled && activity != null) {
                            com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
                                activity = activity,
                                title = context.getString(R.string.unlock_vault_title),
                                subtitle = context.getString(R.string.search_stealth_subtitle),
                                onSuccess = {
                                    viewModel.setSearchQuery("")
                                    viewModel.unlockVault()
                                    viewModel.currentBucketId = null
                                    viewModel.currentBucketName = null
                                    viewModel.currentCategoryName = "Hidden Vault"
                                    viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                                },
                                onError = { _ ->
                                    showSecretVaultUnlockDialog = true
                                }
                            )
                        } else {
                            showSecretVaultUnlockDialog = true
                        }
                    }
                }

                if (showSecretVaultUnlockDialog) {
                    com.hrshd1eux.imava.ui.vault.VaultUnlockDialog(
                        onDismiss = {
                            showSecretVaultUnlockDialog = false
                            viewModel.setSearchQuery("")
                        },
                        onUnlockSuccess = {
                            showSecretVaultUnlockDialog = false
                            viewModel.setSearchQuery("")
                            viewModel.unlockVault()
                            viewModel.currentBucketId = null
                            viewModel.currentBucketName = null
                            viewModel.currentCategoryName = "Hidden Vault"
                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                        },
                        onUnlockDecoy = {
                            showSecretVaultUnlockDialog = false
                            viewModel.setSearchQuery("")
                            viewModel.unlockDecoyVault(context)
                            viewModel.currentBucketId = null
                            viewModel.currentBucketName = null
                            viewModel.currentCategoryName = "Hidden Vault"
                            viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.Photos
                        }
                    )
                }
            }

            // Quick Metadata Filter Chips Row
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilterChip(
                        selected = advancedFilter.isActive,
                        onClick = { showAdvancedFilterDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (advancedFilter.isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                            )
                        },
                        label = {
                            Text(
                                text = if (advancedFilter.isActive) stringResource(R.string.search_filters_count, advancedFilter.activeFilterCount) else stringResource(R.string.search_filters_label),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (advancedFilter.isActive) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }

                item {
                    val isSelected = advancedFilter.fileSize == FileSizeFilter.OVER_500MB
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val next = advancedFilter.copy(fileSize = if (isSelected) FileSizeFilter.ANY else FileSizeFilter.OVER_500MB)
                            viewModel.setAdvancedFilterState(next)
                        },
                        label = { Text(stringResource(FileSizeFilter.OVER_500MB.labelRes), style = MaterialTheme.typography.labelSmall) }
                    )
                }

                item {
                    val isSelected = advancedFilter.resolution == ResolutionFilter.UHD_4K
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val next = advancedFilter.copy(resolution = if (isSelected) ResolutionFilter.ANY else ResolutionFilter.UHD_4K)
                            viewModel.setAdvancedFilterState(next)
                        },
                        label = { Text(stringResource(ResolutionFilter.UHD_4K.labelRes), style = MaterialTheme.typography.labelSmall) }
                    )
                }

                item {
                    val isSelected = advancedFilter.resolution == ResolutionFilter.PANORAMA
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val next = advancedFilter.copy(resolution = if (isSelected) ResolutionFilter.ANY else ResolutionFilter.PANORAMA)
                            viewModel.setAdvancedFilterState(next)
                        },
                        label = { Text(stringResource(ResolutionFilter.PANORAMA.labelRes), style = MaterialTheme.typography.labelSmall) }
                    )
                }

                item {
                    val isSelected = advancedFilter.mediaType == MediaTypeFilterChoice.VIDEOS_ONLY
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val next = advancedFilter.copy(mediaType = if (isSelected) MediaTypeFilterChoice.ALL else MediaTypeFilterChoice.VIDEOS_ONLY)
                            viewModel.setAdvancedFilterState(next)
                        },
                        label = { Text(stringResource(MediaTypeFilterChoice.VIDEOS_ONLY.labelRes), style = MaterialTheme.typography.labelSmall) }
                    )
                }

                item {
                    val isSelected = advancedFilter.mediaType == MediaTypeFilterChoice.RAW_DNG
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val next = advancedFilter.copy(mediaType = if (isSelected) MediaTypeFilterChoice.ALL else MediaTypeFilterChoice.RAW_DNG)
                            viewModel.setAdvancedFilterState(next)
                        },
                        label = { Text(stringResource(MediaTypeFilterChoice.RAW_DNG.labelRes), style = MaterialTheme.typography.labelSmall) }
                    )
                }

                item {
                    val isSelected = advancedFilter.datePreset == DatePreset.THIS_MONTH
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            val next = advancedFilter.copy(datePreset = if (isSelected) DatePreset.ANY else DatePreset.THIS_MONTH)
                            viewModel.setAdvancedFilterState(next)
                        },
                        label = { Text(stringResource(DatePreset.THIS_MONTH.labelRes), style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            if (showAdvancedFilterDialog) {
                AdvancedFilterDialog(
                    initialState = advancedFilter,
                    onApply = {
                        viewModel.setAdvancedFilterState(it)
                        showAdvancedFilterDialog = false
                    },
                    onReset = {
                        viewModel.clearAdvancedFilter()
                        showAdvancedFilterDialog = false
                    },
                    onDismiss = { showAdvancedFilterDialog = false }
                )
            }

            if (advancedFilter.isActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val summaryList = listOfNotNull(
                        if (advancedFilter.mediaType != MediaTypeFilterChoice.ALL) stringResource(advancedFilter.mediaType.labelRes) else null,
                        if (advancedFilter.fileSize != FileSizeFilter.ANY) stringResource(advancedFilter.fileSize.labelRes) else null,
                        if (advancedFilter.resolution != ResolutionFilter.ANY) stringResource(advancedFilter.resolution.labelRes) else null,
                        if (advancedFilter.datePreset != DatePreset.ANY) stringResource(advancedFilter.datePreset.labelRes) else null,
                        if (advancedFilter.cameraModelQuery.isNotBlank()) stringResource(R.string.search_active_camera_fmt, advancedFilter.cameraModelQuery) else null
                    )
                    Text(
                        text = stringResource(R.string.search_active_prefix_fmt, summaryList.joinToString(" • ")),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewModel.clearAdvancedFilter() }) {
                        Text(stringResource(R.string.action_reset), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (searchQuery.isBlank() && !advancedFilter.isActive) {
                val tags by viewModel.allDistinctTags.collectAsState()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.search_custom_tags_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    val defaultTags = listOf("favorites", "nature", "trip", "family", "camera", "screenshot")
                    val displayTags = (tags + defaultTags).distinct()

                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)
                    ) {
                        displayTags.forEach { tag ->
                            SuggestionChip(
                                onClick = { viewModel.setSearchQuery("#$tag") },
                                label = { Text("#$tag") }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.search_quick_filters_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
                    ) {
                        listOf(
                                    stringResource(R.string.filter_media_photos) to "photo",
                                    stringResource(R.string.filter_media_videos) to "mp4",
                                    stringResource(R.string.search_chip_png) to "png",
                                    stringResource(R.string.search_chip_jpg) to "jpg",
                                    stringResource(R.string.smart_album_screenshots) to "Screenshot"
                                ).forEach { (label, query) ->
                            SuggestionChip(
                                onClick = { viewModel.setSearchQuery(query) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = if (searchResults.size == 1) stringResource(R.string.search_found_one) else stringResource(R.string.search_found_plural, searchResults.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                if (searchResults.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank()) stringResource(R.string.search_empty_query, searchQuery) else stringResource(R.string.search_empty_filters),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(bottom = 80.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(searchResults, key = { it.id }) { item ->
                            SearchResultGridCell(
                                item = item,
                                onClick = {
                                    viewModel.setCustomViewerMediaItems(searchResults)
                                    viewModel.activeMediaItem = item
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchResultGridCell(
    item: MediaItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val imageRequest = remember(item.uri, item.dateTaken) {
        coil.request.ImageRequest.Builder(context)
            .data(item.uri)
            .crossfade(false)
            .allowHardware(true)
            .size(280, 280)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .memoryCacheKey("${item.uri}_${item.dateTaken}")
            .precision(coil.size.Precision.INEXACT)
            .error(android.R.drawable.ic_menu_report_image)
            .fallback(android.R.drawable.ic_menu_report_image)
            .build()
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (item is MediaItem.Video) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                        shape = MaterialTheme.shapes.extraSmall
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_video),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.height(12.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = item.formattedDuration,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
