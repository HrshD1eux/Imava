package com.hrshd1eux.imava.ui.timeline

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChanged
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.hrshd1eux.imava.ui.MediaFilterType
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import com.hrshd1eux.imava.ui.common.ImavaTestTags
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.ui.text.font.FontWeight
import android.content.Context
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.model.formattedDuration
import com.hrshd1eux.imava.data.model.isVideo
import com.hrshd1eux.imava.data.model.TimelineItem
import com.hrshd1eux.imava.ui.MainViewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import com.hrshd1eux.imava.ui.vault.VaultAddMediaDialog

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimelineScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val lazyPagingItems = viewModel.pagingDataFlow.collectAsLazyPagingItems()
    val context = LocalContext.current
    val selectionState = viewModel.selectionState

    val visibleItems by viewModel.visibleMediaItems.collectAsState()
    val currentCategory by viewModel.currentCategoryNameFlow.collectAsState()
    val isDecoyVault by viewModel.isDecoyVaultFlow.collectAsState()
    var headerToMediaIdsMap by remember { mutableStateOf<Map<String, List<Long>>>(emptyMap()) }
    val inSelectionMode = selectionState.inSelectionMode
    var showVaultAddMediaDialog by remember { mutableStateOf(false) }

    val externalPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importUrisToVault(context, uris) { count ->
                if (count > 0) {
                    try { com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context) } catch (_: Exception) {}
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.vault_import_success_toast_fmt, count),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }
    LaunchedEffect(visibleItems, currentCategory, inSelectionMode) {
        // Option B optimization: Do NOT run expensive O(N) groupBy on 70k items during cold start or normal scrolling.
        // Only compute date header mapping when user actively enters multi-selection mode.
        if (!inSelectionMode) {
            if (headerToMediaIdsMap.isNotEmpty()) headerToMediaIdsMap = emptyMap()
            return@LaunchedEffect
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            headerToMediaIdsMap = visibleItems.groupBy(
                keySelector = { viewModel.getHeaderTitleForMedia(it, currentCategory) },
                valueTransform = { it.id }
            )
        }
    }

    var zoomAccumulator by remember { mutableFloatStateOf(1f) }

    val gridState = rememberLazyGridState()
    val staggeredGridState = rememberLazyStaggeredGridState()

    LaunchedEffect(Unit) {
        viewModel.scrollToTopEvents.collect {
            if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) {
                if (staggeredGridState.firstVisibleItemIndex < 40) {
                    staggeredGridState.animateScrollToItem(0)
                } else {
                    staggeredGridState.scrollToItem(0, 0)
                }
            } else {
                if (gridState.firstVisibleItemIndex < 40) {
                    gridState.animateScrollToItem(0)
                } else {
                    gridState.scrollToItem(0, 0)
                }
            }
        }
    }

    var previousColumnCount by remember { androidx.compose.runtime.mutableIntStateOf(viewModel.gridColumnCount) }
    var pendingAnchorKey by remember { mutableStateOf<String?>(null) }

    fun timelineAnchorKeyAt(index: Int): String? {
        if (index !in 0 until lazyPagingItems.itemCount) return null
        return when (val item = lazyPagingItems.peek(index)) {
            is TimelineItem.Header -> "header_${item.title}"
            is TimelineItem.Media -> "media_${item.item.id}"
            null -> null
        }
    }

    fun firstVisibleAnchorIndex(visibleIndices: List<Int>, fallbackIndex: Int): Int {
        return visibleIndices.firstOrNull { idx ->
            timelineAnchorKeyAt(idx)?.startsWith("media_") == true
        } ?: visibleIndices.firstOrNull() ?: fallbackIndex
    }

    fun captureFirstVisibleAnchorKey(): String? {
        val idx = if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) {
            firstVisibleAnchorIndex(
                staggeredGridState.layoutInfo.visibleItemsInfo.map { it.index },
                staggeredGridState.firstVisibleItemIndex
            )
        } else {
            firstVisibleAnchorIndex(
                gridState.layoutInfo.visibleItemsInfo.map { it.index },
                gridState.firstVisibleItemIndex
            )
        }
        return timelineAnchorKeyAt(idx)
    }

    fun findTimelineIndexByKey(anchorKey: String): Int? {
        val count = lazyPagingItems.itemCount
        for (i in 0 until count) {
            if (timelineAnchorKeyAt(i) == anchorKey) return i
        }
        return null
    }

    LaunchedEffect(viewModel.gridColumnCount) {
        if (previousColumnCount != viewModel.gridColumnCount) {
            val topIndex = pendingAnchorKey?.let { findTimelineIndexByKey(it) }
                ?: if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) {
                    staggeredGridState.firstVisibleItemIndex
                } else {
                    gridState.firstVisibleItemIndex
                }
            pendingAnchorKey = null
            previousColumnCount = viewModel.gridColumnCount
            if (topIndex > 0) {
                if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) {
                    staggeredGridState.scrollToItem(topIndex, 0)
                } else {
                    gridState.scrollToItem(topIndex, 0)
                }
            }
        }
    }

    val pendingScrollMediaId by viewModel.pendingTimelineScrollMediaId.collectAsState()
    LaunchedEffect(
        pendingScrollMediaId,
        lazyPagingItems.itemCount,
        lazyPagingItems.loadState.append,
        viewModel.gridStyle
    ) {
        val targetId = pendingScrollMediaId ?: return@LaunchedEffect
        val visibleAnchorKeys = if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) {
            staggeredGridState.layoutInfo.visibleItemsInfo.mapNotNullTo(HashSet()) { timelineAnchorKeyAt(it.index) }
        } else {
            gridState.layoutInfo.visibleItemsInfo.mapNotNullTo(HashSet()) { timelineAnchorKeyAt(it.index) }
        }
        val targetAnchorKey = "media_$targetId"
        val loadedIndex = if (targetAnchorKey in visibleAnchorKeys) null else findTimelineIndexByKey(targetAnchorKey)
        val existsInVisible = visibleItems.any { it.id == targetId }
        val appendState = lazyPagingItems.loadState.append
        val canLoadMore = !(appendState is androidx.paging.LoadState.NotLoading && appendState.endOfPaginationReached) &&
            appendState !is androidx.paging.LoadState.Error
        val isLoadingAppend = appendState is androidx.paging.LoadState.Loading

        when (
            resolveTimelineScrollTarget(
                targetId = targetId,
                visibleAnchorKeys = visibleAnchorKeys,
                loadedIndex = loadedIndex,
                existsInVisibleItems = existsInVisible,
                canLoadMore = canLoadMore,
                isLoadingAppend = isLoadingAppend
            )
        ) {
            TimelineScrollResolution.NONE -> Unit
            TimelineScrollResolution.CONSUME_ONLY -> viewModel.consumePendingTimelineScroll()
            TimelineScrollResolution.SCROLL_TO_INDEX -> {
                val idx = loadedIndex ?: return@LaunchedEffect
                if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) {
                    staggeredGridState.scrollToItem(idx, 0)
                } else {
                    gridState.scrollToItem(idx, 0)
                }
                viewModel.consumePendingTimelineScroll()
            }
            TimelineScrollResolution.LOAD_MORE -> {
                if (lazyPagingItems.itemCount > 0) {
                    lazyPagingItems[lazyPagingItems.itemCount - 1]
                }
            }
        }
    }

    fun findHitTimelineIndex(
        offset: Offset,
        pagingItems: androidx.paging.compose.LazyPagingItems<TimelineItem>,
        style: com.hrshd1eux.imava.ui.GridStyle
    ): Int? {
        val count = pagingItems.itemCount
        if (count <= 0) return null

        val rects = if (style == com.hrshd1eux.imava.ui.GridStyle.NATURAL) {
            staggeredGridState.layoutInfo.visibleItemsInfo.mapNotNull { info ->
                if (info.index in 0 until count && pagingItems.peek(info.index) is TimelineItem.Media) {
                    DragTileBounds(
                        index = info.index,
                        left = info.offset.x.toFloat(),
                        top = info.offset.y.toFloat(),
                        right = (info.offset.x + info.size.width).toFloat(),
                        bottom = (info.offset.y + info.size.height).toFloat()
                    )
                } else null
            }
        } else {
            gridState.layoutInfo.visibleItemsInfo.mapNotNull { info ->
                if (info.index in 0 until count && pagingItems.peek(info.index) is TimelineItem.Media) {
                    DragTileBounds(
                        index = info.index,
                        left = info.offset.x.toFloat(),
                        top = info.offset.y.toFloat(),
                        right = (info.offset.x + info.size.width).toFloat(),
                        bottom = (info.offset.y + info.size.height).toFloat()
                    )
                } else null
            }
        }
        return resolveHitMediaIndex(offset, rects)
    }

    var isDragSelecting by remember { mutableStateOf(false) }
    var activeDragPointer by remember { mutableStateOf<Offset?>(null) }
    var dragStartIndex by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    var dragLastIndex by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    var dragSelectMode by remember { mutableStateOf(true) }
    var preDragSelectedSnapshot by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val currentGridStyle by rememberUpdatedState(viewModel.gridStyle)
    val currentLazyPagingItems by rememberUpdatedState(lazyPagingItems)
    val currentInSelectionMode by rememberUpdatedState(selectionState.inSelectionMode)

    fun applyDragRangeToIndex(hitIndex: Int, emitStepHaptic: Boolean = true) {
        if (dragStartIndex < 0) return
        val pagingItems = currentLazyPagingItems
        val rangeIds = computeDragRangeIds(
            itemCount = pagingItems.itemCount,
            startIndex = dragStartIndex,
            endIndex = hitIndex,
            mediaIdAt = { idx -> (pagingItems.peek(idx) as? TimelineItem.Media)?.item?.id }
        )
        selectionState.replaceSelection(
            computeUpdatedDragSelection(
                preDragSelectedIds = preDragSelectedSnapshot,
                rangeIds = rangeIds,
                selectMode = dragSelectMode
            )
        )
        if (emitStepHaptic && hitIndex != dragLastIndex) {
            com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
        }
        dragLastIndex = hitIndex
    }

    val density = LocalDensity.current
    val autoScrollEdgePx = remember(density) { with(density) { 64.dp.toPx() } }
    val maxAutoScrollPxPerFrame = remember(density) { with(density) { 14.dp.toPx() } }

    LaunchedEffect(isDragSelecting, activeDragPointer != null, viewModel.gridStyle) {
        if (!isDragSelecting || activeDragPointer == null) return@LaunchedEffect
        while (isDragSelecting && activeDragPointer != null) {
            val pointer = activeDragPointer ?: break
            val viewportHeight = if (currentGridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) {
                staggeredGridState.layoutInfo.viewportSize.height.toFloat()
            } else {
                gridState.layoutInfo.viewportSize.height.toFloat()
            }
            val scrollStep = calculateEdgeAutoScrollVelocity(
                pointerY = pointer.y,
                viewportHeight = viewportHeight,
                edgeThresholdPx = autoScrollEdgePx,
                maxSpeedPxPerFrame = maxAutoScrollPxPerFrame
            )
            withFrameMillis {
                // Frame paced loop for smooth auto-scroll during drag selection
            }
            if (abs(scrollStep) > 0.1f) {
                val scrolled = if (currentGridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) {
                    staggeredGridState.scrollBy(scrollStep)
                } else {
                    gridState.scrollBy(scrollStep)
                }
                if (abs(scrolled) > 0.1f) {
                    findHitTimelineIndex(pointer, currentLazyPagingItems, currentGridStyle)?.let { hitIdx ->
                        if (hitIdx != dragLastIndex) {
                            applyDragRangeToIndex(hitIdx, emitStepHaptic = true)
                        }
                    }
                }
            }
        }
    }

    val dragSelectionModifier = Modifier.pointerInput(gridState, staggeredGridState) {
        awaitEachGesture {
            val down = awaitFirstDown(
                requireUnconsumed = false,
                pass = PointerEventPass.Initial
            )
            val startPos = down.position
            val pointerId = down.id
            val pagingItems = currentLazyPagingItems
            val anchorIndex = findHitTimelineIndex(startPos, pagingItems, currentGridStyle)
            val anchorMedia = if (anchorIndex != null && anchorIndex in 0 until pagingItems.itemCount) {
                pagingItems.peek(anchorIndex) as? TimelineItem.Media
            } else null

            if (anchorIndex == null || anchorMedia == null) {
                return@awaitEachGesture
            }

            val touchSlop = viewConfiguration.touchSlop
            val longPressTimeout = viewConfiguration.longPressTimeoutMillis

            var cancelledBeforeLongPress = false
            val endedEarly = withTimeoutOrNull(longPressTimeout) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } >= 2) {
                        cancelledBeforeLongPress = true
                        return@withTimeoutOrNull true
                    }
                    val tracked = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                    if (tracked == null || !tracked.pressed) {
                        cancelledBeforeLongPress = true
                        return@withTimeoutOrNull true
                    }
                    if ((tracked.position - startPos).getDistance() > touchSlop) {
                        cancelledBeforeLongPress = true
                        return@withTimeoutOrNull true
                    }
                }
            }

            if (cancelledBeforeLongPress || endedEarly == true) {
                return@awaitEachGesture
            }

            // Long-press succeeded in Initial pass: lock drag-selection so neither grid scroll nor pager nor child clicks steal it.
            val preSnapshot = selectionState.selectedIds
            val enteringSelect = !currentInSelectionMode || anchorMedia.item.id !in preSnapshot
            dragStartIndex = anchorIndex
            dragLastIndex = anchorIndex
            dragSelectMode = enteringSelect
            preDragSelectedSnapshot = preSnapshot
            isDragSelecting = true
            activeDragPointer = startPos
            applyDragRangeToIndex(anchorIndex, emitStepHaptic = false)
            com.hrshd1eux.imava.core.util.HapticUtil.performLongPress(context)

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressedChanges = event.changes.filter { it.pressed }
                    event.changes.forEach { it.consume() }
                    if (pressedChanges.isEmpty()) {
                        break
                    }
                    val tracked = pressedChanges.firstOrNull { it.id == pointerId } ?: pressedChanges.first()
                    val pos = tracked.position
                    activeDragPointer = pos
                    findHitTimelineIndex(pos, currentLazyPagingItems, currentGridStyle)?.let { hitIdx ->
                        if (hitIdx != dragLastIndex) {
                            applyDragRangeToIndex(hitIdx, emitStepHaptic = true)
                        }
                    }
                }
            } finally {
                isDragSelecting = false
                activeDragPointer = null
                dragStartIndex = -1
                dragLastIndex = -1
                preDragSelectedSnapshot = emptySet()
            }
        }
    }

    val currentIsDragSelecting by rememberUpdatedState(isDragSelecting)
    val pinchGestureModifier = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (currentInSelectionMode || currentIsDragSelecting) {
                    zoomAccumulator = 1f
                    continue
                }
                val activePointers = event.changes.filter { it.pressed }

                    if (activePointers.size >= 2) {
                        event.changes.forEach { change ->
                            if (change.positionChanged()) {
                                change.consume()
                            }
                        }
                        val zoom = event.calculateZoom()
                        if (abs(zoom - 1f) > 0.001f) {
                            zoomAccumulator *= zoom

                            // Spreading fingers (zooming in -> larger photos -> fewer columns)
                            if (zoomAccumulator > 1.25f) {
                                if (viewModel.gridColumnCount > 1) {
                                    pendingAnchorKey = captureFirstVisibleAnchorKey()
                                    viewModel.increaseZoom()
                                    com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                }
                                zoomAccumulator = 1f
                            }
                            // Pinching together (zooming out -> smaller photos -> more columns)
                            else if (zoomAccumulator < 0.80f) {
                                if (viewModel.gridColumnCount < 6) {
                                    pendingAnchorKey = captureFirstVisibleAnchorKey()
                                    viewModel.decreaseZoom()
                                    com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                }
                                zoomAccumulator = 1f
                            }
                        }
                    } else {
                        zoomAccumulator = 1f
                    }
            }
        }
    }

    val currentFilter by viewModel.selectedFilter.collectAsState()
    val showFilterChips = !selectionState.inSelectionMode && viewModel.currentCategoryName == null && viewModel.currentBucketId == null

    LaunchedEffect(lazyPagingItems.itemCount) {
        if (lazyPagingItems.itemCount > 0 && !viewModel.hasAppInitiallyLoaded.value) {
            viewModel.hasAppInitiallyLoaded.value = true
            viewModel.setInitialScanningFinished()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag(ImavaTestTags.SCREEN_PHOTOS)
            .clipToBounds()
            .then(pinchGestureModifier)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            val selectedCustomTag by viewModel.selectedCustomTag.collectAsState()
            if (showFilterChips) {
                val distinctTags by viewModel.allDistinctTags.collectAsState()
                TimelineFilterChips(
                    selectedFilter = currentFilter,
                    selectedCustomTag = selectedCustomTag,
                    availableTags = distinctTags,
                    onFilterSelected = { filter ->
                        viewModel.setSelectedFilter(filter)
                        com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                    },
                    onCustomTagSelected = { tag ->
                        viewModel.setSelectedCustomTag(tag)
                        com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                    },
                    onDeleteTagGlobally = { tag ->
                        viewModel.deleteTagGlobally(tag)
                    },
                    onRenameTagGlobally = { oldTag, newTag ->
                        viewModel.renameTagGlobally(oldTag, newTag)
                    }
                )
            }

            val isLibraryScanning by viewModel.isLibraryScanning.collectAsState()
            AnimatedVisibility(
                visible = isLibraryScanning && currentCategory != "Hidden Vault",
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.scanning_media_library),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val hasMediaLoaded by viewModel.hasMediaLoaded.collectAsState()
                val hasFavoritesLoaded by viewModel.hasFavoritesLoaded.collectAsState()
                val hasTrashedLoaded by viewModel.hasTrashedLoaded.collectAsState()
                val hasHiddenLoaded by viewModel.hasHiddenLoaded.collectAsState()
                val isPagingLoading = lazyPagingItems.loadState.refresh is androidx.paging.LoadState.Loading

                val showLoadingSkeleton = lazyPagingItems.itemCount == 0 && when {
                    currentCategory == "Hidden Vault" -> !hasHiddenLoaded
                    currentCategory == "Trash" -> !hasTrashedLoaded
                    currentCategory == "Favorites" || currentFilter == MediaFilterType.FAVORITES -> !hasFavoritesLoaded
                    currentCategory?.startsWith("Smart:") == true ||
                        !selectedCustomTag.isNullOrBlank() ||
                        currentFilter == MediaFilterType.SCREENSHOTS ||
                        currentFilter == MediaFilterType.GIFS ||
                        currentFilter == MediaFilterType.RAW -> !hasMediaLoaded
                    else -> isPagingLoading
                }

                if (lazyPagingItems.itemCount == 0) {
                    if (showLoadingSkeleton) {
                        TimelineSkeletonGrid(columns = viewModel.gridColumnCount)
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (currentCategory == "Trash" && com.hrshd1eux.imava.core.util.AppLockManager.isTrashLocked(context)) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(52.dp)
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = stringResource(R.string.timeline_trash_locked_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.timeline_trash_locked_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Button(
                                        onClick = {
                                            com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
                                                activity = context,
                                                title = context.getString(R.string.timeline_unlock_trash_btn),
                                                subtitle = context.getString(R.string.timeline_unlock_trash_bio_sub),
                                                onSuccess = {
                                                    com.hrshd1eux.imava.core.util.AppLockManager.markTrashUnlockedForSession()
                                                    com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                                },
                                                onError = { err ->
                                                    android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.timeline_unlock_trash_btn))
                                    }
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(32.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.size(68.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = when (currentCategory) {
                                                    "Hidden Vault" -> Icons.Rounded.Lock
                                                    "Trash" -> Icons.Rounded.DeleteOutline
                                                    "Favorites" -> Icons.Rounded.FavoriteBorder
                                                    "Videos" -> Icons.Rounded.VideoLibrary
                                                    else -> when {
                                                        currentFilter != MediaFilterType.ALL || selectedCustomTag != null -> Icons.Rounded.FilterListOff
                                                        currentCategory != null || viewModel.currentBucketId != null -> Icons.Rounded.PhotoAlbum
                                                        else -> Icons.Rounded.PhotoLibrary
                                                    }
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    val emptyMessage = when (currentCategory) {
                                        "Favorites" -> stringResource(R.string.favorites_empty)
                                        "Videos" -> stringResource(R.string.timeline_videos_empty)
                                        "Trash" -> stringResource(R.string.trash_empty)
                                        "Hidden Vault" -> stringResource(R.string.timeline_vault_empty)
                                        else -> if (currentFilter != MediaFilterType.ALL || selectedCustomTag != null) {
                                            stringResource(R.string.timeline_filter_empty)
                                        } else if (currentCategory != null || viewModel.currentBucketId != null) {
                                            stringResource(R.string.no_pictures_here)
                                        } else {
                                            stringResource(R.string.no_pictures_here)
                                        }
                                    }
                                    Text(
                                        text = emptyMessage,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                } else if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(viewModel.gridColumnCount),
                        state = staggeredGridState,
                        contentPadding = PaddingValues(
                            start = 2.dp,
                            end = 2.dp,
                            top = 8.dp,
                            bottom = 100.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalItemSpacing = 2.dp,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(dragSelectionModifier)
                    ) {
                        items(
                            count = lazyPagingItems.itemCount,
                            key = { index ->
                                val item = lazyPagingItems.peek(index)
                                when (item) {
                                    is TimelineItem.Header -> "header_${item.title}_$index"
                                    is TimelineItem.Media -> "media_${item.item.id}"
                                    null -> "placeholder_$index"
                                }
                            },
                            contentType = { index ->
                                when (lazyPagingItems.peek(index)) {
                                    is TimelineItem.Header -> 0
                                    is TimelineItem.Media -> 1
                                    null -> 2
                                }
                            },
                            span = { index ->
                                val item = lazyPagingItems.peek(index)
                                if (item is TimelineItem.Header) {
                                    StaggeredGridItemSpan.FullLine
                                } else if (item is TimelineItem.Media) {
                                    val m = item.item
                                    val ratio = if (m.width > 0 && m.height > 0) m.width.toFloat() / m.height.toFloat() else 1f
                                    if (ratio >= 2.0f && viewModel.gridColumnCount >= 3) {
                                        StaggeredGridItemSpan.FullLine
                                    } else {
                                        StaggeredGridItemSpan.SingleLane
                                    }
                                } else {
                                    StaggeredGridItemSpan.SingleLane
                                }
                            }
                        ) { index ->
                            val item = lazyPagingItems[index]
                            if (item != null) {
                                when (item) {
                                    is TimelineItem.Header -> {
                                        val dateMediaIds = if (selectionState.inSelectionMode) {
                                            headerToMediaIdsMap[item.title] ?: emptyList()
                                        } else {
                                            emptyList()
                                        }
                                        val isAllDateSelected = dateMediaIds.isNotEmpty() &&
                                            selectionState.selectedIds.size >= dateMediaIds.size &&
                                            selectionState.selectedIds.containsAll(dateMediaIds)
                                        TimelineHeader(
                                            title = item.title,
                                            inSelectionMode = selectionState.inSelectionMode,
                                            isAllSelected = isAllDateSelected,
                                            onToggleSelection = {
                                                if (isAllDateSelected) {
                                                    selectionState.deselectAll(dateMediaIds)
                                                } else {
                                                    selectionState.selectAll(dateMediaIds)
                                                }
                                                com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                            }
                                        )
                                    }
                                    is TimelineItem.Media -> {
                                        val mediaItem = item.item
                                        val isSelected = selectionState.selectedIds.contains(mediaItem.id)
                                        val naturalRatio = if (mediaItem.width > 0 && mediaItem.height > 0) {
                                            (mediaItem.width.toFloat() / mediaItem.height.toFloat()).coerceIn(0.5f, 2.5f)
                                        } else {
                                            1f
                                        }
                                        MediaGridCell(
                                            item = mediaItem,
                                            isSelected = isSelected,
                                            inSelectionMode = selectionState.inSelectionMode,
                                            aspectRatio = naturalRatio,
                                            gridColumnCount = viewModel.gridColumnCount,
                                            onClick = {
                                                if (selectionState.inSelectionMode) {
                                                    selectionState.toggle(mediaItem.id)
                                                    com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                                } else {
                                                    viewModel.activeMediaItem = mediaItem
                                                }
                                            },
                                            onLongClick = null,
                                            modifier = Modifier.semantics {
                                                onLongClick {
                                                    selectionState.toggle(mediaItem.id)
                                                    true
                                                }
                                            },
                                            onImageError = {
                                                viewModel.evictMissingMediaIfAbsent(mediaItem)
                                            }
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                                )
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(viewModel.gridColumnCount),
                        state = gridState,
                        contentPadding = PaddingValues(
                            start = 2.dp,
                            end = 2.dp,
                            top = 8.dp,
                            bottom = 100.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .then(dragSelectionModifier)
                    ) {
                        items(
                            count = lazyPagingItems.itemCount,
                            key = { index ->
                                val item = lazyPagingItems.peek(index)
                                when (item) {
                                    is TimelineItem.Header -> "header_${item.title}_$index"
                                    is TimelineItem.Media -> "media_${item.item.id}"
                                    null -> "placeholder_$index"
                                }
                            },
                            contentType = { index ->
                                when (lazyPagingItems.peek(index)) {
                                    is TimelineItem.Header -> 0
                                    is TimelineItem.Media -> 1
                                    null -> 2
                                }
                            },
                            span = { index ->
                                val item = lazyPagingItems.peek(index)
                                if (item is TimelineItem.Header) {
                                    GridItemSpan(maxLineSpan)
                                } else {
                                    GridItemSpan(1)
                                }
                            }
                        ) { index ->
                            val item = lazyPagingItems[index]
                            if (item != null) {
                                when (item) {
                                    is TimelineItem.Header -> {
                                        val dateMediaIds = if (selectionState.inSelectionMode) {
                                            headerToMediaIdsMap[item.title] ?: emptyList()
                                        } else {
                                            emptyList()
                                        }
                                        val isAllDateSelected = dateMediaIds.isNotEmpty() &&
                                            selectionState.selectedIds.size >= dateMediaIds.size &&
                                            selectionState.selectedIds.containsAll(dateMediaIds)
                                        TimelineHeader(
                                            title = item.title,
                                            inSelectionMode = selectionState.inSelectionMode,
                                            isAllSelected = isAllDateSelected,
                                            onToggleSelection = {
                                                if (isAllDateSelected) {
                                                    selectionState.deselectAll(dateMediaIds)
                                                } else {
                                                    selectionState.selectAll(dateMediaIds)
                                                }
                                                com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                            }
                                        )
                                    }
                                    is TimelineItem.Media -> {
                                        val mediaItem = item.item
                                        val isSelected = selectionState.selectedIds.contains(mediaItem.id)
                                        MediaGridCell(
                                            item = mediaItem,
                                            isSelected = isSelected,
                                            inSelectionMode = selectionState.inSelectionMode,
                                            aspectRatio = 1f,
                                            gridColumnCount = viewModel.gridColumnCount,
                                            onClick = {
                                                if (selectionState.inSelectionMode) {
                                                    selectionState.toggle(mediaItem.id)
                                                    com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                                } else {
                                                    viewModel.activeMediaItem = mediaItem
                                                }
                                            },
                                            onLongClick = null,
                                            modifier = Modifier.semantics {
                                                onLongClick {
                                                    selectionState.toggle(mediaItem.id)
                                                    true
                                                }
                                            },
                                            onImageError = {
                                                viewModel.evictMissingMediaIfAbsent(mediaItem)
                                            }
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                                )
                            }
                        }
                    }
                }

                // Minimalist top-center floating date indicator (zero side-rail clutter)
                TimelineFloatingDateBadge(
                    gridState = if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.SQUARE) gridState else null,
                    staggeredGridState = if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) staggeredGridState else null,
                    lazyPagingItems = lazyPagingItems,
                    visibleItems = visibleItems,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                )

                // Interactive edge-anchored FastScroller with tactile date pill & haptics
                TimelineFastScroller(
                    gridState = if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.SQUARE) gridState else null,
                    staggeredGridState = if (viewModel.gridStyle == com.hrshd1eux.imava.ui.GridStyle.NATURAL) staggeredGridState else null,
                    lazyPagingItems = lazyPagingItems,
                    visibleItems = visibleItems,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )

                // Floating '+' Action Button in Vault view (visible in both master and decoy vault)
                if (viewModel.currentCategoryName == "Hidden Vault" && !inSelectionMode) {
                    FloatingActionButton(
                        onClick = {
                            try { com.hrshd1eux.imava.core.util.HapticUtil.performClick(context) } catch (_: Exception) {}
                            showVaultAddMediaDialog = true
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 20.dp, bottom = 20.dp),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.vault_fab_add_cd)
                        )
                    }
                }
            }
        }

        if (showVaultAddMediaDialog) {
            val allMedia by viewModel.mediaItems.collectAsState()
            val availableForVault = remember(allMedia) {
                allMedia.filter { !it.isTrashed && !it.isHidden }
            }
            VaultAddMediaDialog(
                availableMedia = availableForVault,
                onDismiss = { showVaultAddMediaDialog = false },
                onBrowseExternal = {
                    showVaultAddMediaDialog = false
                    com.hrshd1eux.imava.core.util.AppLockManager.beginExpectedExternalFlow()
                    externalPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                },
                onConfirm = { ids ->
                    showVaultAddMediaDialog = false
                    viewModel.hideMediaByIds(context, ids) { count ->
                        if (count > 0) {
                            try { com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context) } catch (_: Exception) {}
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.vault_import_success_toast_fmt, count),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
        }
    }
}

data class TimelineFilterChipModel(
    val id: String,
    val label: String,
    val isCustomTag: Boolean,
    val filterType: MediaFilterType? = null,
    val customTag: String? = null
)

private val DEFAULT_TIMELINE_FILTER_CHIPS = listOf(
    TimelineFilterChipModel("ALL", "All", isCustomTag = false, filterType = MediaFilterType.ALL),
    TimelineFilterChipModel("PHOTOS", "Photos", isCustomTag = false, filterType = MediaFilterType.PHOTOS),
    TimelineFilterChipModel("VIDEOS", "Videos", isCustomTag = false, filterType = MediaFilterType.VIDEOS),
    TimelineFilterChipModel("SCREENSHOTS", "Screenshots", isCustomTag = false, filterType = MediaFilterType.SCREENSHOTS),
    TimelineFilterChipModel("FAVORITES", "Favorites", isCustomTag = false, filterType = MediaFilterType.FAVORITES),
    TimelineFilterChipModel("GIFS", "GIFs", isCustomTag = false, filterType = MediaFilterType.GIFS),
    TimelineFilterChipModel("RAW", "RAW", isCustomTag = false, filterType = MediaFilterType.RAW)
)

@Composable
private fun TimelineFilterChipModel.localizedLabel(): String = when (id) {
    "ALL" -> stringResource(R.string.timeline_chip_all)
    "PHOTOS" -> stringResource(R.string.filter_media_photos)
    "VIDEOS" -> stringResource(R.string.category_videos)
    "SCREENSHOTS" -> stringResource(R.string.smart_album_screenshots)
    "FAVORITES" -> stringResource(R.string.category_favorites)
    "GIFS" -> stringResource(R.string.filter_media_gifs)
    "RAW" -> "RAW"
    else -> label
}

@Composable
fun TimelineFilterChips(
    selectedFilter: MediaFilterType,
    selectedCustomTag: String?,
    availableTags: List<String>,
    onFilterSelected: (MediaFilterType) -> Unit,
    onCustomTagSelected: (String?) -> Unit,
    onDeleteTagGlobally: (String) -> Unit = {},
    onRenameTagGlobally: (oldTag: String, newTag: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val galleryPrefs = remember(context) { context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE) }

    var chipOrderStr by remember {
        val initial = galleryPrefs.getString("timeline_chip_order", null)
        if (initial == null) {
            val legacy = galleryPrefs.getString("custom_tag_order", "") ?: ""
            if (legacy.isNotBlank()) {
                val legacyTags = legacy.split(",").map { "TAG_${it.trim().lowercase()}" }.joinToString(",")
                val migrated = "ALL,PHOTOS,VIDEOS,SCREENSHOTS,FAVORITES,GIFS,RAW,$legacyTags"
                galleryPrefs.edit().putString("timeline_chip_order", migrated).apply()
                mutableStateOf(migrated)
            } else {
                mutableStateOf("ALL,PHOTOS,VIDEOS,SCREENSHOTS,FAVORITES,GIFS,RAW")
            }
        } else {
            mutableStateOf(initial)
        }
    }
    var chipHiddenStr by remember { mutableStateOf(galleryPrefs.getString("timeline_chip_hidden", "") ?: "") }

    var showManageDialog by remember { mutableStateOf(false) }

    val allChipsMap = remember(availableTags, selectedCustomTag) {
        val map = LinkedHashMap<String, TimelineFilterChipModel>()
        DEFAULT_TIMELINE_FILTER_CHIPS.forEach { map[it.id] = it }
        availableTags.forEach { tag ->
            val clean = tag.trim().removePrefix("#").removePrefix("+").trim().removePrefix("#").removePrefix("+").trim()
            if (clean.isNotEmpty() && !clean.equals("tag", ignoreCase = true) && !clean.equals("+", ignoreCase = true)) {
                val id = "TAG_${clean.lowercase()}"
                map[id] = TimelineFilterChipModel(id, "#$clean", isCustomTag = true, customTag = clean)
            }
        }
        if (selectedCustomTag != null && selectedCustomTag.isNotBlank()) {
            val clean = selectedCustomTag.trim().removePrefix("#").removePrefix("+").trim()
            val id = "TAG_${clean.lowercase()}"
            if (!map.containsKey(id) && clean.isNotEmpty() && !clean.equals("tag", ignoreCase = true) && !clean.equals("+", ignoreCase = true)) {
                map[id] = TimelineFilterChipModel(id, "#$clean", isCustomTag = true, customTag = clean)
            }
        }
        map
    }

    val hiddenIds = remember(chipHiddenStr) {
        chipHiddenStr.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toSet()
    }

    val (activeChips, hiddenChips) = remember(allChipsMap, chipOrderStr, hiddenIds) {
        val orderedIds = chipOrderStr.split(",").map { it.trim().uppercase() }.filter {
            it.isNotEmpty() && it != "ADD_TAG_FILTER_CHIP" && it != "ADD_TAG" && it != "TAG_TAG" && it != "TAG_+"
        }
        val active = mutableListOf<TimelineFilterChipModel>()

        for (id in orderedIds) {
            val chip = allChipsMap.entries.firstOrNull { it.key.equals(id, ignoreCase = true) }?.value
            if (chip != null && !hiddenIds.contains(chip.id.uppercase())) {
                active.add(chip)
            }
        }

        for ((_, chip) in allChipsMap) {
            if (!active.any { it.id.equals(chip.id, ignoreCase = true) } && !hiddenIds.contains(chip.id.uppercase())) {
                active.add(chip)
            }
        }

        val hidden = allChipsMap.values.filter { hiddenIds.contains(it.id.uppercase()) }
        val finalActive = if (active.isEmpty()) listOf(DEFAULT_TIMELINE_FILTER_CHIPS[0]) else active
        Pair(finalActive, hidden)
    }

    if (showManageDialog) {
        var workingActive by remember { mutableStateOf(activeChips) }
        var workingHidden by remember { mutableStateOf(hiddenChips) }

        var isAddingTag by remember { mutableStateOf(false) }
        var newTagInput by remember { mutableStateOf("") }

        var editingChip by remember { mutableStateOf<TimelineFilterChipModel?>(null) }
        var editTagInput by remember { mutableStateOf("") }
        var deletingChip by remember { mutableStateOf<TimelineFilterChipModel?>(null) }

        var draggedIndex by remember { mutableStateOf<Int?>(null) }
        var dragAccumulatedY by remember { mutableStateOf(0f) }

        val density = LocalDensity.current
        val estimatedRowHeightPx = with(density) { 52.dp.toPx() }

        if (editingChip == null && deletingChip == null) AlertDialog(
            onDismissRequest = { showManageDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.timeline_manage_filters_title))
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.timeline_manage_filters_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = stringResource(R.string.timeline_horizontal_preview),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        itemsIndexed(workingActive) { idx, chip ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                            ) {
                                Text(
                                    text = "${idx + 1}. ${chip.localizedLabel()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.timeline_active_filters_fmt, workingActive.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedButton(
                            onClick = {
                                isAddingTag = !isAddingTag
                                if (!isAddingTag) newTagInput = ""
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isAddingTag) Icons.Rounded.Close else Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isAddingTag) stringResource(R.string.action_close) else stringResource(R.string.timeline_add_tag),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    if (isAddingTag) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = stringResource(R.string.timeline_add_tag_filter),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = newTagInput,
                                    onValueChange = { newTagInput = it },
                                    placeholder = { Text(stringResource(R.string.timeline_tag_hint)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                val activeTagNames = workingActive.mapNotNull { it.customTag?.lowercase() }.toSet()
                                val availableSuggestions = availableTags.map { it.trim() }.filter { it.isNotBlank() && !activeTagNames.contains(it.lowercase()) }

                                if (availableSuggestions.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = stringResource(R.string.timeline_tag_suggestions),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(availableSuggestions) { tag ->
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    val tagId = "TAG_${tag.lowercase()}"
                                                    val newChip = TimelineFilterChipModel(
                                                        id = tagId,
                                                        label = "#$tag",
                                                        isCustomTag = true,
                                                        customTag = tag
                                                    )
                                                    val mutableActive = workingActive.toMutableList()
                                                    if (!mutableActive.any { it.id.equals(tagId, ignoreCase = true) }) {
                                                        mutableActive.add(newChip)
                                                        workingActive = mutableActive
                                                    }
                                                    val mutableHidden = workingHidden.toMutableList()
                                                    mutableHidden.removeAll { it.id.equals(tagId, ignoreCase = true) }
                                                    workingHidden = mutableHidden
                                                    com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                                    newTagInput = ""
                                                    isAddingTag = false
                                                },
                                                label = { Text("#$tag", style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = {
                                        isAddingTag = false
                                        newTagInput = ""
                                    }) {
                                        Text(stringResource(R.string.action_cancel))
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Button(
                                        onClick = {
                                            val clean = newTagInput.trim().removePrefix("#").removePrefix("+").trim()
                                            if (clean.isNotBlank()) {
                                                val tagId = "TAG_${clean.lowercase()}"
                                                val newChip = TimelineFilterChipModel(
                                                    id = tagId,
                                                    label = "#$clean",
                                                    isCustomTag = true,
                                                    customTag = clean
                                                )
                                                val mutableActive = workingActive.toMutableList()
                                                if (!mutableActive.any { it.id.equals(tagId, ignoreCase = true) }) {
                                                    mutableActive.add(newChip)
                                                    workingActive = mutableActive
                                                }
                                                val mutableHidden = workingHidden.toMutableList()
                                                mutableHidden.removeAll { it.id.equals(tagId, ignoreCase = true) }
                                                workingHidden = mutableHidden
                                                com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                                newTagInput = ""
                                                isAddingTag = false
                                            }
                                        },
                                        enabled = newTagInput.trim().removePrefix("#").isNotBlank()
                                    ) {
                                        Text(stringResource(R.string.timeline_add_btn))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    workingActive.forEachIndexed { index, chip ->
                        val currentItemIndex by rememberUpdatedState(index)
                        val isDragging = draggedIndex == index
                        val elevation = if (isDragging) 8.dp else 0.dp

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .zIndex(if (isDragging) 10f else 1f)
                                .offset { IntOffset(0, if (isDragging) dragAccumulatedY.roundToInt() else 0) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isDragging) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            shadowElevation = elevation
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .pointerInput(Unit) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    draggedIndex = currentItemIndex
                                                    dragAccumulatedY = 0f
                                                    com.hrshd1eux.imava.core.util.HapticUtil.performLongPress(context)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragAccumulatedY += dragAmount.y
                                                    val currentIdx = draggedIndex ?: return@detectDragGesturesAfterLongPress
                                                    if (dragAccumulatedY > estimatedRowHeightPx && currentIdx < workingActive.size - 1) {
                                                        val mutable = workingActive.toMutableList()
                                                        val item = mutable.removeAt(currentIdx)
                                                        mutable.add(currentIdx + 1, item)
                                                        workingActive = mutable
                                                        draggedIndex = currentIdx + 1
                                                        dragAccumulatedY -= estimatedRowHeightPx
                                                        com.hrshd1eux.imava.core.util.HapticUtil.performTick(context)
                                                    } else if (dragAccumulatedY < -estimatedRowHeightPx && currentIdx > 0) {
                                                        val mutable = workingActive.toMutableList()
                                                        val item = mutable.removeAt(currentIdx)
                                                        mutable.add(currentIdx - 1, item)
                                                        workingActive = mutable
                                                        draggedIndex = currentIdx - 1
                                                        dragAccumulatedY += estimatedRowHeightPx
                                                        com.hrshd1eux.imava.core.util.HapticUtil.performTick(context)
                                                    }
                                                },
                                                onDragEnd = {
                                                    draggedIndex = null
                                                    dragAccumulatedY = 0f
                                                    com.hrshd1eux.imava.core.util.HapticUtil.performLongPress(context)
                                                },
                                                onDragCancel = {
                                                    draggedIndex = null
                                                    dragAccumulatedY = 0f
                                                }
                                            )
                                        },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DragHandle,
                                        contentDescription = stringResource(R.string.timeline_drag_reorder_cd),
                                        tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isDragging) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    if (chip.isCustomTag) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Label,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = chip.localizedLabel(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (chip.isCustomTag) {
                                        IconButton(
                                            onClick = {
                                                editingChip = chip
                                                editTagInput = chip.customTag ?: chip.label.removePrefix("#")
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = stringResource(R.string.timeline_edit_tag_cd),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(2.dp))
                                        IconButton(
                                            onClick = { deletingChip = chip },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.timeline_delete_tag_cd),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(2.dp))
                                    }

                                    IconButton(
                                        onClick = {
                                            if (workingActive.size > 1) {
                                                val mutableActive = workingActive.toMutableList()
                                                val removed = mutableActive.removeAt(index)
                                                workingActive = mutableActive
                                                val mutableHidden = workingHidden.toMutableList()
                                                if (!mutableHidden.any { it.id.equals(removed.id, ignoreCase = true) }) {
                                                    mutableHidden.add(removed)
                                                }
                                                workingHidden = mutableHidden
                                                com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                            }
                                        },
                                        enabled = workingActive.size > 1,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VisibilityOff,
                                            contentDescription = stringResource(R.string.timeline_hide_filter_cd),
                                            tint = if (workingActive.size > 1) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (workingHidden.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.timeline_hidden_filters_fmt, workingHidden.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = stringResource(R.string.timeline_hidden_filters_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(workingHidden) { hiddenChip ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val mutableHidden = workingHidden.toMutableList()
                                        mutableHidden.removeAll { it.id.equals(hiddenChip.id, ignoreCase = true) }
                                        workingHidden = mutableHidden
                                        val mutableActive = workingActive.toMutableList()
                                        mutableActive.add(hiddenChip)
                                        workingActive = mutableActive
                                        com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = stringResource(R.string.action_restore),
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    label = { Text(hiddenChip.localizedLabel(), style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val orderToSave = workingActive.joinToString(",") { it.id }
                        val hiddenToSave = workingHidden.joinToString(",") { it.id }
                        galleryPrefs.edit()
                            .putString("timeline_chip_order", orderToSave)
                            .putString("timeline_chip_hidden", hiddenToSave)
                            .apply()
                        chipOrderStr = orderToSave
                        chipHiddenStr = hiddenToSave

                        if (selectedCustomTag != null && workingHidden.any { it.customTag.equals(selectedCustomTag, ignoreCase = true) }) {
                            onCustomTagSelected(null)
                        }
                        if (selectedCustomTag == null && workingHidden.any { it.filterType == selectedFilter }) {
                            val firstVisibleBuiltin = workingActive.firstOrNull { !it.isCustomTag }?.filterType ?: MediaFilterType.ALL
                            onFilterSelected(firstVisibleBuiltin)
                        }

                        showManageDialog = false
                        com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                    }
                ) {
                    Text(stringResource(R.string.timeline_save_apply))
                }
            },
            dismissButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            val resetActive = DEFAULT_TIMELINE_FILTER_CHIPS.toMutableList()
                            val customChips = (workingActive + workingHidden).filter { it.isCustomTag }.distinctBy { it.id }
                            resetActive.addAll(customChips)
                            workingActive = resetActive
                            workingHidden = emptyList()
                            com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                        }
                    ) {
                        Text(stringResource(R.string.timeline_reset_defaults))
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(onClick = { showManageDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        )

        if (editingChip != null) {
            val chipToEdit = editingChip!!
            AlertDialog(
                onDismissRequest = { editingChip = null },
                shape = RoundedCornerShape(16.dp),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.timeline_edit_tag_title))
                    }
                },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.timeline_rename_tag_prompt_fmt, chipToEdit.localizedLabel()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = editTagInput,
                            onValueChange = { editTagInput = it },
                            placeholder = { Text(stringResource(R.string.timeline_tag_name_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val clean = editTagInput.trim().removePrefix("#").removePrefix("+").trim()
                            if (clean.isNotBlank()) {
                                val oldTagName = chipToEdit.customTag ?: chipToEdit.label.removePrefix("#")
                                val newId = "TAG_${clean.lowercase()}"
                                val updatedChip = chipToEdit.copy(
                                    id = newId,
                                    label = "#$clean",
                                    customTag = clean
                                )
                                val mutableActive = workingActive.toMutableList()
                                val idx = mutableActive.indexOfFirst { it.id.equals(chipToEdit.id, ignoreCase = true) }
                                if (idx >= 0) {
                                    mutableActive[idx] = updatedChip
                                    workingActive = mutableActive.distinctBy { it.id.lowercase() }
                                }
                                workingHidden = workingHidden.filterNot { it.id.equals(chipToEdit.id, ignoreCase = true) }
                                chipOrderStr = chipOrderStr.split(",")
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                    .map { if (it.equals(chipToEdit.id, ignoreCase = true)) newId else it }
                                    .distinctBy { it.lowercase() }
                                    .joinToString(",")
                                chipHiddenStr = chipHiddenStr.split(",")
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() && !it.equals(chipToEdit.id, ignoreCase = true) }
                                    .joinToString(",")
                                onRenameTagGlobally(oldTagName, clean)
                                if (selectedCustomTag != null && selectedCustomTag.equals(oldTagName, ignoreCase = true)) {
                                    onCustomTagSelected(clean)
                                }
                                com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                editingChip = null
                            }
                        },
                        enabled = editTagInput.trim().removePrefix("#").isNotBlank()
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingChip = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (deletingChip != null) {
            val chipToDelete = deletingChip!!
            val tagName = (chipToDelete.customTag ?: chipToDelete.label.removePrefix("#")).trim()
            AlertDialog(
                onDismissRequest = { deletingChip = null },
                shape = RoundedCornerShape(16.dp),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp)
                    )
                },
                title = { Text(stringResource(R.string.timeline_delete_tag_title)) },
                text = {
                    Text(
                        text = stringResource(R.string.timeline_delete_tag_confirm_fmt, tagName),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            workingActive = workingActive.filterNot { it.id.equals(chipToDelete.id, ignoreCase = true) }
                            workingHidden = workingHidden.filterNot { it.id.equals(chipToDelete.id, ignoreCase = true) }
                            chipOrderStr = chipOrderStr.split(",")
                                .map { it.trim() }
                                .filter { it.isNotEmpty() && !it.equals(chipToDelete.id, ignoreCase = true) }
                                .joinToString(",")
                            chipHiddenStr = chipHiddenStr.split(",")
                                .map { it.trim() }
                                .filter { it.isNotEmpty() && !it.equals(chipToDelete.id, ignoreCase = true) }
                                .joinToString(",")
                            galleryPrefs.edit()
                                .putString("timeline_chip_order", chipOrderStr)
                                .putString("timeline_chip_hidden", chipHiddenStr)
                                .apply()
                            if (selectedCustomTag != null && selectedCustomTag.equals(tagName, ignoreCase = true)) {
                                onCustomTagSelected(null)
                            }
                            onDeleteTagGlobally(tagName)
                            com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                            deletingChip = null
                        }
                    ) {
                        Text(stringResource(R.string.timeline_delete_tag_action))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deletingChip = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }
    }

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(
            items = activeChips,
            key = { it.id }
        ) { chip ->
            val isSelected = if (chip.isCustomTag) {
                chip.customTag.equals(selectedCustomTag, ignoreCase = true)
            } else {
                chip.filterType == selectedFilter && selectedCustomTag == null
            }

            val scale by animateFloatAsState(
                targetValue = if (isSelected) 1.05f else 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                label = "chip_scale"
            )

            val targetContainerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
            val containerColor by animateColorAsState(
                targetValue = targetContainerColor,
                animationSpec = tween(durationMillis = 180),
                label = "chip_container"
            )

            val targetLabelColor = if (isSelected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            val labelColor by animateColorAsState(
                targetValue = targetLabelColor,
                animationSpec = tween(durationMillis = 180),
                label = "chip_label"
            )

            FilterChip(
                selected = isSelected,
                onClick = {
                    com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                    if (chip.isCustomTag) {
                        onCustomTagSelected(if (isSelected) null else chip.customTag)
                    } else {
                        onCustomTagSelected(null)
                        chip.filterType?.let { onFilterSelected(it) }
                    }
                },
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
                leadingIcon = if (chip.isCustomTag) {
                    {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Label,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                        )
                    }
                } else null,
                label = {
                    Text(
                        text = chip.localizedLabel(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                trailingIcon = if (chip.isCustomTag) {
                    {
                        AnimatedVisibility(
                            visible = isSelected,
                            enter = fadeIn(animationSpec = tween(150)) + scaleIn(initialScale = 0.6f),
                            exit = fadeOut(animationSpec = tween(150)) + scaleOut(targetScale = 0.6f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.timeline_clear_tag_cd),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else null,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = containerColor,
                    selectedLabelColor = labelColor,
                    containerColor = containerColor,
                    labelColor = labelColor
                )
            )
        }

        // "Manage" Chip to reorder left/right and delete any filter/tag
        item(key = "manage_filters_chip") {
            FilterChip(
                selected = false,
                onClick = { showManageDialog = true },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                label = { Text(stringResource(R.string.timeline_manage_chip), style = MaterialTheme.typography.labelMedium) }
            )
        }
    }
}

@Composable
fun TimelineHeader(
    title: String,
    inSelectionMode: Boolean = false,
    isAllSelected: Boolean = false,
    onToggleSelection: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        if (inSelectionMode) {
            TextButton(
                onClick = onToggleSelection,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = if (isAllSelected) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                    contentDescription = if (isAllSelected) stringResource(R.string.timeline_deselect_date_cd) else stringResource(R.string.timeline_select_date_cd),
                    tint = if (isAllSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isAllSelected) stringResource(R.string.timeline_deselect_btn) else stringResource(R.string.action_select),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isAllSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

internal data class DragTileBounds(
    val index: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

internal fun resolveHitMediaIndex(offset: Offset, tiles: List<DragTileBounds>): Int? {
    if (tiles.isEmpty()) return null
    tiles.firstOrNull {
        offset.x >= it.left && offset.x <= it.right && offset.y >= it.top && offset.y <= it.bottom
    }?.let { return it.index }

    val minTop = tiles.minOf { it.top }
    val maxBottom = tiles.maxOf { it.bottom }
    if (offset.y < minTop) return tiles.first().index
    if (offset.y > maxBottom) return tiles.last().index

    val bandTiles = tiles.filter { offset.y >= (it.top - 24f) && offset.y <= (it.bottom + 24f) }
    val pool = if (bandTiles.isNotEmpty()) bandTiles else tiles
    return pool.minByOrNull { tile ->
        val cx = (tile.left + tile.right) * 0.5f
        val cy = (tile.top + tile.bottom) * 0.5f
        val dx = offset.x - cx
        val dy = offset.y - cy
        dx * dx + dy * dy
    }?.index
}

internal fun computeDragRangeIds(
    itemCount: Int,
    startIndex: Int,
    endIndex: Int,
    mediaIdAt: (Int) -> Long?
): Set<Long> {
    if (itemCount <= 0 || startIndex < 0 || endIndex < 0) return emptySet()
    val lo = minOf(startIndex, endIndex).coerceIn(0, itemCount - 1)
    val hi = maxOf(startIndex, endIndex).coerceIn(0, itemCount - 1)
    val ids = LinkedHashSet<Long>((hi - lo + 1).coerceAtLeast(1))
    for (idx in lo..hi) {
        val id = mediaIdAt(idx)
        if (id != null) ids.add(id)
    }
    return ids
}

internal fun computeUpdatedDragSelection(
    preDragSelectedIds: Set<Long>,
    rangeIds: Set<Long>,
    selectMode: Boolean
): Set<Long> {
    return if (selectMode) {
        preDragSelectedIds + rangeIds
    } else {
        preDragSelectedIds - rangeIds
    }
}

internal fun calculateEdgeAutoScrollVelocity(
    pointerY: Float,
    viewportHeight: Float,
    edgeThresholdPx: Float,
    maxSpeedPxPerFrame: Float
): Float {
    if (viewportHeight <= 0f || edgeThresholdPx <= 0f || maxSpeedPxPerFrame <= 0f) return 0f
    return when {
        pointerY < edgeThresholdPx -> {
            val strength = ((edgeThresholdPx - pointerY) / edgeThresholdPx).coerceIn(0f, 1f)
            -maxSpeedPxPerFrame * strength
        }
        pointerY > (viewportHeight - edgeThresholdPx) -> {
            val overflow = pointerY - (viewportHeight - edgeThresholdPx)
            val strength = (overflow / edgeThresholdPx).coerceIn(0f, 1f)
            maxSpeedPxPerFrame * strength
        }
        else -> 0f
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaGridCell(
    item: MediaItem,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    aspectRatio: Float,
    gridColumnCount: Int = 3,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onImageError: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val targetDimension = when {
        gridColumnCount <= 1 -> 720
        gridColumnCount == 2 -> 480
        else -> 320
    }
    val targetWidth = if (aspectRatio >= 1f) (targetDimension * aspectRatio).toInt().coerceAtMost(1080) else targetDimension
    val targetHeight = if (aspectRatio < 1f) (targetDimension / aspectRatio).toInt().coerceAtMost(1080) else targetDimension

    val imageRequest = remember(item.uri, item.dateTaken, item.isHidden, targetWidth, targetHeight) {
        val cachePolicy = if (item.isHidden) coil.request.CachePolicy.DISABLED else coil.request.CachePolicy.ENABLED
        coil.request.ImageRequest.Builder(context)
            .data(item.uri)
            .crossfade(false)
            .allowHardware(!item.isHidden)
            .size(targetWidth, targetHeight)
            .diskCachePolicy(cachePolicy)
            .memoryCachePolicy(cachePolicy)
            .apply {
                if (!item.isHidden) {
                    memoryCacheKey("${item.uri}_${item.dateTaken}")
                }
            }
            .precision(coil.size.Precision.INEXACT)
            .error(android.R.drawable.ic_menu_report_image)
            .fallback(android.R.drawable.ic_menu_report_image)
            .build()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            onError = { onImageError?.invoke() }
        )

        // Select mode overlays
        if (inSelectionMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        else Color.Transparent
                    )
            )
            
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.5f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(24.dp)
            )
        }

        // Trash days remaining indicator
        if (item.isTrashed) {
            val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
            val trashBaseTime = if (item.trashTime > 0L) item.trashTime else System.currentTimeMillis()
            val daysRemaining = ((thirtyDaysMs - (System.currentTimeMillis() - trashBaseTime)) / (24L * 60L * 60L * 1000L)).coerceIn(1L, 30L)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .background(Color.Red.copy(alpha = 0.85f), MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = stringResource(R.string.timeline_days_left_fmt, daysRemaining),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
        }

        // Video tag indicator
        if (item.isVideo) {
            Row(
                modifier = Modifier
                    .align(if (item.isTrashed) Alignment.BottomEnd else Alignment.BottomStart)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.6f), MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = item.formattedDuration,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun TimelineSkeletonGrid(columns: Int) {
    val transition = rememberInfiniteTransition(label = "ShimmerTransition")
    val alpha by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.58f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ShimmerAlpha"
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns.coerceIn(2, 6)),
        contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 8.dp, bottom = 100.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = false
    ) {
        items(20) { index ->
            val heightDp = when (index % 5) {
                0 -> 130.dp
                1 -> 165.dp
                2 -> 140.dp
                3 -> 180.dp
                else -> 120.dp
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heightDp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha))
            )
        }
    }
}

internal enum class TimelineScrollResolution {
    NONE,
    CONSUME_ONLY,
    SCROLL_TO_INDEX,
    LOAD_MORE
}

internal fun resolveTimelineScrollTarget(
    targetId: Long?,
    visibleAnchorKeys: Collection<String>,
    loadedIndex: Int?,
    existsInVisibleItems: Boolean,
    canLoadMore: Boolean,
    isLoadingAppend: Boolean
): TimelineScrollResolution {
    if (targetId == null) return TimelineScrollResolution.NONE
    val targetAnchorKey = "media_$targetId"
    if (targetAnchorKey in visibleAnchorKeys) return TimelineScrollResolution.CONSUME_ONLY
    if (loadedIndex != null) return TimelineScrollResolution.SCROLL_TO_INDEX
    if (!existsInVisibleItems || !canLoadMore) return TimelineScrollResolution.CONSUME_ONLY
    return if (isLoadingAppend) TimelineScrollResolution.NONE else TimelineScrollResolution.LOAD_MORE
}


