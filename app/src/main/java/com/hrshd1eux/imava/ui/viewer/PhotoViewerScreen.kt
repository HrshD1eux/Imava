package com.hrshd1eux.imava.ui.viewer

import android.content.Intent
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTransformGestures
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Slideshow
import android.content.pm.ActivityInfo
import androidx.media3.ui.AspectRatioFrameLayout
import com.hrshd1eux.imava.core.util.FormatUtils
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.draw.clip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.ui.res.stringResource
import com.hrshd1eux.imava.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.hrshd1eux.imava.core.util.findActivity
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.model.isVideo
import com.hrshd1eux.imava.ui.MainViewModel
import com.hrshd1eux.imava.ui.common.ImavaTestTags
import androidx.compose.ui.platform.testTag

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PhotoViewerScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    // Reset orientation & custom viewer playlist on viewer exit
    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            viewModel.setCustomViewerMediaItems(null)
        }
    }

    // Auto-boost screen brightness in viewer if enabled in settings
    val prefs = remember(context) { context.getSharedPreferences("gallery_prefs", android.content.Context.MODE_PRIVATE) }
    val boostBrightness = remember(prefs) { prefs.getBoolean("viewer_boost_brightness", false) }

    DisposableEffect(boostBrightness) {
        if (boostBrightness) {
            val window = activity?.window
            val originalBrightness = window?.attributes?.screenBrightness ?: -1f
            window?.let {
                val layoutParams = it.attributes
                layoutParams.screenBrightness = 1.0f
                it.attributes = layoutParams
            }
            onDispose {
                window?.let {
                    val layoutParams = it.attributes
                    layoutParams.screenBrightness = originalBrightness
                    it.attributes = layoutParams
                }
            }
        } else {
            onDispose { }
        }
    }

    val visibleMediaItems by viewModel.viewerMediaItems.collectAsState()

    val activeItem = viewModel.activeMediaItem ?: return

    val initialActiveItem = remember { activeItem }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }

    val maxTextureDim = remember {
        try {
            val maxTex = IntArray(1)
            android.opengl.GLES20.glGetIntegerv(android.opengl.GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0)
            if (maxTex[0] >= 8192) 8192 else 4096
        } catch (_: Exception) {
            4096
        }
    }

    var deletedMediaIds by remember { mutableStateOf(emptySet<Long>()) }

    LaunchedEffect(visibleMediaItems) {
        if (deletedMediaIds.isNotEmpty()) {
            val visibleIds = visibleMediaItems.map { it.id }.toSet()
            deletedMediaIds = deletedMediaIds.intersect(visibleIds)
        }
    }

    val mediaItems = remember(visibleMediaItems, deletedMediaIds, activeItem) {
        val baseList = if (visibleMediaItems.isNotEmpty()) {
            val listWithUpdatedActive = visibleMediaItems.map { if (it.id == activeItem.id) activeItem else it }
            if (listWithUpdatedActive.none { it.id == activeItem.id } && activeItem.id !in deletedMediaIds) {
                listWithUpdatedActive + listOf(activeItem)
            } else {
                listWithUpdatedActive
            }
        } else {
            if (activeItem.id !in deletedMediaIds) listOf(activeItem) else emptyList()
        }
        baseList.filter { it.id !in deletedMediaIds }
    }

    val initialIndex = remember {
        mediaItems.indexOfFirst { it.id == initialActiveItem.id }.coerceAtLeast(0)
    }
    
    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { mediaItems.size }
    )

    val lastDeletedId by viewModel.lastDeletedMediaId.collectAsState()
    LaunchedEffect(lastDeletedId) {
        val delId = lastDeletedId
        if (delId != null && delId !in deletedMediaIds) {
            deletedMediaIds = deletedMediaIds + delId
        }
    }

    LaunchedEffect(viewModel.activeMediaItem?.id) {
        val target = viewModel.activeMediaItem ?: return@LaunchedEffect
        if (target.id in deletedMediaIds) {
            return@LaunchedEffect
        }
        val targetIdx = mediaItems.indexOfFirst { it.id == target.id }
        if (targetIdx != -1 && targetIdx != pagerState.currentPage && targetIdx != pagerState.settledPage && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(targetIdx)
        }
    }

    // Reset zoom state on page navigation
    LaunchedEffect(pagerState.currentPage) {
        isCurrentPageZoomed = false
    }

    // Auto-dismiss if media list becomes empty
    LaunchedEffect(mediaItems.isEmpty()) {
        if (mediaItems.isEmpty()) {
            viewModel.activeMediaItem = null
        }
    }

    // Update viewModel.activeMediaItem only when settled, with zero scroll interruption
    LaunchedEffect(pagerState.settledPage) {
        val currentMedia = mediaItems.getOrNull(pagerState.settledPage)
        if (currentMedia != null && currentMedia.id != viewModel.activeMediaItem?.id) {
            viewModel.activeMediaItem = currentMedia
        }
    }

    var isGuestModeLocked by remember { mutableStateOf(false) }
    var sharePrivacyMode by remember { mutableStateOf(com.hrshd1eux.imava.core.util.SharePrivacyMode.STRIP_ALL) }

    fun promptExitGuestMode() {
        com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
            activity = context,
            title = context.getString(R.string.viewer_unlock_gallery_title),
            subtitle = context.getString(R.string.viewer_guest_bio_subtitle),
            onSuccess = {
                isGuestModeLocked = false
                try {
                    activity?.stopLockTask()
                } catch (_: Exception) {}
                com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                android.widget.Toast.makeText(context, context.getString(R.string.viewer_guest_unlocked_toast), android.widget.Toast.LENGTH_SHORT).show()
            },
            onError = { err ->
                com.hrshd1eux.imava.core.util.HapticUtil.performError(context)
                android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show()
            }
        )
    }

    var showChrome by remember { mutableStateOf(true) }
    var isSlideshowActive by remember { mutableStateOf(false) }

    BackHandler(enabled = isGuestModeLocked) {
        promptExitGuestMode()
    }

    BackHandler(enabled = isSlideshowActive && !isGuestModeLocked) {
        isSlideshowActive = false
        showChrome = true
    }

    val toggleChromeOrStopSlideshow: () -> Unit = {
        if (isSlideshowActive) {
            isSlideshowActive = false
            showChrome = true
        } else {
            showChrome = !showChrome
        }
    }
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isWideScreen = configuration.screenWidthDp >= 600
    var showSideInspector by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showOcrSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showImavaDropDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showDeletePermanentlyConfirmDialog by remember { mutableStateOf(false) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var showMoveToAlbumDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInputText by remember { mutableStateOf("") }
    var showVaultConfirmDialog by remember { mutableStateOf(false) }
    var showVaultSetupRequiredDialog by remember { mutableStateOf(false) }
    var showVaultUnlockDialogForSetup by remember { mutableStateOf(false) }
    var showSetAsDialog by remember { mutableStateOf(false) }
    var showAlbumCoverChooserDialog by remember { mutableStateOf(false) }
    var showVideoTrimDialog by remember { mutableStateOf(false) }

    var isMotionPhoto by remember { mutableStateOf(false) }
    var isPlayingMotionPhoto by remember { mutableStateOf(false) }
    var motionVideoFile by remember { mutableStateOf<java.io.File?>(null) }
    val scope = rememberCoroutineScope()

    val currentItem = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
    val settledItem = mediaItems.getOrNull(pagerState.settledPage) ?: activeItem

    LaunchedEffect(settledItem.id) {
        isPlayingMotionPhoto = false
        motionVideoFile = null
        if (settledItem is com.hrshd1eux.imava.data.model.MediaItem.Photo) {
            val info = com.hrshd1eux.imava.core.util.MotionPhotoUtil.checkMotionPhoto(context, settledItem.uri)
            isMotionPhoto = info.isMotionPhoto
        } else {
            isMotionPhoto = false
        }
    }

    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var showMotionExportDialog by remember { mutableStateOf(false) }
    var targetKbInput by remember { mutableStateOf("15") }
    var videoResizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    LaunchedEffect(isSlideshowActive) {
        if (isSlideshowActive) {
            showChrome = false
        }
    }

    LaunchedEffect(isSlideshowActive, pagerState.currentPage) {
        if (isSlideshowActive && mediaItems.isNotEmpty() && !pagerState.isScrollInProgress) {
            kotlinx.coroutines.delay(3500L)
            if (isSlideshowActive) {
                val nextPage = (pagerState.currentPage + 1) % mediaItems.size
                pagerState.animateScrollToPage(
                    page = nextPage,
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 800)
                )
            }
        }
    }

    val infoSheetState = rememberModalBottomSheetState()


    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dismissResetJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 110.dp.toPx() } }

    // Disable vertical swipe-to-dismiss while zoomed in or guest-pinned.
    val swipeDismissModifier = Modifier.verticalSwipeToDismiss(
        enabled = !isCurrentPageZoomed && !isGuestModeLocked,
        dismissThresholdPx = dismissThresholdPx,
        onDragStart = {
            dismissResetJob?.cancel()
        },
        onDragDelta = { dy ->
            if (dy > 0f || dragOffsetY > 0f) {
                dragOffsetY = (dragOffsetY + dy).coerceAtLeast(0f)
            }
        },
        onRelease = { velocityY ->
            if (dragOffsetY > dismissThresholdPx || velocityY > 900f) {
                viewModel.activeMediaItem = null
                if (viewModel.isExternalViewIntent) {
                    activity?.finish()
                }
            } else if (dragOffsetY > 0f) {
                val startOffset = dragOffsetY
                dismissResetJob?.cancel()
                dismissResetJob = scope.launch {
                    val anim = Animatable(startOffset)
                    anim.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                    ) {
                        dragOffsetY = value
                    }
                }
            } else {
                dragOffsetY = 0f
            }
        }
    )

    val containerScale = (1f - (dragOffsetY / 1600f)).coerceIn(0.7f, 1f)
    val containerAlpha = (1f - (dragOffsetY / 800f)).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag(ImavaTestTags.OVERLAY_VIEWER)
            .background(Color.Black.copy(alpha = containerAlpha))
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(swipeDismissModifier)
            ) {

        HorizontalPager(
            state = pagerState,
            key = { page -> mediaItems.getOrNull(page)?.let { "${it.id}_${it.isPending}_${it.size}_${it.path}" } ?: page.toString() },
            userScrollEnabled = !isSlideshowActive && !isGuestModeLocked,
            beyondBoundsPageCount = 1,
            pageSpacing = 16.dp,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    translationY = dragOffsetY,
                    scaleX = containerScale,
                    scaleY = containerScale
                )
        ) { page ->
            val item = mediaItems.getOrNull(page)
            if (item != null) {
                val displayMaxDim = 2048
                var isZoomDetailRequested by remember(item.id, item.path) { mutableStateOf(false) }
                val needsHiResOnZoom = !item.isHidden && (item.width <= 0 || item.height <= 0 || maxOf(item.width, item.height) > displayMaxDim)
                val useHiResTarget = isZoomDetailRequested && needsHiResOnZoom
                val fitCacheKey = if (!item.isHidden) "${item.uri}_${item.dateTaken}_viewer_fit" else null
                val hiResCacheKey = if (!item.isHidden) "${item.uri}_${item.dateTaken}_viewer_hi" else null
                val thumbCacheKey = if (!item.isHidden) "${item.uri}_${item.dateTaken}" else null

                val imageRequest = remember(item.uri, item.dateTaken, item.width, item.height, item.isPending, item.size, maxTextureDim, useHiResTarget) {
                    val targetDim = if (useHiResTarget) maxTextureDim else displayMaxDim
                    val viewerCachePolicy = if (item.isHidden) coil.request.CachePolicy.DISABLED else coil.request.CachePolicy.ENABLED
                    val builder = coil.request.ImageRequest.Builder(context)
                        .data(item.uri)
                        .crossfade(false)
                        .diskCachePolicy(viewerCachePolicy)
                        .memoryCachePolicy(viewerCachePolicy)
                        .allowHardware(!item.isHidden)
                        .error(android.R.drawable.ic_menu_report_image)
                        .fallback(android.R.drawable.ic_menu_report_image)

                    if (useHiResTarget) {
                        hiResCacheKey?.let { builder.memoryCacheKey(it) }
                        fitCacheKey?.let { builder.placeholderMemoryCacheKey(it) }
                    } else {
                        fitCacheKey?.let { builder.memoryCacheKey(it) }
                        thumbCacheKey?.let { builder.placeholderMemoryCacheKey(it) }
                    }

                    if (item.width > 0 && item.height > 0) {
                        val maxOriginal = maxOf(item.width, item.height)
                        if (maxOriginal > targetDim) {
                            val scale = targetDim.toFloat() / maxOriginal.toFloat()
                            val targetW = (item.width * scale).toInt().coerceAtLeast(1)
                            val targetH = (item.height * scale).toInt().coerceAtLeast(1)
                            builder.size(targetW, targetH)
                                .precision(coil.size.Precision.EXACT)
                        } else {
                            builder.size(coil.size.Size.ORIGINAL)
                        }
                    } else {
                        builder.size(targetDim, targetDim)
                            .precision(coil.size.Precision.INEXACT)
                    }
                    builder.build()
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (item.isVideo) {
                        VideoPlayerContainer(
                            uri = item.uri,
                            title = item.path.substringAfterLast('/'),
                            isSelectedPage = (page == pagerState.settledPage),
                            isScrollInProgress = pagerState.isScrollInProgress,
                            showChrome = showChrome,
                            onTap = toggleChromeOrStopSlideshow,
                            resizeMode = videoResizeMode,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (isPlayingMotionPhoto && motionVideoFile != null && page == pagerState.currentPage) {
                        VideoPlayerContainer(
                            uri = android.net.Uri.fromFile(motionVideoFile),
                            title = stringResource(R.string.motion_photo),
                            isSelectedPage = true,
                            isScrollInProgress = pagerState.isScrollInProgress,
                            showChrome = showChrome,
                            onTap = toggleChromeOrStopSlideshow,
                            resizeMode = videoResizeMode,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val isPendingCapture = item.isPending ||
                            item.path.contains("/.pending-") ||
                            item.path.substringAfterLast('/').startsWith(".pending", ignoreCase = true) ||
                            item.path.contains(".pending") ||
                            (item.size == 0L && !item.isVideo) ||
                            (item.width == 0 && item.height == 0 && item.size == 0L && !item.isVideo)

                        if (isPendingCapture) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = stringResource(R.string.saving_photo),
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        } else {
                            val pageZoomState = rememberZoomState(
                                initialContentAspectRatio = if (item.width > 0 && item.height > 0) {
                                    item.width.toFloat() / item.height.toFloat()
                                } else {
                                    0f
                                }
                            )

                            LaunchedEffect(pagerState.settledPage) {
                                if (page != pagerState.settledPage) {
                                    pageZoomState.reset()
                                    isZoomDetailRequested = false
                                }
                            }

                            LaunchedEffect(pageZoomState.scale) {
                                if (page == pagerState.currentPage) {
                                    isCurrentPageZoomed = pageZoomState.scale > 1.01f
                                    if (pageZoomState.scale > 1.35f) {
                                        isZoomDetailRequested = true
                                    }
                                }
                            }

                            AsyncImage(
                                model = imageRequest,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                onSuccess = { success ->
                                    val intrinsic = success.painter.intrinsicSize
                                    pageZoomState.updateContentSize(intrinsic.width, intrinsic.height)
                                },
                                onError = { viewModel.evictMissingMediaIfAbsent(item) },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zoomable(
                                        state = pageZoomState,
                                        onTap = toggleChromeOrStopSlideshow
                                    )
                            )
                        }
                    }
                }
            }
        }


        androidx.compose.animation.AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            val rawFileName = currentItem.path.substringAfterLast('/')
            val fileName = when {
                currentItem.isPending || rawFileName.contains(".pending", ignoreCase = true) -> {
                    val candidate = rawFileName.removePrefix(".").substringAfter("pending-", "").substringAfter("-", "")
                    if (candidate.isNotBlank() && !candidate.startsWith("pending", ignoreCase = true) && !candidate.all { it.isDigit() }) {
                        candidate
                    } else {
                        stringResource(R.string.processing_photo)
                    }
                }
                rawFileName.all { it.isDigit() } || rawFileName.startsWith("media:", ignoreCase = true) -> {
                    stringResource(R.string.viewer_photo_fallback)
                }
                else -> rawFileName
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (isGuestModeLocked) {
                            promptExitGuestMode()
                        } else {
                            viewModel.activeMediaItem = null
                            if (viewModel.isExternalViewIntent) {
                                activity?.finish()
                            }
                        }
                    }
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Color.White)
                }

                if (isGuestModeLocked) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .clickable { promptExitGuestMode() }
                            .padding(end = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.viewer_pinned_guest_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = fileName,
                    style = MaterialTheme.typography.titleMedium,
                    lineHeight = 18.sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                )


                if (isMotionPhoto) {
                    FilterChip(
                        selected = isPlayingMotionPhoto,
                        onClick = {
                            scope.launch {
                                if (isPlayingMotionPhoto) {
                                    isPlayingMotionPhoto = false
                                } else {
                                    val info = com.hrshd1eux.imava.core.util.MotionPhotoUtil.checkMotionPhoto(context, currentItem.uri)
                                    val file = com.hrshd1eux.imava.core.util.MotionPhotoUtil.extractMotionVideo(context, currentItem.uri, info)
                                    if (file != null) {
                                        motionVideoFile = file
                                        isPlayingMotionPhoto = true
                                    } else {
                                        android.widget.Toast.makeText(context, context.getString(R.string.viewer_motion_unavailable), android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        label = { Text(if (isPlayingMotionPhoto) stringResource(R.string.viewer_motion_playing) else stringResource(R.string.viewer_motion_chip), color = Color.White) },
                        modifier = Modifier.padding(end = 4.dp)
                    )

                    IconButton(
                        onClick = {
                            scope.launch {
                                val info = com.hrshd1eux.imava.core.util.MotionPhotoUtil.checkMotionPhoto(context, currentItem.uri)
                                val file = com.hrshd1eux.imava.core.util.MotionPhotoUtil.extractMotionVideo(context, currentItem.uri, info)
                                if (file != null) {
                                    motionVideoFile = file
                                    showMotionExportDialog = true
                                } else {
                                    android.widget.Toast.makeText(context, context.getString(R.string.viewer_motion_unavailable), android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) {
                        Icon(imageVector = Icons.Rounded.MovieFilter, contentDescription = stringResource(R.string.viewer_motion_tools_cd), tint = Color.White)
                    }
                }

                if (currentItem is com.hrshd1eux.imava.data.model.MediaItem.Video) {
                    IconButton(onClick = {
                        scope.launch {
                            android.widget.Toast.makeText(context, context.getString(R.string.viewer_muting_video), android.widget.Toast.LENGTH_SHORT).show()
                            val mutedUri = com.hrshd1eux.imava.core.util.VideoMuterUtil.muteVideo(context, currentItem.uri)
                            if (mutedUri != null) {
                                com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                android.widget.Toast.makeText(context, context.getString(R.string.viewer_muted_saved_toast), android.widget.Toast.LENGTH_LONG).show()
                            } else {
                                com.hrshd1eux.imava.core.util.HapticUtil.performError(context)
                                android.widget.Toast.makeText(context, context.getString(R.string.viewer_mute_failed_toast), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) {
                        Icon(imageVector = Icons.AutoMirrored.Rounded.VolumeOff, contentDescription = stringResource(R.string.viewer_mute_video_cd), tint = Color.White)
                    }
                }


                if (!currentItem.isVideo) {
                    IconButton(onClick = { showOcrSheet = true }) {
                        Icon(imageVector = Icons.Rounded.TextFields, contentDescription = stringResource(R.string.viewer_scan_ocr_cd), tint = Color.White)
                    }
                }

                IconButton(onClick = {
                    if (isWideScreen) {
                        showSideInspector = !showSideInspector
                    } else {
                        showInfoSheet = true
                    }
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = stringResource(R.string.info),
                        tint = if (isWideScreen && showSideInspector) MaterialTheme.colorScheme.primary else Color.White
                    )
                }

                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(imageVector = Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.viewer_more_options_cd), tint = Color.White)
                    }

                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem

                        DropdownMenuItem(
                            text = { Text(if (isGuestModeLocked) stringResource(R.string.viewer_menu_unlock_guest) else stringResource(R.string.viewer_menu_pin_guest)) },
                            leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                if (isGuestModeLocked) {
                                    promptExitGuestMode()
                                } else {
                                    isGuestModeLocked = true
                                    try {
                                        activity?.startLockTask()
                                    } catch (_: Exception) {}
                                    com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                    android.widget.Toast.makeText(context, context.getString(R.string.viewer_guest_active_toast), android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        )
                        if (!item.isHidden) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_move_copy)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showMoveToAlbumDialog = true
                                }
                            )
                        }

                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_rename)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                renameInputText = java.io.File(item.path).nameWithoutExtension
                                showRenameDialog = true
                            }
                        )

                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.viewer_menu_tags)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Style,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                if (isWideScreen) {
                                    showSideInspector = true
                                } else {
                                    showInfoSheet = true
                                }
                            }
                        )

                        if (!item.isVideo) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_scan_ocr)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.TextFields,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showOcrSheet = true
                                }
                            )
                        }

                        if (!viewModel.isVaultDisabled || item.isHidden) {
                            DropdownMenuItem(
                                text = { Text(if (item.isHidden) stringResource(R.string.viewer_menu_unhide_vault) else stringResource(R.string.viewer_menu_move_vault)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (item.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    if (item.isHidden) {
                                        val currentIndex = pagerState.currentPage
                                        val nextItem = if (currentIndex + 1 < mediaItems.size) mediaItems[currentIndex + 1] else if (currentIndex - 1 >= 0) mediaItems[currentIndex - 1] else null
                                        deletedMediaIds = deletedMediaIds + item.id
                                        viewModel.activeMediaItem = nextItem
                                        viewModel.toggleHidden(context, item, nextItem)
                                    } else {
                                        showVaultConfirmDialog = true
                                    }
                                }
                            )
                        }

                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.viewer_menu_start_slideshow)) },
                            leadingIcon = { Icon(Icons.Rounded.Slideshow, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                isSlideshowActive = true
                            }
                        )

                        if (!item.isHidden) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_set_wallpaper)) },
                                leadingIcon = { Icon(Icons.Rounded.Wallpaper, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showWallpaperDialog = true
                                }
                            )

                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_set_album_cover)) },
                                leadingIcon = { Icon(Icons.Rounded.PhotoAlbum, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showAlbumCoverChooserDialog = true
                                }
                            )
                        }

                        if (item is com.hrshd1eux.imava.data.model.MediaItem.Photo && !item.isHidden) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_save_clean_copy)) },
                                leadingIcon = { Icon(Icons.Rounded.PrivacyTip, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.exportCleanCopy(context, item)
                                }
                            )

                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_print_photo)) },
                                leadingIcon = { Icon(Icons.Rounded.Print, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    scope.launch {
                                        com.hrshd1eux.imava.core.util.PrintUtil.printPhoto(context, item)
                                    }
                                }
                            )
                        }

                        if (item is com.hrshd1eux.imava.data.model.MediaItem.Video) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_extract_audio)) },
                                leadingIcon = { Icon(Icons.Rounded.Audiotrack, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    scope.launch {
                                        android.widget.Toast.makeText(context, context.getString(R.string.viewer_extracting_audio_toast), android.widget.Toast.LENGTH_SHORT).show()
                                        val name = java.io.File(item.path).nameWithoutExtension
                                        val audioUri = com.hrshd1eux.imava.core.util.AudioExtractor.extractAudioFromVideo(context, item.uri, name)
                                        if (audioUri != null) {
                                            com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                            android.widget.Toast.makeText(context, context.getString(R.string.viewer_audio_saved_toast), android.widget.Toast.LENGTH_LONG).show()
                                        } else {
                                            com.hrshd1eux.imava.core.util.HapticUtil.performError(context)
                                            android.widget.Toast.makeText(context, context.getString(R.string.viewer_audio_failed_toast), android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )

                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_trim_gif)) },
                                leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showVideoTrimDialog = true
                                }
                            )

                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_mute_copy)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.VolumeOff, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    scope.launch {
                                        android.widget.Toast.makeText(context, context.getString(R.string.viewer_muting_video), android.widget.Toast.LENGTH_SHORT).show()
                                        val mutedUri = com.hrshd1eux.imava.core.util.VideoMuterUtil.muteVideo(context, item.uri)
                                        if (mutedUri != null) {
                                            com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                            android.widget.Toast.makeText(context, context.getString(R.string.viewer_muted_saved_toast), android.widget.Toast.LENGTH_LONG).show()
                                        } else {
                                            com.hrshd1eux.imava.core.util.HapticUtil.performError(context)
                                            android.widget.Toast.makeText(context, context.getString(R.string.viewer_mute_failed_toast), android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )

                            val aspectLabel = when (videoResizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> stringResource(R.string.viewer_aspect_fit)
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> stringResource(R.string.viewer_aspect_zoom)
                                else -> stringResource(R.string.viewer_aspect_fill)
                            }
                            DropdownMenuItem(
                                text = { Text(aspectLabel) },
                                leadingIcon = { Icon(Icons.Rounded.AspectRatio, contentDescription = null) },
                                onClick = {
                                    videoResizeMode = when (videoResizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    showMoreMenu = false
                                }
                            )
                        }

                        if (item is com.hrshd1eux.imava.data.model.MediaItem.Photo) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_compress_image)) },
                                leadingIcon = { Icon(Icons.Rounded.Compress, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showCompressDialog = true
                                }
                            )

                            if (isMotionPhoto) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.viewer_menu_motion_tools)) },
                                    leadingIcon = { Icon(Icons.Rounded.MovieFilter, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        scope.launch {
                                            val info = com.hrshd1eux.imava.core.util.MotionPhotoUtil.checkMotionPhoto(context, item.uri)
                                            val file = com.hrshd1eux.imava.core.util.MotionPhotoUtil.extractMotionVideo(context, item.uri, info)
                                            if (file != null) {
                                                motionVideoFile = file
                                                showMotionExportDialog = true
                                            } else {
                                                android.widget.Toast.makeText(context, context.getString(R.string.viewer_motion_unavailable), android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                )
                            }

                            if (item.mimeType.contains("gif", ignoreCase = true) || item.mimeType.contains("webp", ignoreCase = true)) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.viewer_menu_save_frame)) },
                                    leadingIcon = { Icon(Icons.Rounded.Photo, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        scope.launch(Dispatchers.IO) {
                                            try {
                                                val loader = coil.Coil.imageLoader(context)
                                                val req = coil.request.ImageRequest.Builder(context)
                                                    .data(item.uri)
                                                    .allowHardware(false)
                                                    .build()
                                                val result = loader.execute(req)
                                                val drawable = result.drawable
                                                val bitmap = (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                                                if (bitmap != null) {
                                                    val framesDir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "Frames")
                                                    framesDir.mkdirs()
                                                    val frameFile = java.io.File(framesDir, "Frame_${System.currentTimeMillis()}.jpg")
                                                    java.io.FileOutputStream(frameFile).use { out ->
                                                        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                                                    }
                                                    android.media.MediaScannerConnection.scanFile(context, arrayOf(frameFile.absolutePath), null, null)
                                                    withContext(Dispatchers.Main) {
                                                        com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                                        android.widget.Toast.makeText(context, context.getString(R.string.viewer_frame_saved_toast), android.widget.Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            } catch (e: Exception) {
                                                e.printStackTrace()
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }


        androidx.compose.animation.AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isGuestModeLocked) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { promptExitGuestMode() }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.PushPin, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.viewer_pinned_banner_unlock),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (item.isTrashed) {

                        IconButton(onClick = {
                            com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                            showRestoreConfirmDialog = true
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.RestoreFromTrash,
                                contentDescription = stringResource(R.string.action_restore),
                                tint = Color.White
                            )
                        }

                        IconButton(onClick = {
                            com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                            showDeletePermanentlyConfirmDialog = true
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = stringResource(R.string.delete_permanently),
                                tint = Color.Red
                            )
                        }
                    } else {

                        IconButton(onClick = {
                            com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                            viewModel.toggleFavorite(item)
                        }) {
                            Icon(
                                imageVector = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = stringResource(R.string.action_favorite),
                                tint = if (item.isFavorite) Color.Red else Color.White
                            )
                        }

                        if (item is com.hrshd1eux.imava.data.model.MediaItem.Photo) {
                            IconButton(onClick = {
                                com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                                viewModel.editingMediaItem = item
                            }) {
                                Icon(imageVector = Icons.Rounded.Edit, contentDescription = stringResource(R.string.action_edit), tint = Color.White)
                            }
                        }

                        IconButton(onClick = {
                            com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                            showShareDialog = true
                        }) {
                            Icon(imageVector = Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share), tint = Color.White)
                        }

                        if (item.isHidden) {
                            IconButton(onClick = {
                                com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                                val currentIndex = pagerState.currentPage
                                val nextItem = if (currentIndex + 1 < mediaItems.size) mediaItems[currentIndex + 1] else if (currentIndex - 1 >= 0) mediaItems[currentIndex - 1] else null
                                deletedMediaIds = deletedMediaIds + item.id
                                viewModel.activeMediaItem = nextItem
                                viewModel.toggleHidden(context, item, nextItem)
                            }) {
                                Icon(imageVector = Icons.Rounded.Visibility, contentDescription = stringResource(R.string.action_unhide), tint = Color.White)
                            }
                        } else {
                            IconButton(onClick = {
                                com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                                showMoveToAlbumDialog = true
                            }) {
                                Icon(imageVector = Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = stringResource(R.string.move_to_album), tint = Color.White)
                            }
                        }

                        IconButton(onClick = {
                            com.hrshd1eux.imava.core.util.HapticUtil.performLongPress(context)
                            if (item.isHidden) {
                                showDeletePermanentlyConfirmDialog = true
                            } else {
                                showDeleteConfirmDialog = true
                            }
                        }) {
                            Icon(imageVector = Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete), tint = Color.White)
                        }
                    }
                }
            }
        }
            }

            if (isWideScreen && showSideInspector) {
                Surface(
                    modifier = Modifier
                        .width(360.dp)
                        .fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.viewer_details_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(onClick = { showSideInspector = false }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.viewer_close_inspector_cd))
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        val inspectItem = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
                        MediaInfoContent(
                            item = inspectItem,
                            onUpdateDateTaken = { newDate ->
                                viewModel.updateMediaDateTaken(context, inspectItem, newDate)
                            },
                            onUpdateTags = { newTags ->
                                viewModel.updateMediaTags(inspectItem, newTags)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (showShareDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            AlertDialog(
                onDismissRequest = { showShareDialog = false },
                title = { Text(stringResource(R.string.viewer_share_privately_title)) },
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.share_choose_privacy),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { sharePrivacyMode = com.hrshd1eux.imava.core.util.SharePrivacyMode.STRIP_ALL }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = sharePrivacyMode == com.hrshd1eux.imava.core.util.SharePrivacyMode.STRIP_ALL,
                                onClick = { sharePrivacyMode = com.hrshd1eux.imava.core.util.SharePrivacyMode.STRIP_ALL }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(stringResource(R.string.share_strip_all), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.share_strip_all_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { sharePrivacyMode = com.hrshd1eux.imava.core.util.SharePrivacyMode.FUZZ_LOCATION }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = sharePrivacyMode == com.hrshd1eux.imava.core.util.SharePrivacyMode.FUZZ_LOCATION,
                                onClick = { sharePrivacyMode = com.hrshd1eux.imava.core.util.SharePrivacyMode.FUZZ_LOCATION }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(stringResource(R.string.share_fuzz_gps), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.share_fuzz_gps_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { sharePrivacyMode = com.hrshd1eux.imava.core.util.SharePrivacyMode.FULL_METADATA }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = sharePrivacyMode == com.hrshd1eux.imava.core.util.SharePrivacyMode.FULL_METADATA,
                                onClick = { sharePrivacyMode = com.hrshd1eux.imava.core.util.SharePrivacyMode.FULL_METADATA }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(stringResource(R.string.share_full_metadata), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.share_full_metadata_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        if (item is com.hrshd1eux.imava.data.model.MediaItem.Video &&
                            sharePrivacyMode != com.hrshd1eux.imava.core.util.SharePrivacyMode.FULL_METADATA
                        ) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.share_video_privacy_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (!item.isHidden) {
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Spacer(modifier = Modifier.height(10.dp))

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showShareDialog = false
                                        showImavaDropDialog = true
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WifiTethering,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = stringResource(R.string.share_via_wifi_drop_title),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = stringResource(R.string.share_via_wifi_drop_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showShareDialog = false
                            viewModel.shareSingleMedia(context, item, sharePrivacyMode)
                        }
                    ) {
                        Text(stringResource(R.string.action_share))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showShareDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (showImavaDropDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            com.hrshd1eux.imava.ui.p2p.ImavaDropDialog(
                itemsToShare = listOf(item),
                onDismissRequest = { showImavaDropDialog = false }
            )
        }


        if (showOcrSheet) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            OcrScanBottomSheet(
                item = item,
                viewModel = viewModel,
                onDismiss = { showOcrSheet = false }
            )
        }

        if (showInfoSheet) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            InfoBottomSheet(
                item = item,
                sheetState = infoSheetState,
                onDismissRequest = { showInfoSheet = false },
                onUpdateDateTaken = { newDate ->
                    viewModel.updateMediaDateTaken(context, item, newDate)
                },
                onUpdateTags = { newTags ->
                    viewModel.updateMediaTags(item, newTags)
                }
            )
        }

        if (showDeleteConfirmDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            AlertDialog(
                onDismissRequest = { showDeleteConfirmDialog = false },
                title = { Text(stringResource(R.string.trash_items_confirm_title)) },
                text = { Text(stringResource(R.string.viewer_trash_single_message)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showDeleteConfirmDialog = false
                            val currentIndex = pagerState.currentPage
                            val nextItem = if (currentIndex + 1 < mediaItems.size) mediaItems[currentIndex + 1] else if (currentIndex - 1 >= 0) mediaItems[currentIndex - 1] else null
                            deletedMediaIds = deletedMediaIds + item.id
                            if (nextItem != null) {
                                viewModel.activeMediaItem = nextItem
                            }
                            viewModel.toggleTrashed(context, item, nextItem)
                            if (nextItem == null) {
                                viewModel.activeMediaItem = null
                                if (viewModel.isExternalViewIntent) {
                                    activity?.finish()
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.move_to_trash))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (showRestoreConfirmDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            AlertDialog(
                onDismissRequest = { showRestoreConfirmDialog = false },
                icon = { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text(stringResource(R.string.viewer_restore_single_title)) },
                text = { Text(stringResource(R.string.viewer_restore_single_message)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showRestoreConfirmDialog = false
                            com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                            val currentIndex = pagerState.currentPage
                            val nextItem = if (currentIndex + 1 < mediaItems.size) mediaItems[currentIndex + 1] else if (currentIndex - 1 >= 0) mediaItems[currentIndex - 1] else null
                            deletedMediaIds = deletedMediaIds + item.id
                            if (nextItem != null) {
                                viewModel.activeMediaItem = nextItem
                            }
                            viewModel.toggleTrashed(context, item, nextItem)
                            if (nextItem == null) {
                                viewModel.activeMediaItem = null
                                if (viewModel.isExternalViewIntent) {
                                    activity?.finish()
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_restore))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRestoreConfirmDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (showDeletePermanentlyConfirmDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            AlertDialog(
                onDismissRequest = { showDeletePermanentlyConfirmDialog = false },
                title = { Text(stringResource(R.string.delete_permanently_confirm_title)) },
                text = { Text(stringResource(R.string.viewer_delete_single_message)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showDeletePermanentlyConfirmDialog = false
                            val currentIndex = pagerState.currentPage
                            val nextItem = if (currentIndex + 1 < mediaItems.size) mediaItems[currentIndex + 1] else if (currentIndex - 1 >= 0) mediaItems[currentIndex - 1] else null
                            deletedMediaIds = deletedMediaIds + item.id
                            if (nextItem != null) {
                                viewModel.activeMediaItem = nextItem
                            }
                            viewModel.deletePermanently(context, item, nextItem)
                            if (nextItem == null) {
                                viewModel.activeMediaItem = null
                                if (viewModel.isExternalViewIntent) {
                                    activity?.finish()
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeletePermanentlyConfirmDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (showRenameDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            val rawFullName = item.path.substringAfterLast('/')
            val ext = if (rawFullName.contains('.')) "." + rawFullName.substringAfterLast('.') else ""
            val nameWithoutExt = rawFullName.removeSuffix(ext)
            
            var customRenameText by remember(item.id, showRenameDialog) { mutableStateOf(nameWithoutExt) }

            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.DriveFileRenameOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                },
                title = {
                    Text(
                        text = stringResource(R.string.rename_file),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .imePadding()
                    ) {

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = item.uri,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(MaterialTheme.shapes.small),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rawFullName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${FormatUtils.formatFileSize(item.size)} • ${if (item.width > 0) "${item.width}×${item.height}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        OutlinedTextField(
                            value = customRenameText,
                            onValueChange = { customRenameText = it },
                            label = { Text(stringResource(R.string.new_file_name)) },
                            placeholder = { Text(stringResource(R.string.enter_name)) },
                            singleLine = true,
                            trailingIcon = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    if (customRenameText.isNotEmpty()) {
                                        IconButton(
                                            onClick = { customRenameText = "" },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Clear,
                                                contentDescription = stringResource(R.string.viewer_clear_cd),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    if (ext.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    MaterialTheme.colorScheme.primaryContainer,
                                                    MaterialTheme.shapes.extraSmall
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = ext,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            },
                            supportingText = {
                                Text(
                                    text = if (ext.isNotEmpty()) stringResource(R.string.extension_preserved_format, ext) else "",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = customRenameText.isNotBlank() && customRenameText.trim() != nameWithoutExt,
                        onClick = {
                            if (customRenameText.isNotBlank()) {
                                showRenameDialog = false
                                val finalName = customRenameText.trim() + ext
                                com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                                viewModel.renameMedia(context, item, finalName)
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_rename))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (showAlbumCoverChooserDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            val buckets by viewModel.buckets.collectAsState()
            AlertDialog(
                onDismissRequest = { showAlbumCoverChooserDialog = false },
                icon = { Icon(Icons.Rounded.PhotoAlbum, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text(stringResource(R.string.viewer_set_album_cover_title)) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.viewer_set_album_cover_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                            items(buckets) { bucket ->
                                val isCurrent = bucket.id == item.bucketId
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable {
                                            viewModel.setCustomAlbumCover(bucket.id, item.id)
                                            showAlbumCoverChooserDialog = false
                                            com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                            android.widget.Toast.makeText(context, context.getString(R.string.viewer_cover_updated_fmt, bucket.name), android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(bucket.name, style = MaterialTheme.typography.titleSmall)
                                            Text(stringResource(R.string.items_count_fmt, bucket.count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (isCurrent) {
                                            Text(stringResource(R.string.viewer_current_album_badge), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showAlbumCoverChooserDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (showMoveToAlbumDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            val bucketList by viewModel.buckets.collectAsState()
            if (item != null) {
                val itemParentPath = remember(item.path) {
                    java.io.File(item.path).parentFile?.absolutePath
                }
                com.hrshd1eux.imava.ui.common.MoveCopyAlbumDialog(
                    buckets = bucketList,
                    isCopy = false,
                    currentBucketId = item.bucketId,
                    currentBucketIds = setOf(item.bucketId),
                    currentBucketPath = itemParentPath,
                    onDismiss = { showMoveToAlbumDialog = false },
                    onConfirm = { targetDir, isCopy ->
                        showMoveToAlbumDialog = false
                        viewModel.moveOrCopyMedia(context, listOf(item), targetDir, isCopy) { count ->
                            if (!isCopy && count > 0) {
                                val currentIndex = pagerState.currentPage
                                val nextItem = if (currentIndex + 1 < mediaItems.size) mediaItems[currentIndex + 1] else if (currentIndex - 1 >= 0) mediaItems[currentIndex - 1] else null
                                deletedMediaIds = deletedMediaIds + item.id
                                if (nextItem != null) {
                                    viewModel.activeMediaItem = nextItem
                                } else {
                                    viewModel.activeMediaItem = null
                                    if (viewModel.isExternalViewIntent) {
                                        activity?.finish()
                                    }
                                }
                            }
                        }
                    }
                )
            }
        }

        if (showVaultConfirmDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            AlertDialog(
                onDismissRequest = { showVaultConfirmDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text(stringResource(R.string.vault_hide_dialog_title)) },
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.viewer_hide_single_message),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.viewer_hide_allow_next_single),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showVaultConfirmDialog = false
                            val vaultPrefs = context.getSharedPreferences("vault_prefs", android.content.Context.MODE_PRIVATE)
                            val storedPinHash = vaultPrefs.getString("vault_pin_hash", null)
                            val legacyPin = vaultPrefs.getString("vault_pin", null)
                            val isVaultDisabled = vaultPrefs.getBoolean("vault_disabled", false)
                            val isConfigured = !isVaultDisabled && (storedPinHash != null || legacyPin != null)

                            if (!isConfigured) {
                                showVaultSetupRequiredDialog = true
                            } else {
                                val currentIndex = pagerState.currentPage
                                val nextItem = if (currentIndex + 1 < mediaItems.size) mediaItems[currentIndex + 1] else if (currentIndex - 1 >= 0) mediaItems[currentIndex - 1] else null
                                deletedMediaIds = deletedMediaIds + item.id
                                if (nextItem != null) {
                                    viewModel.activeMediaItem = nextItem
                                } else {
                                    viewModel.activeMediaItem = null
                                    if (viewModel.isExternalViewIntent) {
                                        activity?.finish()
                                    }
                                }
                                viewModel.toggleHidden(context, item, nextItem)
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_continue))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showVaultConfirmDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (showVaultSetupRequiredDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            AlertDialog(
                onDismissRequest = { showVaultSetupRequiredDialog = false },
                icon = { Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text(stringResource(R.string.vault_setup_required_title)) },
                text = {
                    Text(stringResource(R.string.viewer_vault_setup_single_message))
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showVaultSetupRequiredDialog = false
                            showVaultUnlockDialogForSetup = true
                        }
                    ) {
                        Text(stringResource(R.string.vault_setup_button))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showVaultSetupRequiredDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (showVaultUnlockDialogForSetup) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            com.hrshd1eux.imava.ui.vault.VaultUnlockDialog(
                onDismiss = { showVaultUnlockDialogForSetup = false },
                onUnlockSuccess = {
                    showVaultUnlockDialogForSetup = false
                    val currentIndex = pagerState.currentPage
                    val nextItem = if (currentIndex + 1 < mediaItems.size) mediaItems[currentIndex + 1] else if (currentIndex - 1 >= 0) mediaItems[currentIndex - 1] else null
                    deletedMediaIds = deletedMediaIds + item.id
                    viewModel.activeMediaItem = nextItem
                    viewModel.toggleHidden(context, item, nextItem)
                    android.widget.Toast.makeText(context, context.getString(R.string.viewer_item_protected_vault_toast), android.widget.Toast.LENGTH_SHORT).show()
                }
            )
        }

        if (isSlideshowActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 16.dp)
                    .background(Color.Black.copy(alpha = 0.7f), CircleShape)
                    .clickable { isSlideshowActive = false }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(stringResource(R.string.viewer_pause_slideshow), color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (showCompressDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var isCompressing by remember { mutableStateOf(false) }

            val originalKb = (item.size / 1024).coerceAtLeast(1)
            val originalFormatted = com.hrshd1eux.imava.core.util.FormatUtils.formatFileSize(item.size)

            AlertDialog(
                onDismissRequest = { if (!isCompressing) showCompressDialog = false },
                icon = { Icon(Icons.Rounded.Compress, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text(stringResource(R.string.viewer_compress_dialog_title), style = MaterialTheme.typography.titleLarge) },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = java.io.File(item.path).name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.viewer_original_size_fmt, originalFormatted),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.width > 0 && item.height > 0) {
                                        Text(
                                            text = "${item.width} × ${item.height}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(stringResource(R.string.viewer_target_file_size_kb), style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = targetKbInput,
                            onValueChange = { targetKbInput = it.filter { c -> c.isDigit() } },
                            label = { Text(stringResource(R.string.viewer_target_kb_label)) },
                            placeholder = { Text("100") },
                            singleLine = true,
                            enabled = !isCompressing,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(stringResource(R.string.viewer_quick_presets), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))

                        val presets = listOf(25, 50, 100, 250, 500, 1000, 2000)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { presetKb ->
                                val isSelected = targetKbInput == presetKb.toString()
                                val label = if (presetKb >= 1000) stringResource(R.string.unit_mb_fmt, presetKb / 1000) else stringResource(R.string.unit_kb_fmt, presetKb)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { targetKbInput = presetKb.toString() },
                                    label = { Text(label) },
                                    enabled = !isCompressing
                                )
                            }
                        }

                        val targetKb = targetKbInput.toLongOrNull() ?: 0L
                        if (targetKb in 1 until originalKb) {
                            val savedPercent = (((originalKb - targetKb).toDouble() / originalKb.toDouble()) * 100).toInt()
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.viewer_est_space_saved_fmt, savedPercent),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (isCompressing) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(stringResource(R.string.viewer_compressing_image), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isCompressing && (targetKbInput.toIntOrNull() ?: 0) > 0,
                        onClick = {
                            val kb = targetKbInput.toIntOrNull() ?: 15
                            isCompressing = true
                            scope.launch {
                                val resultUri = com.hrshd1eux.imava.core.util.ImageCompressor.compressToTargetKb(context, item, kb)
                                isCompressing = false
                                showCompressDialog = false
                                if (resultUri != null) {
                                    android.widget.Toast.makeText(
                                        context,
                                        context.getString(R.string.viewer_compressed_saved_fmt, kb),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                    viewModel.refreshAll()
                                } else {
                                    android.widget.Toast.makeText(
                                        context,
                                        context.getString(R.string.viewer_compress_failed_toast),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.viewer_compress_save_btn))
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isCompressing,
                        onClick = { showCompressDialog = false }
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }


        if (showSetAsDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            val activity = context.findActivity()
            AlertDialog(
                onDismissRequest = { showSetAsDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Wallpaper,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                },
                title = { Text(stringResource(R.string.viewer_set_image_as_title)) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            onClick = {
                                showSetAsDialog = false
                                showWallpaperDialog = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.Wallpaper, contentDescription = null)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(stringResource(R.string.viewer_wallpaper_option))
                            }
                        }

                        TextButton(
                            onClick = {
                                showSetAsDialog = false
                                if (activity != null) {
                                    com.hrshd1eux.imava.core.util.WallpaperUtil.setAsContactPhoto(activity, item.uri)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.Photo, contentDescription = null)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(stringResource(R.string.viewer_contact_photo_option))
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showSetAsDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        if (showWallpaperDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            val activity = context.findActivity()
            var isSettingWallpaper by remember { mutableStateOf(false) }
            var previewMode by remember { mutableIntStateOf(0) } // 0 = Lock Screen, 1 = Home Screen, 2 = Clean
            var lockHorizontalAxis by remember { mutableStateOf(false) }
            var zoomScale by remember { mutableFloatStateOf(1f) }
            var panOffset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
            var viewportSize by remember { mutableStateOf(IntSize.Zero) }
            var contentAspectRatio by remember(item.id) {
                mutableFloatStateOf(
                    if (item.width > 0 && item.height > 0) item.width.toFloat() / item.height.toFloat() else 0f
                )
            }

            val previewConfig = LocalConfiguration.current
            val previewLocale = remember(previewConfig) {
                androidx.core.os.ConfigurationCompat.getLocales(previewConfig).get(0) ?: java.util.Locale.getDefault()
            }
            val is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
            val currentTimeStr = remember(previewLocale, is24Hour) {
                val pattern = android.text.format.DateFormat.getBestDateTimePattern(
                    previewLocale,
                    if (is24Hour) "Hm" else "hm"
                )
                java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern(pattern, previewLocale))
            }
            val currentDateStr = remember(previewLocale) {
                val pattern = android.text.format.DateFormat.getBestDateTimePattern(previewLocale, "EEEEMMMMd")
                java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern(pattern, previewLocale))
            }
            val currentShortDateStr = remember(previewLocale) {
                val pattern = android.text.format.DateFormat.getBestDateTimePattern(previewLocale, "EEEMMMd")
                java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern(pattern, previewLocale))
            }

            androidx.compose.ui.window.Dialog(
                onDismissRequest = { if (!isSettingWallpaper) showWallpaperDialog = false },
                properties = androidx.compose.ui.window.DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    val displayMetrics = context.resources.displayMetrics
                    val effectiveViewport = if (viewportSize.width > 0 && viewportSize.height > 0) {
                        viewportSize
                    } else {
                        IntSize(
                            displayMetrics.widthPixels.coerceAtLeast(1),
                            displayMetrics.heightPixels.coerceAtLeast(1)
                        )
                    }

                    // Full-screen interactive wallpaper viewport with measured focal pan/zoom
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { newSize ->
                                viewportSize = newSize
                                val bounds = calculateCropPanBounds(newSize, contentAspectRatio, zoomScale)
                                panOffset = androidx.compose.ui.geometry.Offset(
                                    x = if (lockHorizontalAxis) 0f else panOffset.x.coerceIn(-bounds.x, bounds.x),
                                    y = panOffset.y.coerceIn(-bounds.y, bounds.y)
                                )
                            }
                            .pointerInput(lockHorizontalAxis, effectiveViewport, contentAspectRatio) {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    val result = calculateFocalZoomTransform(
                                        currentScale = zoomScale,
                                        currentOffset = panOffset,
                                        zoomChange = zoom,
                                        panChange = if (lockHorizontalAxis) pan.copy(x = 0f) else pan,
                                        centroid = centroid,
                                        layoutSize = effectiveViewport,
                                        minScale = 1f,
                                        maxScale = 4.5f,
                                        maxBoundsProvider = { s ->
                                            calculateCropPanBounds(effectiveViewport, contentAspectRatio, s)
                                        }
                                    )
                                    zoomScale = result.scale
                                    panOffset = androidx.compose.ui.geometry.Offset(
                                        x = if (lockHorizontalAxis) 0f else result.offsetX,
                                        y = result.offsetY
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        coil.compose.AsyncImage(
                            model = item.uri,
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            onSuccess = { success ->
                                val intrinsic = success.painter.intrinsicSize
                                if (intrinsic.width > 0f && intrinsic.height > 0f) {
                                    contentAspectRatio = intrinsic.width / intrinsic.height
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                }
                        )

                        // Real-time Authentic Screen Overlays
                        when (previewMode) {
                            0 -> {
                                // 🔒 AUTHENTIC LOCK SCREEN OVERLAY
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // Centered Clock and Date (positioned below Top Bar)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopCenter)
                                            .statusBarsPadding()
                                            .padding(top = 80.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            currentTimeStr,
                                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 72.sp),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            currentDateStr,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White.copy(alpha = 0.9f)
                                        )
                                    }

                                    // Bottom Lock Screen Shortcuts (Torch & Camera) + Swipe Pill
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.BottomCenter)
                                            .navigationBarsPadding()
                                            .padding(bottom = 210.dp, start = 24.dp, end = 24.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.45f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("🔦", fontSize = 20.sp)
                                        }

                                        // Unlock pill indicator
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .width(72.dp)
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(Color.White.copy(alpha = 0.85f))
                                        )

                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.45f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("📷", fontSize = 20.sp)
                                        }
                                    }
                                }
                            }
                            1 -> {
                                // 🏠 AUTHENTIC HOME SCREEN OVERLAY
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // Top At-a-glance widget (positioned below Top Bar)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopStart)
                                            .statusBarsPadding()
                                            .padding(top = 80.dp, start = 24.dp)
                                    ) {
                                        Text(
                                            text = "$currentShortDateStr • 24°C ☀️",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                    }

                                    // 4x3 App Grid Preview
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopCenter)
                                            .statusBarsPadding()
                                            .padding(top = 124.dp, start = 20.dp, end = 20.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        val mockApps = listOf(
                                            listOf("📞" to stringResource(R.string.viewer_mock_phone), "💬" to stringResource(R.string.viewer_mock_messages), "🌐" to "Chrome", "📷" to stringResource(R.string.viewer_mock_camera)),
                                            listOf("🖼️" to stringResource(R.string.nav_photos), "⚙️" to stringResource(R.string.nav_settings), "🎵" to stringResource(R.string.viewer_mock_music), "📁" to stringResource(R.string.viewer_mock_files)),
                                            listOf("⏰" to stringResource(R.string.viewer_mock_clock), "🗺️" to stringResource(R.string.viewer_mock_maps), "📝" to stringResource(R.string.viewer_mock_notes), "🛍️" to stringResource(R.string.viewer_mock_store))
                                        )
                                        mockApps.forEach { rowApps ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceAround
                                            ) {
                                                rowApps.forEach { (emoji, label) ->
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(46.dp)
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .background(Color.White.copy(alpha = 0.28f)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(emoji, fontSize = 22.sp)
                                                        }
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, fontSize = 10.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Bottom Dock & Search Bar (above bottom controls)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.BottomCenter)
                                            .navigationBarsPadding()
                                            .padding(bottom = 210.dp, start = 16.dp, end = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        // Persistent Google Search Pill
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(42.dp)
                                                .clip(RoundedCornerShape(21.dp))
                                                .background(Color.White.copy(alpha = 0.35f))
                                                .padding(horizontal = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("G", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(stringResource(R.string.viewer_mock_search), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                                            }
                                            Text("🎤  📷", fontSize = 14.sp)
                                        }

                                        // 4-App Dock
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(Color.Black.copy(alpha = 0.35f))
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceAround
                                        ) {
                                            listOf("📞", "💬", "🌐", "📷").forEach { iconEmoji ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.85f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(iconEmoji, fontSize = 20.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            else -> {
                                // Clean view: no overlays
                            }
                        }
                    }

                    // Top Bar with Controls and System Wallpaper Shortcut
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (!isSettingWallpaper) showWallpaperDialog = false },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close), tint = Color.White)
                        }

                        IconButton(
                            onClick = {
                                showWallpaperDialog = false
                                activity?.let {
                                    com.hrshd1eux.imava.core.util.WallpaperUtil.launchPixelOrSystemWallpaperPicker(it, item.uri)
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.viewer_wallpaper_settings_cd), tint = Color.White)
                        }
                    }

                    // Bottom Floating Studio Controls (Compact, Responsive & Guaranteed 100% Above Navigation Bar)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(start = 14.dp, end = 14.dp, bottom = 36.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF16161A).copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        tonalElevation = 8.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Axis Lock & Gestures Hint Row with Preview Mode Cycle Chip
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = lockHorizontalAxis,
                                    onClick = {
                                        lockHorizontalAxis = !lockHorizontalAxis
                                        if (lockHorizontalAxis) {
                                            panOffset = androidx.compose.ui.geometry.Offset(0f, panOffset.y)
                                        }
                                    },
                                    label = {
                                        Text(
                                            if (lockHorizontalAxis) stringResource(R.string.viewer_wallpaper_h_locked) else stringResource(R.string.viewer_wallpaper_free_pan),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = Color.White,
                                        containerColor = Color.White.copy(alpha = 0.12f),
                                        labelColor = Color.White
                                    ),
                                    modifier = Modifier.height(30.dp)
                                )

                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        previewMode = (previewMode + 1) % 3
                                    },
                                    label = {
                                        Text(
                                            when (previewMode) {
                                                0 -> stringResource(R.string.viewer_wallpaper_preview_lock)
                                                1 -> stringResource(R.string.viewer_wallpaper_preview_home)
                                                else -> stringResource(R.string.viewer_wallpaper_preview_clean)
                                            },
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color.White.copy(alpha = 0.16f),
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.height(30.dp)
                                )
                            }

                            if (isSettingWallpaper) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            } else {
                                fun applyWallpaper(which: Int, successMsgRes: Int) {
                                    isSettingWallpaper = true
                                    val bounds = calculateCropPanBounds(effectiveViewport, contentAspectRatio, zoomScale)
                                    val normPanX = if (lockHorizontalAxis || bounds.x <= 0f) 0f else (panOffset.x / bounds.x).coerceIn(-1f, 1f)
                                    val normPanY = if (bounds.y <= 0f) 0f else (panOffset.y / bounds.y).coerceIn(-1f, 1f)
                                    scope.launch {
                                        val success = com.hrshd1eux.imava.core.util.WallpaperUtil.setWallpaperCropped(
                                            context = context,
                                            uri = item.uri,
                                            zoomScale = zoomScale,
                                            panOffsetX = normPanX,
                                            panOffsetY = normPanY,
                                            viewportWidth = effectiveViewport.width.toFloat(),
                                            viewportHeight = effectiveViewport.height.toFloat(),
                                            which = which
                                        )
                                        isSettingWallpaper = false
                                        showWallpaperDialog = false
                                        if (success) {
                                            com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                            android.widget.Toast.makeText(context, context.getString(successMsgRes), android.widget.Toast.LENGTH_SHORT).show()
                                        } else {
                                            android.widget.Toast.makeText(context, context.getString(R.string.viewer_wallpaper_apply_failed), android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            applyWallpaper(
                                                com.hrshd1eux.imava.core.util.WallpaperUtil.WALLPAPER_HOME,
                                                R.string.viewer_wallpaper_home_applied
                                            )
                                        },
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            stringResource(R.string.viewer_wallpaper_home_btn),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 2,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            applyWallpaper(
                                                com.hrshd1eux.imava.core.util.WallpaperUtil.WALLPAPER_LOCK,
                                                R.string.viewer_wallpaper_lock_applied
                                            )
                                        },
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            stringResource(R.string.viewer_wallpaper_lock_btn),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 2,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }

                                    FilledTonalButton(
                                        onClick = {
                                            applyWallpaper(
                                                com.hrshd1eux.imava.core.util.WallpaperUtil.WALLPAPER_BOTH,
                                                R.string.viewer_wallpaper_both_applied
                                            )
                                        },
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            stringResource(R.string.viewer_wallpaper_both_btn),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 2,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }


        if (showVideoTrimDialog) {
            val item = mediaItems.getOrNull(pagerState.currentPage) ?: activeItem
            if (item is com.hrshd1eux.imava.data.model.MediaItem.Video) {
                VideoTrimDialog(
                    mediaItem = item,
                    onDismiss = { showVideoTrimDialog = false },
                    onSuccess = { viewModel.refreshAll() }
                )
            }
        }

        if (showMotionExportDialog && motionVideoFile != null) {
            val baseName = java.io.File(currentItem.path).nameWithoutExtension.ifEmpty { "motion_photo" }
            MotionPhotoExportDialog(
                videoFile = motionVideoFile!!,
                baseName = baseName,
                onDismiss = { showMotionExportDialog = false }
            )
        }
    }
}

/**
 * Recognizes only downward vertical drags past touch slop when unconsumed by children,
 * preventing upward or slightly-diagonal horizontal swipes from stalling [HorizontalPager].
 */
internal fun Modifier.verticalSwipeToDismiss(
    enabled: Boolean,
    dismissThresholdPx: Float,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onRelease: (velocityY: Float) -> Unit
): Modifier = if (!enabled) {
    this
} else {
    this.pointerInput(enabled, dismissThresholdPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val downPos = down.position
            val touchSlop = viewConfiguration.touchSlop
            val velocityTracker = VelocityTracker()
            var isDraggingDismiss = false

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) {
                    if (isDraggingDismiss) {
                        onRelease(velocityTracker.calculateVelocity().y)
                    }
                    break
                }
                if (pressed.size > 1) {
                    if (isDraggingDismiss) {
                        onRelease(0f)
                    }
                    break
                }

                val primary = pressed.first()
                if (isDraggingDismiss) {
                    velocityTracker.addPosition(primary.uptimeMillis, primary.position)
                    val dy = primary.positionChange().y
                    if (primary.positionChanged()) {
                        primary.consume()
                    }
                    onDragDelta(dy)
                } else {
                    if (event.changes.any { it.isConsumed }) {
                        break
                    }
                    val delta = primary.position - downPos
                    if (delta.getDistance() > touchSlop) {
                        if (delta.y > 0f && delta.y > abs(delta.x) * 1.25f) {
                            isDraggingDismiss = true
                            onDragStart()
                            velocityTracker.addPosition(down.uptimeMillis, downPos)
                            velocityTracker.addPosition(primary.uptimeMillis, primary.position)
                            primary.consume()
                            onDragDelta(delta.y)
                        } else {
                            break
                        }
                    }
                }
            }
        }
    }
}
