package com.hrshd1eux.imava.ui.viewer

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import com.hrshd1eux.imava.core.util.HapticUtil
import com.hrshd1eux.imava.core.util.findActivity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.hrshd1eux.imava.R
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

fun formatVideoTime(ms: Long): String =
    com.hrshd1eux.imava.core.util.FormatUtils.formatDuration(ms, padMinutes = true)

/**
 * Accumulates vertical drag deltas across move events and converts whole threshold
 * crossings into discrete volume step changes (+ raise, - lower), returning `(steps, remainderPx)`.
 */
internal fun accumulateVolumeSteps(
    accumulatedDeltaPx: Float,
    dragDeltaY: Float,
    stepThresholdPx: Float
): Pair<Int, Float> {
    if (stepThresholdPx <= 0f || !dragDeltaY.isFinite()) {
        return 0 to accumulatedDeltaPx
    }
    val updated = accumulatedDeltaPx - dragDeltaY
    val steps = (updated / stepThresholdPx).toInt()
    val remainder = updated - (steps * stepThresholdPx)
    return steps to remainder
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerContainer(
    uri: Uri,
    title: String = "",
    isSelectedPage: Boolean,
    isScrollInProgress: Boolean = false,
    showChrome: Boolean,
    onTap: () -> Unit,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var exoPlayer by remember(uri) { mutableStateOf<ExoPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isLooping by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    // Pause video immediately when user swipes pager
    LaunchedEffect(isScrollInProgress) {
        if (isScrollInProgress && isPlaying) {
            exoPlayer?.pause()
        }
    }

    // Seeking State
    var isUserSeeking by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableLongStateOf(0L) }
    var pendingSeekTargetMs by remember { mutableStateOf<Long?>(null) }

    // Gesture feedback overlay state
    var gestureOverlayText by remember { mutableStateOf<String?>(null) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var isHolding2x by remember { mutableStateOf(false) }

    // Track Selector State
    var showTrackDialog by remember { mutableStateOf(false) }
    var availableTracks by remember { mutableStateOf<Tracks?>(null) }

    // Audio & Brightness Managers
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember(audioManager) { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val prefs = remember(context) { context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE) }
    val boostBrightness = remember(prefs) { prefs.getBoolean("viewer_boost_brightness", false) }
    var currentBrightness by remember {
        val window = context.findActivity()?.window
        val cur = window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(if (cur >= 0f) cur else if (boostBrightness) 1f else 0.5f)
    }

    if (!isSelectedPage) {
        coil.compose.AsyncImage(
            model = coil.request.ImageRequest.Builder(context)
                .data(uri)
                .crossfade(false)
                .error(android.R.drawable.ic_menu_report_image)
                .fallback(android.R.drawable.ic_menu_report_image)
                .build(),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = modifier
        )
        return
    }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
                exoPlayer?.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(uri, isSelectedPage) {
        val audioAttributes = androidx.media3.common.AudioAttributes.Builder()
            .setUsage(androidx.media3.common.C.USAGE_MEDIA)
            .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, true)
            .build().apply {
            val path = uri.path
            val isCachedDecrypted = path != null && (path.contains("vault_cache") || java.io.File(path).name.startsWith("decrypted_"))
            val isInternalVaultPath = if (path != null && !isCachedDecrypted) {
                val filesDir = context.filesDir
                val matchesInternal = if (filesDir != null) {
                    val canon = try { java.io.File(path).canonicalPath } catch (_: Exception) { path }
                    val vaultPrefix = try { java.io.File(filesDir, "vault").canonicalPath + java.io.File.separator } catch (_: Exception) { null }
                    val decoyPrefix = try { java.io.File(filesDir, "decoy_vault").canonicalPath + java.io.File.separator } catch (_: Exception) { null }
                    (vaultPrefix != null && canon.startsWith(vaultPrefix)) ||
                        (decoyPrefix != null && canon.startsWith(decoyPrefix))
                } else {
                    false
                }
                matchesInternal || path.contains("/files/vault/") || path.contains("/files/decoy_vault/")
            } else {
                false
            }
            val isEncryptedVaultCiphertext = path != null && !isCachedDecrypted && (isInternalVaultPath || uri.scheme == "vault")
            if (path != null && isEncryptedVaultCiphertext) {
                val file = java.io.File(path)
                if (file.exists()) {
                    try {
                        val mediaSource = androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(
                            EncryptedVaultDataSource.Factory(file)
                        ).createMediaSource(Media3Item.fromUri(uri))
                        setMediaSource(mediaSource)
                    } catch (_: Exception) {
                        setMediaItem(Media3Item.fromUri(uri))
                    }
                } else {
                    setMediaItem(Media3Item.fromUri(uri))
                }
            } else {
                setMediaItem(Media3Item.fromUri(uri))
            }
            repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            prepare()
            playWhenReady = false
        }

        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                availableTracks = tracks
            }
        }
        player.addListener(listener)
        exoPlayer = player

        val win = context.findActivity()?.window
        val prevColorMode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && win != null) {
            val original = win.colorMode
            try {
                val isHdrSupported = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                    win.windowManager.defaultDisplay.isHdr
                } else false
                if (isHdrSupported) {
                    win.colorMode = android.content.pm.ActivityInfo.COLOR_MODE_HDR
                }
            } catch (_: Exception) {}
            original
        } else {
            0
        }

        onDispose {
            context.findActivity()?.window?.let { window ->
                val lp = window.attributes
                lp.screenBrightness = if (boostBrightness) 1.0f else android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    window.colorMode = prevColorMode
                }
            }
            player.removeListener(listener)
            player.release()
            exoPlayer = null
        }
    }

    // Position sync: high frequency only when chrome overlay is visible or seeking
    LaunchedEffect(exoPlayer, showChrome, isPlaying, pendingSeekTargetMs) {
        val player = exoPlayer ?: return@LaunchedEffect
        if (!showChrome && pendingSeekTargetMs == null) {
            return@LaunchedEffect
        }
        while (isActive) {
            isPlaying = player.isPlaying
            val target = pendingSeekTargetMs
            if (!isUserSeeking) {
                if (target != null) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    if (pos >= target || abs(pos - target) < 500L) {
                        pendingSeekTargetMs = null
                        currentPosition = pos
                    } else {
                        currentPosition = target
                    }
                } else {
                    currentPosition = player.currentPosition.coerceAtLeast(0L)
                }
            }
            val dur = player.duration
            if (dur > 0L) {
                duration = dur
            }
            delay(if (isPlaying || pendingSeekTargetMs != null) 50L else 250L)
        }
    }

    LaunchedEffect(exoPlayer) {
        val player = exoPlayer ?: return@LaunchedEffect
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val dur = player.duration
                if (dur > 0L) duration = dur
            }
        }
        player.addListener(listener)
        isPlaying = player.isPlaying
        if (player.duration > 0L) duration = player.duration
        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            player.removeListener(listener)
        }
    }

    // Dismiss gesture feedback overlay after 1000ms
    LaunchedEffect(gestureOverlayText, isHolding2x) {
        if (gestureOverlayText != null && !isHolding2x) {
            delay(1000)
            if (!isHolding2x) {
                gestureOverlayText = null
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        onTap()
                    },
                    onDoubleTap = { offset ->
                        exoPlayer?.let { player ->
                            val width = size.width
                            val basePos = (pendingSeekTargetMs ?: player.currentPosition).coerceAtLeast(0L)
                            if (offset.x < width / 2) {
                                // Rewind 5 seconds
                                val newPos = (basePos - 5000L).coerceAtLeast(0L)
                                pendingSeekTargetMs = newPos
                                currentPosition = newPos
                                player.seekTo(newPos)
                                gestureOverlayText = "◀◀ -5s"
                            } else {
                                // Fast Forward 5 seconds
                                val targetMax = if (player.duration > 0) player.duration else Long.MAX_VALUE
                                val newPos = (basePos + 5000L).coerceAtMost(targetMax)
                                pendingSeekTargetMs = newPos
                                currentPosition = newPos
                                player.seekTo(newPos)
                                gestureOverlayText = "+5s ▶▶"
                            }
                        }
                    },
                    onPress = {
                        val longPressJob = scope.launch {
                            delay(400)
                            isHolding2x = true
                            exoPlayer?.setPlaybackSpeed(2.0f)
                            gestureOverlayText = context.getString(R.string.video_gesture_speed_2x)
                        }
                        try {
                            awaitRelease()
                        } finally {
                            longPressJob.cancel()
                            if (isHolding2x) {
                                isHolding2x = false
                                exoPlayer?.setPlaybackSpeed(1.0f)
                                gestureOverlayText = null
                            }
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val isLeftBrightnessZone = down.position.x < width * 0.35f
                    val isRightVolumeZone = down.position.x > width * 0.65f
                    // Leave center third vertical drags unconsumed so viewer swipe-to-dismiss stays responsive.
                    if (!isLeftBrightnessZone && !isRightVolumeZone) {
                        return@awaitEachGesture
                    }

                    val downPos = down.position
                    val touchSlop = viewConfiguration.touchSlop
                    val volumeStepPx = 28.dp.toPx()
                    var volumeAccumulatorPx = 0f
                    var isDraggingControl = false

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty() || pressed.size > 1) {
                            break
                        }
                        val primary = pressed.first()
                        if (!isDraggingControl) {
                            if (event.changes.any { it.isConsumed }) {
                                break
                            }
                            val totalDelta = primary.position - downPos
                            if (totalDelta.getDistance() > touchSlop) {
                                if (abs(totalDelta.y) > abs(totalDelta.x) * 1.25f) {
                                    isDraggingControl = true
                                    primary.consume()
                                } else {
                                    break
                                }
                            }
                        }

                        if (isDraggingControl) {
                            val dragAmount = primary.positionChange().y
                            if (primary.positionChanged()) {
                                primary.consume()
                            }
                            if (isLeftBrightnessZone) {
                                val rangePx = (size.height.toFloat() * 0.65f).coerceAtLeast(300f)
                                val delta = -dragAmount / rangePx
                                val newBrightness = (currentBrightness + delta).coerceIn(0.01f, 1f)
                                currentBrightness = newBrightness
                                context.findActivity()?.window?.let { window ->
                                    val lp = window.attributes
                                    lp.screenBrightness = newBrightness
                                    window.attributes = lp
                                }
                                gestureOverlayText = context.getString(R.string.video_gesture_brightness_fmt, (newBrightness * 100).toInt())
                            } else {
                                val (steps, remainder) = accumulateVolumeSteps(
                                    accumulatedDeltaPx = volumeAccumulatorPx,
                                    dragDeltaY = dragAmount,
                                    stepThresholdPx = volumeStepPx
                                )
                                volumeAccumulatorPx = remainder
                                if (steps > 0) {
                                    repeat(steps.coerceAtMost(maxVolume)) {
                                        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                                    }
                                } else if (steps < 0) {
                                    repeat((-steps).coerceAtMost(maxVolume)) {
                                        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                                    }
                                }
                                val updatedVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                val volPct = (updatedVol.toFloat() / maxVolume * 100).toInt()
                                gestureOverlayText = if (updatedVol == 0) context.getString(R.string.video_gesture_volume_muted) else context.getString(R.string.video_gesture_volume_fmt, volPct)
                            }
                        }
                    }
                }
            }
    ) {
        exoPlayer?.let { player ->
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                        this.resizeMode = resizeMode
                        isClickable = false
                        isFocusable = false
                        setOnTouchListener { _, _ -> false }
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    view.player = player
                    view.resizeMode = resizeMode
                },
                onRelease = { view ->
                    view.player = null
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Centered Big Play Button when paused
        if (!isPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .clickable {
                        exoPlayer?.let { player ->
                            if (player.playbackState == Player.STATE_ENDED) {
                                player.seekTo(0)
                            }
                            player.play()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.video_play_cd),
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        // Gesture feedback overlay indicator (Volume, Brightness, 5s seek, 2x speed, play/pause)
        gestureOverlayText?.let { text ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.8f), CircleShape)
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
            }
        }

        // Video Progress / Seekbar & Track Control Overlay
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 68.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                val displayPosMs = when {
                    isUserSeeking -> dragPositionMs
                    pendingSeekTargetMs != null -> pendingSeekTargetMs!!
                    else -> currentPosition
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                exoPlayer?.let { player ->
                                    if (player.isPlaying) {
                                        player.pause()
                                    } else {
                                        if (player.playbackState == Player.STATE_ENDED) {
                                            player.seekTo(0)
                                        }
                                        player.play()
                                    }
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) stringResource(R.string.video_pause_cd) else stringResource(R.string.video_play_action_cd),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Frame-by-frame stepper buttons when paused
                        if (!isPlaying) {
                            IconButton(
                                onClick = {
                                    val newPos = (displayPosMs - 33L).coerceAtLeast(0L)
                                    pendingSeekTargetMs = newPos
                                    currentPosition = newPos
                                    exoPlayer?.seekTo(newPos)
                                    HapticUtil.performClick(context)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = stringResource(R.string.video_prev_frame_cd),
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    val targetMax = if (duration > 0) duration else Long.MAX_VALUE
                                    val newPos = (displayPosMs + 33L).coerceAtMost(targetMax)
                                    pendingSeekTargetMs = newPos
                                    currentPosition = newPos
                                    exoPlayer?.seekTo(newPos)
                                    HapticUtil.performClick(context)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.video_next_frame_cd),
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Text(
                            text = formatVideoTime(displayPosMs),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val nextLoop = !isLooping
                                isLooping = nextLoop
                                exoPlayer?.repeatMode = if (nextLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                HapticUtil.performSelection(context)
                                gestureOverlayText = if (nextLoop) context.getString(R.string.video_repeat_on) else context.getString(R.string.video_repeat_off)
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isLooping) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = stringResource(R.string.video_toggle_repeat_cd),
                                tint = if (isLooping) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Surface(
                            onClick = { showSpeedDialog = true },
                            color = Color.White.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(
                                text = "${playbackSpeed}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        IconButton(
                            onClick = { showTrackDialog = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Subtitles,
                                contentDescription = stringResource(R.string.video_tracks_cd),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                val pos = displayPosMs
                                scope.launch {
                                    HapticUtil.performClick(context)
                                    val savedUri = com.hrshd1eux.imava.core.util.VideoFrameExtractor.captureFrame(
                                        context = context,
                                        videoUri = uri,
                                        positionMs = pos
                                    )
                                    if (savedUri != null) {
                                        android.widget.Toast.makeText(context, context.getString(R.string.video_frame_saved_toast), android.widget.Toast.LENGTH_SHORT).show()
                                    } else {
                                        android.widget.Toast.makeText(context, context.getString(R.string.video_frame_failed_toast), android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = stringResource(R.string.video_capture_frame_cd),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatVideoTime(duration),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }
                }

                val maxSeekMs = if (duration > 0L) duration.toFloat() else 1000f
                val sliderValueFloat = displayPosMs.toFloat().coerceIn(0f, maxSeekMs)

                Slider(
                    value = sliderValueFloat,
                    onValueChange = { pos ->
                        if (duration > 0L) {
                            isUserSeeking = true
                            dragPositionMs = pos.toLong().coerceIn(0L, duration)
                        }
                    },
                    onValueChangeFinished = {
                        if (duration > 0L) {
                            val targetMs = dragPositionMs.coerceIn(0L, duration)
                            pendingSeekTargetMs = targetMs
                            currentPosition = targetMs
                            exoPlayer?.seekTo(targetMs)
                            isUserSeeking = false
                        }
                    },
                    valueRange = 0f..maxSeekMs,
                    enabled = duration > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFFFF5722),
                        activeTrackColor = Color(0xFFFF5722),
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                )
            }
        }
    }

    // Playback Speed Selection Dialog
    if (showSpeedDialog && exoPlayer != null) {
        val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text(stringResource(R.string.video_playback_speed_title)) },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(speeds) { sp ->
                        val isSel = sp == playbackSpeed
                        Surface(
                            onClick = {
                                playbackSpeed = sp
                                exoPlayer?.setPlaybackSpeed(sp)
                                showSpeedDialog = false
                            },
                            color = if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (sp == 1.0f) stringResource(R.string.video_speed_normal) else "${sp}x",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (isSel) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSpeedDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Audio & Subtitles Selection Dialog
    if (showTrackDialog && exoPlayer != null) {
        val player = exoPlayer!!
        val tracks = availableTracks ?: player.currentTracks

        AlertDialog(
            onDismissRequest = { showTrackDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.video_audio_subtitles_title),
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                    val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }

                    if (audioGroups.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.video_audio_tracks_header),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                        items(audioGroups) { group ->
                            val trackGroup = group.mediaTrackGroup
                            for (i in 0 until group.length) {
                                val format = group.getTrackFormat(i)
                                val isSelected = group.isTrackSelected(i)
                                val trackName = format.label ?: format.language ?: stringResource(R.string.video_audio_track_fmt, i + 1)

                                Surface(
                                    onClick = {
                                        player.trackSelectionParameters = player.trackSelectionParameters
                                            .buildUpon()
                                            .setOverrideForType(
                                                TrackSelectionOverride(trackGroup, listOf(i))
                                            )
                                            .build()
                                        showTrackDialog = false
                                    },
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(text = trackName, style = MaterialTheme.typography.bodyMedium)
                                        if (isSelected) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = stringResource(R.string.video_subtitles_header),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                        )
                    }

                    item {
                        val isNoneSelected = textGroups.none { it.isSelected }
                        Surface(
                            onClick = {
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setIgnoredTextSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                    .build()
                                showTrackDialog = false
                            },
                            color = if (isNoneSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = stringResource(R.string.video_off_disabled), style = MaterialTheme.typography.bodyMedium)
                                if (isNoneSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }

                    items(textGroups) { group ->
                        val trackGroup = group.mediaTrackGroup
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            val isSelected = group.isTrackSelected(i)
                            val trackName = format.label ?: format.language ?: stringResource(R.string.video_subtitle_track_fmt, i + 1)

                            Surface(
                                onClick = {
                                    player.trackSelectionParameters = player.trackSelectionParameters
                                        .buildUpon()
                                        .setOverrideForType(
                                            TrackSelectionOverride(trackGroup, listOf(i))
                                        )
                                        .build()
                                    showTrackDialog = false
                                },
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = trackName, style = MaterialTheme.typography.bodyMedium)
                                    if (isSelected) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTrackDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}
