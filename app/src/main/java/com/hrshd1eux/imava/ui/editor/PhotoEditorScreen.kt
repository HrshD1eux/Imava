package com.hrshd1eux.imava.ui.editor

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.core.util.HapticUtil
import com.hrshd1eux.imava.core.util.PhotoEditorUtils
import com.hrshd1eux.imava.core.util.PhotoMarkupUtils
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.ui.MainViewModel
import com.hrshd1eux.imava.ui.common.ImavaTestTags
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

internal fun calculateFittedDimensions(
    maxWidth: Float,
    maxHeight: Float,
    aspectRatio: Float
): Pair<Float, Float> {
    if (maxWidth <= 0f || maxHeight <= 0f) return 0f to 0f
    val safeAspect = if (aspectRatio.isFinite() && aspectRatio > 0f) aspectRatio else 1f
    val containerAspect = maxWidth / maxHeight
    return if (safeAspect > containerAspect) {
        maxWidth to (maxWidth / safeAspect)
    } else {
        (maxHeight * safeAspect) to maxHeight
    }
}

private fun DrawScope.drawVectorStrokePreview(
    stroke: PhotoMarkupUtils.MarkupStroke,
    scaleX: Float,
    scaleY: Float
) {
    val strokeColor = Color(stroke.color)
    val scaledWidth = stroke.strokeWidth * scaleX
    when (stroke.tool) {
        PhotoMarkupUtils.MarkupTool.PEN -> {
            if (stroke.points.size < 2) return
            val path = Path().apply {
                stroke.points.forEachIndexed { index, pt ->
                    val x = pt.x * scaleX
                    val y = pt.y * scaleY
                    if (index == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                path = path,
                color = strokeColor,
                style = Stroke(width = scaledWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        PhotoMarkupUtils.MarkupTool.RECTANGLE -> {
            val p1 = stroke.startPoint ?: stroke.points.firstOrNull() ?: return
            val p2 = stroke.endPoint ?: stroke.points.lastOrNull() ?: return
            val left = minOf(p1.x, p2.x) * scaleX
            val top = minOf(p1.y, p2.y) * scaleY
            val w = abs(p2.x - p1.x) * scaleX
            val h = abs(p2.y - p1.y) * scaleY
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = CornerRadius(12f * scaleX, 12f * scaleY),
                style = Stroke(width = scaledWidth)
            )
        }
        PhotoMarkupUtils.MarkupTool.CIRCLE -> {
            val p1 = stroke.startPoint ?: stroke.points.firstOrNull() ?: return
            val p2 = stroke.endPoint ?: stroke.points.lastOrNull() ?: return
            val left = minOf(p1.x, p2.x) * scaleX
            val top = minOf(p1.y, p2.y) * scaleY
            val w = abs(p2.x - p1.x) * scaleX
            val h = abs(p2.y - p1.y) * scaleY
            drawOval(
                color = strokeColor,
                topLeft = Offset(left, top),
                size = Size(w, h),
                style = Stroke(width = scaledWidth)
            )
        }
        PhotoMarkupUtils.MarkupTool.ARROW -> {
            val p1 = stroke.startPoint ?: stroke.points.firstOrNull() ?: return
            val p2 = stroke.endPoint ?: stroke.points.lastOrNull() ?: return
            val start = Offset(p1.x * scaleX, p1.y * scaleY)
            val end = Offset(p2.x * scaleX, p2.y * scaleY)
            drawLine(
                color = strokeColor,
                start = start,
                end = end,
                strokeWidth = scaledWidth,
                cap = StrokeCap.Round
            )
            val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
            val arrowLength = (scaledWidth * 3.5f).coerceIn(24f * scaleX, 64f * scaleX)
            val arrowAngle = Math.toRadians(32.0)
            val x1 = (end.x - arrowLength * cos(angle - arrowAngle)).toFloat()
            val y1 = (end.y - arrowLength * sin(angle - arrowAngle)).toFloat()
            val x2 = (end.x - arrowLength * cos(angle + arrowAngle)).toFloat()
            val y2 = (end.y - arrowLength * sin(angle + arrowAngle)).toFloat()
            val arrowHeadPath = Path().apply {
                moveTo(end.x, end.y)
                lineTo(x1, y1)
                lineTo(x2, y2)
                close()
            }
            drawPath(path = arrowHeadPath, color = strokeColor)
        }
        PhotoMarkupUtils.MarkupTool.PIXELATE_MOSAIC -> Unit
    }
}

enum class EditorTab {
    ROTATE,
    FLIP,
    CROP,
    TUNING,
    MARKUP
}

@Composable
fun PhotoEditorScreen(
    viewModel: MainViewModel,
    mediaItem: MediaItem.Photo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var uncroppedPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var transformedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableStateOf(EditorTab.ROTATE) }
    var rotationDegrees by remember { mutableFloatStateOf(0f) }
    var flipHorizontal by remember { mutableStateOf(false) }
    var flipVertical by remember { mutableStateOf(false) }
    

    var brightnessOffset by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1.0f) }
    var saturation by remember { mutableFloatStateOf(1.0f) }
    var warmth by remember { mutableFloatStateOf(0f) }
    var selectedPreset by remember { mutableStateOf("none") }
    var activeTuneSubTab by remember { mutableStateOf("presets") }
    

    var cropAspectRatio by remember { mutableStateOf<Float?>(null) }
    var freeCropLeft by remember { mutableFloatStateOf(0f) }
    var freeCropTop by remember { mutableFloatStateOf(0f) }
    var freeCropRight by remember { mutableFloatStateOf(0f) }
    var freeCropBottom by remember { mutableFloatStateOf(0f) }
    var isCropApplied by remember { mutableStateOf(false) }


    var markupStrokes by remember { mutableStateOf(listOf<PhotoMarkupUtils.MarkupStroke>()) }
    var inProgressStrokePoints by remember { mutableStateOf(listOf<PointF>()) }
    var inProgressStartPoint by remember { mutableStateOf<PointF?>(null) }
    var inProgressEndPoint by remember { mutableStateOf<PointF?>(null) }
    var activeMarkupTool by remember { mutableStateOf(PhotoMarkupUtils.MarkupTool.PIXELATE_MOSAIC) }
    var activeMarkupColor by remember { mutableIntStateOf(android.graphics.Color.RED) }
    var activeMarkupWidth by remember { mutableFloatStateOf(24f) }

    val displayMetrics = context.resources.displayMetrics
    val previewMaxDim = maxOf(displayMetrics.widthPixels, displayMetrics.heightPixels).coerceIn(1080, 2048)

    LaunchedEffect(mediaItem) {
        withContext(Dispatchers.IO) {
            sourceBitmap = PhotoEditorUtils.decodeSubSampledBitmapFromUri(
                context,
                mediaItem.uri,
                previewMaxDim,
                previewMaxDim
            )
        }
    }

    val latestSourceBitmap by rememberUpdatedState(sourceBitmap)
    val latestUncroppedBitmap by rememberUpdatedState(uncroppedPreviewBitmap)
    val latestTransformedBitmap by rememberUpdatedState(transformedBitmap)
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            val distinct = setOfNotNull(latestSourceBitmap, latestUncroppedBitmap, latestTransformedBitmap)
            distinct.forEach { bmp ->
                try {
                    if (!bmp.isRecycled) bmp.recycle()
                } catch (_: Exception) {}
            }
        }
    }

    LaunchedEffect(
        sourceBitmap, rotationDegrees, flipHorizontal, flipVertical,
        cropAspectRatio, freeCropLeft, freeCropTop, freeCropRight, freeCropBottom,
        brightnessOffset, contrast, saturation, warmth, selectedPreset
    ) {
        val src = sourceBitmap ?: return@LaunchedEffect
        withContext(Dispatchers.Default) {
            val hasBaseTransform = abs(rotationDegrees) > 0.05f || flipHorizontal || flipVertical ||
                brightnessOffset != 0f || contrast != 1.0f || saturation != 1.0f ||
                warmth != 0f || selectedPreset != "none"
            val baseBmp = if (hasBaseTransform) {
                try {
                    PhotoEditorUtils.transformBitmap(
                        source = src,
                        rotationDegrees = rotationDegrees,
                        flipHorizontal = flipHorizontal,
                        flipVertical = flipVertical,
                        cropRect = null,
                        brightnessOffset = brightnessOffset,
                        contrast = contrast,
                        saturation = saturation,
                        warmth = warmth,
                        preset = selectedPreset
                    )
                } catch (_: OutOfMemoryError) {
                    src
                }
            } else {
                src
            }
            uncroppedPreviewBitmap = baseBmp

            val cropRect = if (cropAspectRatio != null) {
                val ratio = cropAspectRatio!!
                val srcWidth = baseBmp.width.toFloat()
                val srcHeight = baseBmp.height.toFloat()
                val srcRatio = srcWidth / srcHeight

                if (srcRatio > ratio) {
                    val cropW = srcHeight * ratio
                    val left = (srcWidth - cropW) / 2f / srcWidth
                    val right = 1f - left
                    RectF(left, 0f, right, 1f)
                } else {
                    val cropH = srcWidth / ratio
                    val top = (srcHeight - cropH) / 2f / srcHeight
                    val bottom = 1f - top
                    RectF(0f, top, 1f, bottom)
                }
            } else if (freeCropLeft > 0f || freeCropTop > 0f || freeCropRight > 0f || freeCropBottom > 0f) {
                RectF(freeCropLeft, freeCropTop, 1f - freeCropRight, 1f - freeCropBottom)
            } else {
                null
            }

            transformedBitmap = if (cropRect != null) {
                try {
                    PhotoEditorUtils.transformBitmap(
                        source = src,
                        rotationDegrees = rotationDegrees,
                        flipHorizontal = flipHorizontal,
                        flipVertical = flipVertical,
                        cropRect = cropRect,
                        brightnessOffset = brightnessOffset,
                        contrast = contrast,
                        saturation = saturation,
                        warmth = warmth,
                        preset = selectedPreset
                    )
                } catch (_: OutOfMemoryError) {
                    baseBmp
                }
            } else {
                baseBmp
            }
        }
    }

    val hasModifications = abs(rotationDegrees) > 0.05f || flipHorizontal || flipVertical ||
            brightnessOffset != 0f || contrast != 1.0f ||
            saturation != 1.0f || warmth != 0f ||
            selectedPreset != "none" ||
            freeCropLeft > 0.001f || freeCropTop > 0.001f ||
            freeCropRight > 0.001f || freeCropBottom > 0.001f ||
            cropAspectRatio != null ||
            markupStrokes.isNotEmpty()

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    var showSaveConfirmDialog by remember { mutableStateOf(false) }

    fun performSaveEditedPhoto() {
        if (isSaving) return
        isSaving = true
        scope.launch {
            val saveResult = withContext(Dispatchers.IO) {
                suspend fun buildAndSaveForMaxDim(maxDim: Int): MainViewModel.SaveEditedResult? {
                    val fullResSource = PhotoEditorUtils.decodeFullBitmapFromUri(context, mediaItem.uri, maxDimension = maxDim)
                        ?: return null
                    var transformedFullRes: Bitmap? = null
                    return try {
                        val fullResCropRect = if (cropAspectRatio != null) {
                            val ratio = cropAspectRatio!!
                            val srcWidth = fullResSource.width.toFloat()
                            val srcHeight = fullResSource.height.toFloat()
                            val srcRatio = srcWidth / srcHeight

                            if (srcRatio > ratio) {
                                val cropW = srcHeight * ratio
                                val left = (srcWidth - cropW) / 2f / srcWidth
                                val right = 1f - left
                                RectF(left, 0f, right, 1f)
                            } else {
                                val cropH = srcWidth / ratio
                                val top = (srcHeight - cropH) / 2f / srcHeight
                                val bottom = 1f - top
                                RectF(0f, top, 1f, bottom)
                            }
                        } else if (freeCropLeft > 0f || freeCropTop > 0f || freeCropRight > 0f || freeCropBottom > 0f) {
                            RectF(freeCropLeft, freeCropTop, 1f - freeCropRight, 1f - freeCropBottom)
                        } else {
                            null
                        }

                        transformedFullRes = PhotoEditorUtils.transformBitmap(
                            source = fullResSource,
                            rotationDegrees = rotationDegrees,
                            flipHorizontal = flipHorizontal,
                            flipVertical = flipVertical,
                            cropRect = fullResCropRect,
                            brightnessOffset = brightnessOffset,
                            contrast = contrast,
                            saturation = saturation,
                            warmth = warmth,
                            preset = selectedPreset
                        )
                        if (transformedFullRes !== fullResSource && !fullResSource.isRecycled) {
                            fullResSource.recycle()
                        }

                        val previewBmp = transformedBitmap ?: uncroppedPreviewBitmap ?: sourceBitmap
                        val finalFullResBitmap = if (markupStrokes.isNotEmpty() && previewBmp != null) {
                            val scaleX = transformedFullRes.width.toFloat() / previewBmp.width.toFloat()
                            val scaleY = transformedFullRes.height.toFloat() / previewBmp.height.toFloat()
                            val scaledStrokes = markupStrokes.map { stroke ->
                                stroke.copy(
                                    points = stroke.points.map { pt -> PointF(pt.x * scaleX, pt.y * scaleY) },
                                    strokeWidth = stroke.strokeWidth * scaleX,
                                    startPoint = stroke.startPoint?.let { PointF(it.x * scaleX, it.y * scaleY) },
                                    endPoint = stroke.endPoint?.let { PointF(it.x * scaleX, it.y * scaleY) }
                                )
                            }
                            PhotoMarkupUtils.renderStrokesToBitmap(transformedFullRes, scaledStrokes)
                        } else {
                            transformedFullRes
                        }

                        viewModel.saveEditedPhoto(context, mediaItem, finalFullResBitmap)
                    } finally {
                        if (!fullResSource.isRecycled && fullResSource !== transformedFullRes) {
                            try { fullResSource.recycle() } catch (_: Exception) {}
                        }
                    }
                }

                try {
                    buildAndSaveForMaxDim(4096)
                } catch (_: OutOfMemoryError) {
                    try {
                        buildAndSaveForMaxDim(2048)
                    } catch (_: OutOfMemoryError) {
                        null
                    }
                } ?: run {
                    val fallbackBmp = transformedBitmap ?: uncroppedPreviewBitmap ?: sourceBitmap
                    if (fallbackBmp != null && !fallbackBmp.isRecycled) {
                        try {
                            val finalBmp = if (markupStrokes.isNotEmpty()) {
                                PhotoMarkupUtils.renderStrokesToBitmap(fallbackBmp, markupStrokes)
                            } else {
                                fallbackBmp
                            }
                            viewModel.saveEditedPhoto(context, mediaItem, finalBmp)
                        } catch (_: Throwable) {
                            null
                        }
                    } else {
                        null
                    }
                }
            }
            isSaving = false
            if (saveResult?.success == true) {
                HapticUtil.performSuccess(context)
                val toastMsg = when {
                    saveResult.savedToVault -> context.getString(R.string.editor_saved_vault_toast)
                    !saveResult.fileName.isNullOrBlank() && !saveResult.folderDisplay.isNullOrBlank() ->
                        context.getString(
                            R.string.editor_saved_copy_in_toast,
                            saveResult.fileName,
                            saveResult.folderDisplay
                        )
                    else -> context.getString(R.string.editor_saved_vault_toast)
                }
                android.widget.Toast.makeText(context, toastMsg, android.widget.Toast.LENGTH_LONG).show()
                onDismiss()
            } else {
                HapticUtil.performError(context)
                android.widget.Toast.makeText(
                    context,
                    context.getString(R.string.editor_save_failed_toast),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    BackHandler(enabled = hasModifications && !isSaving) {
        showDiscardConfirmDialog = true
    }

    if (showSaveConfirmDialog) {
        val targetLabel = if (mediaItem.isHidden) {
            stringResource(R.string.category_vault)
        } else {
            PhotoEditorUtils.resolveEditedRelativePath(mediaItem.path)
        }
        AlertDialog(
            onDismissRequest = { showSaveConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = { Text(stringResource(R.string.editor_save_confirm_title)) },
            text = { Text(stringResource(R.string.editor_save_confirm_desc_fmt, targetLabel)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveConfirmDialog = false
                        performSaveEditedPhoto()
                    }
                ) {
                    Text(stringResource(R.string.editor_save_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showDiscardConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = { Text(stringResource(R.string.editor_unsaved_title)) },
            text = { Text(stringResource(R.string.editor_unsaved_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardConfirmDialog = false
                        performSaveEditedPhoto()
                    }
                ) {
                    Text(stringResource(R.string.editor_save_changes))
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            showDiscardConfirmDialog = false
                            onDismiss()
                        }
                    ) {
                        Text(stringResource(R.string.editor_discard), color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(onClick = { showDiscardConfirmDialog = false }) {
                        Text(stringResource(R.string.editor_keep_editing))
                    }
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag(ImavaTestTags.OVERLAY_EDITOR)
            .background(Color.Black)
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (hasModifications) {
                        showDiscardConfirmDialog = true
                    } else {
                        onDismiss()
                    }
                },
                enabled = !isSaving
            ) {
                Icon(imageVector = Icons.Rounded.Close, contentDescription = stringResource(R.string.action_cancel), tint = Color.White)
            }

            Text(
                text = stringResource(R.string.editor_title),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )

            if (isSaving) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                IconButton(
                    onClick = { showSaveConfirmDialog = true },
                    enabled = hasModifications
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.editor_save_changes),
                        tint = if (hasModifications) MaterialTheme.colorScheme.primary else Color.Gray
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val previewBitmap = if (selectedTab == EditorTab.CROP && !isCropApplied) {
                uncroppedPreviewBitmap ?: transformedBitmap ?: sourceBitmap
            } else {
                transformedBitmap ?: uncroppedPreviewBitmap ?: sourceBitmap
            }

            if (previewBitmap != null) {
                val bitmapAspect = previewBitmap.width.toFloat() / previewBitmap.height.toFloat().coerceAtLeast(1f)
                val mosaicStrokes = remember(markupStrokes) {
                    markupStrokes.filter { it.tool == PhotoMarkupUtils.MarkupTool.PIXELATE_MOSAIC }
                }
                val vectorStrokes = remember(markupStrokes) {
                    markupStrokes.filter { it.tool != PhotoMarkupUtils.MarkupTool.PIXELATE_MOSAIC }
                }
                var mosaicPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }

                LaunchedEffect(previewBitmap, mosaicStrokes) {
                    mosaicPreviewBitmap = if (mosaicStrokes.isNotEmpty()) {
                        withContext(Dispatchers.Default) {
                            PhotoMarkupUtils.renderStrokesToBitmap(previewBitmap, mosaicStrokes)
                        }
                    } else {
                        null
                    }
                }

                val displayBitmap = mosaicPreviewBitmap ?: previewBitmap

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val (fittedW, fittedH) = calculateFittedDimensions(
                        maxWidth = maxWidth.value,
                        maxHeight = maxHeight.value,
                        aspectRatio = bitmapAspect
                    )

                    Box(
                        modifier = Modifier.size(width = fittedW.dp, height = fittedH.dp)
                    ) {
                        Image(
                            bitmap = displayBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.editor_preview_cd),
                            modifier = Modifier.fillMaxSize()
                        )

                        if (selectedTab == EditorTab.CROP && !isCropApplied) {
                            CropGridOverlay(
                                left = freeCropLeft,
                                top = freeCropTop,
                                right = freeCropRight,
                                bottom = freeCropBottom,
                                modifier = Modifier.fillMaxSize(),
                                onCropChange = { l, t, r, b ->
                                    freeCropLeft = l
                                    freeCropTop = t
                                    freeCropRight = r
                                    freeCropBottom = b
                                }
                            )
                        }

                        val markupInputModifier = if (selectedTab == EditorTab.MARKUP) {
                            Modifier.pointerInput(previewBitmap, activeMarkupTool, activeMarkupColor, activeMarkupWidth) {
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        val bmpW = previewBitmap.width.toFloat()
                                        val bmpH = previewBitmap.height.toFloat()
                                        val normX = ((startOffset.x / size.width.coerceAtLeast(1)) * bmpW).coerceIn(0f, bmpW)
                                        val normY = ((startOffset.y / size.height.coerceAtLeast(1)) * bmpH).coerceIn(0f, bmpH)
                                        val pt = PointF(normX, normY)
                                        inProgressStartPoint = pt
                                        inProgressEndPoint = pt
                                        inProgressStrokePoints = listOf(pt)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val bmpW = previewBitmap.width.toFloat()
                                        val bmpH = previewBitmap.height.toFloat()
                                        val normX = ((change.position.x / size.width.coerceAtLeast(1)) * bmpW).coerceIn(0f, bmpW)
                                        val normY = ((change.position.y / size.height.coerceAtLeast(1)) * bmpH).coerceIn(0f, bmpH)
                                        val pt = PointF(normX, normY)
                                        inProgressEndPoint = pt
                                        inProgressStrokePoints = inProgressStrokePoints + pt
                                    },
                                    onDragEnd = {
                                        if (inProgressStrokePoints.isNotEmpty()) {
                                            val newStroke = PhotoMarkupUtils.MarkupStroke(
                                                tool = activeMarkupTool,
                                                points = inProgressStrokePoints,
                                                color = activeMarkupColor,
                                                strokeWidth = activeMarkupWidth,
                                                startPoint = inProgressStartPoint,
                                                endPoint = inProgressEndPoint
                                            )
                                            markupStrokes = markupStrokes + newStroke
                                            inProgressStrokePoints = emptyList()
                                            inProgressStartPoint = null
                                            inProgressEndPoint = null
                                        }
                                    },
                                    onDragCancel = {
                                        inProgressStrokePoints = emptyList()
                                        inProgressStartPoint = null
                                        inProgressEndPoint = null
                                    }
                                )
                            }
                        } else {
                            Modifier
                        }

                        if (vectorStrokes.isNotEmpty() || selectedTab == EditorTab.MARKUP) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(markupInputModifier)
                            ) {
                                val scaleX = size.width / previewBitmap.width.toFloat().coerceAtLeast(1f)
                                val scaleY = size.height / previewBitmap.height.toFloat().coerceAtLeast(1f)

                                for (stroke in vectorStrokes) {
                                    drawVectorStrokePreview(stroke, scaleX, scaleY)
                                }

                                if (inProgressStrokePoints.size > 1) {
                                    if (activeMarkupTool == PhotoMarkupUtils.MarkupTool.PIXELATE_MOSAIC) {
                                        val path = Path().apply {
                                            inProgressStrokePoints.forEachIndexed { idx, pt ->
                                                val x = pt.x * scaleX
                                                val y = pt.y * scaleY
                                                if (idx == 0) moveTo(x, y) else lineTo(x, y)
                                            }
                                        }
                                        drawPath(
                                            path = path,
                                            color = Color.Black.copy(alpha = 0.5f),
                                            style = Stroke(width = activeMarkupWidth * scaleX, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                        )
                                    } else {
                                        drawVectorStrokePreview(
                                            stroke = PhotoMarkupUtils.MarkupStroke(
                                                tool = activeMarkupTool,
                                                points = inProgressStrokePoints,
                                                color = activeMarkupColor,
                                                strokeWidth = activeMarkupWidth,
                                                startPoint = inProgressStartPoint,
                                                endPoint = inProgressEndPoint
                                            ),
                                            scaleX = scaleX,
                                            scaleY = scaleY
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                CircularProgressIndicator(color = Color.White)
            }
        }


        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.95f))
                .navigationBarsPadding()
        ) {

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                when (selectedTab) {
                    EditorTab.ROTATE -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    rotationDegrees = ((rotationDegrees + 90f) % 360f)
                                    com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                },
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.RotateRight,
                                    contentDescription = stringResource(R.string.editor_rotate_90),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                val degLabel = when (rotationDegrees.toInt()) {
                                    90 -> "90°"
                                    180 -> "180°"
                                    270 -> "270°"
                                    else -> "0°"
                                }
                                Text(
                                    text = if (rotationDegrees != 0f) stringResource(R.string.editor_rotate_90_deg_fmt, degLabel) else stringResource(R.string.editor_rotate_90),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    EditorTab.FLIP -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = flipHorizontal,
                                onClick = { flipHorizontal = !flipHorizontal },
                                label = { Text(stringResource(R.string.editor_flip_horizontal)) }
                            )
                            FilterChip(
                                selected = flipVertical,
                                onClick = { flipVertical = !flipVertical },
                                label = { Text(stringResource(R.string.editor_flip_vertical)) }
                            )
                        }
                    }
                    EditorTab.CROP -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                            ) {
                                Text(stringResource(R.string.editor_crop_hint), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                                if (freeCropLeft > 0.001f || freeCropTop > 0.001f || freeCropRight > 0.001f || freeCropBottom > 0.001f || cropAspectRatio != null) {
                                    TextButton(
                                        onClick = {
                                            freeCropLeft = 0f
                                            freeCropTop = 0f
                                            freeCropRight = 0f
                                            freeCropBottom = 0f
                                            cropAspectRatio = null
                                            isCropApplied = false
                                        }
                                    ) {
                                        Text(stringResource(R.string.action_reset), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = cropAspectRatio == null,
                                    onClick = {
                                        cropAspectRatio = null
                                        isCropApplied = false
                                    },
                                    label = { Text(stringResource(R.string.editor_freeform)) }
                                )
                                FilterChip(
                                    selected = cropAspectRatio == 1.0f,
                                    onClick = {
                                        cropAspectRatio = 1.0f
                                        isCropApplied = true
                                    },
                                    label = { Text("1:1") }
                                )
                                FilterChip(
                                    selected = cropAspectRatio == 1.3333f,
                                    onClick = {
                                        cropAspectRatio = 1.3333f
                                        isCropApplied = true
                                    },
                                    label = { Text("4:3") }
                                )
                                FilterChip(
                                    selected = cropAspectRatio == 1.7777f,
                                    onClick = {
                                        cropAspectRatio = 1.7777f
                                        isCropApplied = true
                                    },
                                    label = { Text("16:9") }
                                )
                            }
                        }
                    }
                    EditorTab.TUNING -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    FilterChip(
                                        selected = activeTuneSubTab == "presets",
                                        onClick = { activeTuneSubTab = "presets" },
                                        label = { Text(stringResource(R.string.editor_subtab_presets)) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = activeTuneSubTab == "brightness",
                                        onClick = { activeTuneSubTab = "brightness" },
                                        label = { Text(stringResource(R.string.editor_subtab_brightness)) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = activeTuneSubTab == "contrast",
                                        onClick = { activeTuneSubTab = "contrast" },
                                        label = { Text(stringResource(R.string.editor_subtab_contrast)) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = activeTuneSubTab == "saturation",
                                        onClick = { activeTuneSubTab = "saturation" },
                                        label = { Text(stringResource(R.string.editor_subtab_saturation)) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = activeTuneSubTab == "warmth",
                                        onClick = { activeTuneSubTab = "warmth" },
                                        label = { Text(stringResource(R.string.editor_subtab_warmth)) }
                                    )
                                }
                            }

                            when (activeTuneSubTab) {
                                "presets" -> {
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val presets = listOf(
                                            "none" to R.string.editor_preset_original,
                                            "bw" to R.string.editor_preset_bw,
                                            "sunset" to R.string.editor_preset_sunset,
                                            "cool" to R.string.editor_preset_cool,
                                            "sepia" to R.string.editor_preset_sepia,
                                            "vivid" to R.string.editor_preset_vivid
                                        )
                                        items(presets) { (key, labelRes) ->
                                            FilterChip(
                                                selected = selectedPreset == key,
                                                onClick = { selectedPreset = key },
                                                label = { Text(stringResource(labelRes)) }
                                            )
                                        }
                                    }
                                }
                                "brightness" -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Slider(
                                            value = brightnessOffset,
                                            onValueChange = { brightnessOffset = it },
                                            valueRange = -100f..100f,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(text = "${brightnessOffset.toInt()}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                "contrast" -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Slider(
                                            value = contrast,
                                            onValueChange = { contrast = it },
                                            valueRange = 0.5f..2.0f,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(text = String.format(Locale.getDefault(), "%.1fx", contrast), color = Color.White, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                "saturation" -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Slider(
                                            value = saturation,
                                            onValueChange = { saturation = it },
                                            valueRange = 0.0f..2.0f,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(text = String.format(Locale.getDefault(), "%.1fx", saturation), color = Color.White, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                "warmth" -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Slider(
                                            value = warmth,
                                            onValueChange = { warmth = it },
                                            valueRange = -50f..50f,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(text = "${warmth.toInt()}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    EditorTab.MARKUP -> {
                        Column(modifier = Modifier.fillMaxWidth()) {

                            LazyRow(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                item {
                                    FilterChip(
                                        selected = activeMarkupTool == PhotoMarkupUtils.MarkupTool.PIXELATE_MOSAIC,
                                        onClick = {
                                            activeMarkupTool = PhotoMarkupUtils.MarkupTool.PIXELATE_MOSAIC
                                        },
                                        label = { Text(stringResource(R.string.editor_markup_mosaic)) }
                                     )
                                }
                                item {
                                    FilterChip(
                                        selected = activeMarkupTool == PhotoMarkupUtils.MarkupTool.PEN,
                                        onClick = {
                                            activeMarkupTool = PhotoMarkupUtils.MarkupTool.PEN
                                        },
                                        label = { Text(stringResource(R.string.editor_markup_pen)) }
                                     )
                                }
                                item {
                                    FilterChip(
                                        selected = activeMarkupTool == PhotoMarkupUtils.MarkupTool.ARROW,
                                        onClick = {
                                            activeMarkupTool = PhotoMarkupUtils.MarkupTool.ARROW
                                        },
                                        label = { Text(stringResource(R.string.editor_markup_arrow)) }
                                     )
                                }
                                item {
                                    FilterChip(
                                        selected = activeMarkupTool == PhotoMarkupUtils.MarkupTool.RECTANGLE,
                                        onClick = {
                                            activeMarkupTool = PhotoMarkupUtils.MarkupTool.RECTANGLE
                                        },
                                        label = { Text(stringResource(R.string.editor_markup_box)) }
                                     )
                                }
                                item {
                                    FilterChip(
                                        selected = activeMarkupTool == PhotoMarkupUtils.MarkupTool.CIRCLE,
                                        onClick = {
                                            activeMarkupTool = PhotoMarkupUtils.MarkupTool.CIRCLE
                                        },
                                        label = { Text(stringResource(R.string.editor_markup_oval)) }
                                     )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.editor_markup_width_fmt, activeMarkupWidth.toInt()),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                                Slider(
                                    value = activeMarkupWidth,
                                    onValueChange = { activeMarkupWidth = it },
                                    valueRange = 4f..64f,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size((activeMarkupWidth / 3f).coerceIn(4f, 22f).dp)
                                            .clip(CircleShape)
                                            .background(Color(activeMarkupColor))
                                    )
                                }
                            }


                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        android.graphics.Color.RED,
                                        android.graphics.Color.YELLOW,
                                        android.graphics.Color.GREEN,
                                        android.graphics.Color.BLUE,
                                        android.graphics.Color.WHITE,
                                        android.graphics.Color.BLACK
                                    ).forEach { colorInt ->
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(colorInt),
                                            border = if (activeMarkupColor == colorInt) androidx.compose.foundation.BorderStroke(2.dp, Color.White) else null,
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clickable {
                                                    activeMarkupColor = colorInt
                                                }
                                        ) {}
                                    }
                                }


                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        enabled = markupStrokes.isNotEmpty(),
                                        onClick = {
                                            if (markupStrokes.isNotEmpty()) {
                                                markupStrokes = markupStrokes.dropLast(1)
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                                            contentDescription = stringResource(R.string.editor_undo_cd),
                                            tint = if (markupStrokes.isNotEmpty()) Color.White else Color.Gray
                                        )
                                    }
                                    IconButton(
                                        enabled = markupStrokes.isNotEmpty(),
                                        onClick = {
                                            markupStrokes = emptyList()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = stringResource(R.string.editor_clear_all_cd),
                                            tint = if (markupStrokes.isNotEmpty()) MaterialTheme.colorScheme.error else Color.Gray
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }


            NavigationBar(
                containerColor = Color.Black,
                contentColor = Color.White
            ) {
                NavigationBarItem(
                    selected = selectedTab == EditorTab.ROTATE,
                    onClick = { selectedTab = EditorTab.ROTATE },
                    icon = { Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = stringResource(R.string.editor_tab_rotate)) },
                    label = { Text(stringResource(R.string.editor_tab_rotate)) }
                )
                NavigationBarItem(
                    selected = selectedTab == EditorTab.FLIP,
                    onClick = { selectedTab = EditorTab.FLIP },
                    icon = { Icon(Icons.Rounded.Flip, contentDescription = stringResource(R.string.editor_tab_flip)) },
                    label = { Text(stringResource(R.string.editor_tab_flip)) }
                )
                NavigationBarItem(
                    selected = selectedTab == EditorTab.CROP,
                    onClick = {
                        selectedTab = EditorTab.CROP
                        isCropApplied = false
                    },
                    icon = { Icon(Icons.Rounded.Crop, contentDescription = stringResource(R.string.editor_tab_crop)) },
                    label = { Text(stringResource(R.string.editor_tab_crop)) }
                )
                NavigationBarItem(
                    selected = selectedTab == EditorTab.TUNING,
                    onClick = { selectedTab = EditorTab.TUNING },
                    icon = { Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.editor_tab_tune_cd)) },
                    label = { Text(stringResource(R.string.editor_tab_tuning)) }
                )
                NavigationBarItem(
                    selected = selectedTab == EditorTab.MARKUP,
                    onClick = { selectedTab = EditorTab.MARKUP },
                    icon = { Icon(Icons.Rounded.Brush, contentDescription = stringResource(R.string.editor_tab_markup)) },
                    label = { Text(stringResource(R.string.editor_tab_markup)) }
                )
            }
        }
    }
}

private enum class CropHandle {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    RIGHT,
    TOP,
    BOTTOM,
    CENTER
}

@Composable
fun CropGridOverlay(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    modifier: Modifier = Modifier,
    onCropChange: (left: Float, top: Float, right: Float, bottom: Float) -> Unit
) {
    val currentOnCropChange by rememberUpdatedState(onCropChange)

    var activeHandle by remember { mutableStateOf(CropHandle.NONE) }
    var dragLeft by remember { mutableFloatStateOf(left) }
    var dragTop by remember { mutableFloatStateOf(top) }
    var dragRight by remember { mutableFloatStateOf(right) }
    var dragBottom by remember { mutableFloatStateOf(bottom) }

    LaunchedEffect(left, top, right, bottom) {
        if (activeHandle == CropHandle.NONE) {
            dragLeft = left
            dragTop = top
            dragRight = right
            dragBottom = bottom
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val width = size.width.toFloat()
                        val height = size.height.toFloat()
                        val touchX = startOffset.x
                        val touchY = startOffset.y

                        val curLeftPx = dragLeft * width
                        val curTopPx = dragTop * height
                        val curRightPx = (1f - dragRight) * width
                        val curBottomPx = (1f - dragBottom) * height

                        val cornerHitboxPx = 48.dp.toPx()
                        val edgeHitboxPx = 36.dp.toPx()

                        fun dist(x1: Float, y1: Float, x2: Float, y2: Float) =
                            kotlin.math.hypot(x1 - x2, y1 - y2)

                        activeHandle = when {
                            dist(touchX, touchY, curLeftPx, curTopPx) < cornerHitboxPx -> CropHandle.TOP_LEFT
                            dist(touchX, touchY, curRightPx, curTopPx) < cornerHitboxPx -> CropHandle.TOP_RIGHT
                            dist(touchX, touchY, curLeftPx, curBottomPx) < cornerHitboxPx -> CropHandle.BOTTOM_LEFT
                            dist(touchX, touchY, curRightPx, curBottomPx) < cornerHitboxPx -> CropHandle.BOTTOM_RIGHT
                            abs(touchX - curLeftPx) < edgeHitboxPx && touchY in curTopPx..curBottomPx -> CropHandle.LEFT
                            abs(touchX - curRightPx) < edgeHitboxPx && touchY in curTopPx..curBottomPx -> CropHandle.RIGHT
                            abs(touchY - curTopPx) < edgeHitboxPx && touchX in curLeftPx..curRightPx -> CropHandle.TOP
                            abs(touchY - curBottomPx) < edgeHitboxPx && touchX in curLeftPx..curRightPx -> CropHandle.BOTTOM
                            touchX in curLeftPx..curRightPx && touchY in curTopPx..curBottomPx -> CropHandle.CENTER
                            else -> CropHandle.NONE
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val width = size.width.toFloat()
                        val height = size.height.toFloat()
                        if (width <= 0f || height <= 0f || activeHandle == CropHandle.NONE) return@detectDragGestures

                        val dx = dragAmount.x / width
                        val dy = dragAmount.y / height
                        val minSize = 0.08f

                        when (activeHandle) {
                            CropHandle.TOP_LEFT -> {
                                dragLeft = (dragLeft + dx).coerceIn(0f, (1f - dragRight) - minSize)
                                dragTop = (dragTop + dy).coerceIn(0f, (1f - dragBottom) - minSize)
                            }
                            CropHandle.TOP_RIGHT -> {
                                val nR = ((1f - dragRight) + dx).coerceIn(dragLeft + minSize, 1f)
                                dragRight = 1f - nR
                                dragTop = (dragTop + dy).coerceIn(0f, (1f - dragBottom) - minSize)
                            }
                            CropHandle.BOTTOM_LEFT -> {
                                dragLeft = (dragLeft + dx).coerceIn(0f, (1f - dragRight) - minSize)
                                val nB = ((1f - dragBottom) + dy).coerceIn(dragTop + minSize, 1f)
                                dragBottom = 1f - nB
                            }
                            CropHandle.BOTTOM_RIGHT -> {
                                val nR = ((1f - dragRight) + dx).coerceIn(dragLeft + minSize, 1f)
                                val nB = ((1f - dragBottom) + dy).coerceIn(dragTop + minSize, 1f)
                                dragRight = 1f - nR
                                dragBottom = 1f - nB
                            }
                            CropHandle.LEFT -> {
                                dragLeft = (dragLeft + dx).coerceIn(0f, (1f - dragRight) - minSize)
                            }
                            CropHandle.RIGHT -> {
                                val nR = ((1f - dragRight) + dx).coerceIn(dragLeft + minSize, 1f)
                                dragRight = 1f - nR
                            }
                            CropHandle.TOP -> {
                                dragTop = (dragTop + dy).coerceIn(0f, (1f - dragBottom) - minSize)
                            }
                            CropHandle.BOTTOM -> {
                                val nB = ((1f - dragBottom) + dy).coerceIn(dragTop + minSize, 1f)
                                dragBottom = 1f - nB
                            }
                            CropHandle.CENTER -> {
                                val cropW = (1f - dragRight) - dragLeft
                                val cropH = (1f - dragBottom) - dragTop
                                val shiftedLeft = (dragLeft + dx).coerceIn(0f, 1f - cropW)
                                val shiftedTop = (dragTop + dy).coerceIn(0f, 1f - cropH)
                                dragLeft = shiftedLeft
                                dragTop = shiftedTop
                                dragRight = 1f - (shiftedLeft + cropW)
                                dragBottom = 1f - (shiftedTop + cropH)
                            }
                            CropHandle.NONE -> {}
                        }

                        currentOnCropChange(dragLeft, dragTop, dragRight, dragBottom)
                    },
                    onDragEnd = { activeHandle = CropHandle.NONE },
                    onDragCancel = { activeHandle = CropHandle.NONE }
                )
            }
    ) {
        val width = size.width
        val height = size.height
        val curLeftPx = dragLeft * width
        val curTopPx = dragTop * height
        val curRightPx = (1f - dragRight) * width
        val curBottomPx = (1f - dragBottom) * height
        val cropWidth = (curRightPx - curLeftPx).coerceAtLeast(1f)
        val cropHeight = (curBottomPx - curTopPx).coerceAtLeast(1f)

        val dimColor = Color.Black.copy(alpha = 0.65f)

        drawRect(dimColor, topLeft = Offset(0f, 0f), size = Size(width, curTopPx))
        drawRect(dimColor, topLeft = Offset(0f, curBottomPx), size = Size(width, height - curBottomPx))
        drawRect(dimColor, topLeft = Offset(0f, curTopPx), size = Size(curLeftPx, cropHeight))
        drawRect(dimColor, topLeft = Offset(curRightPx, curTopPx), size = Size(width - curRightPx, cropHeight))

        drawRect(
            color = Color.White.copy(alpha = 0.85f),
            topLeft = Offset(curLeftPx, curTopPx),
            size = Size(cropWidth, cropHeight),
            style = Stroke(width = 1.5.dp.toPx())
        )

        val oneThirdW = cropWidth / 3f
        val twoThirdsW = cropWidth * 2f / 3f
        val oneThirdH = cropHeight / 3f
        val twoThirdsH = cropHeight * 2f / 3f
        val gridColor = Color.White.copy(alpha = 0.35f)
        val gridStroke = 1.dp.toPx()

        drawLine(gridColor, Offset(curLeftPx + oneThirdW, curTopPx), Offset(curLeftPx + oneThirdW, curBottomPx), strokeWidth = gridStroke)
        drawLine(gridColor, Offset(curLeftPx + twoThirdsW, curTopPx), Offset(curLeftPx + twoThirdsW, curBottomPx), strokeWidth = gridStroke)
        drawLine(gridColor, Offset(curLeftPx, curTopPx + oneThirdH), Offset(curRightPx, curTopPx + oneThirdH), strokeWidth = gridStroke)
        drawLine(gridColor, Offset(curLeftPx, curTopPx + twoThirdsH), Offset(curRightPx, curTopPx + twoThirdsH), strokeWidth = gridStroke)

        val bracketLen = 24.dp.toPx().coerceAtMost(cropWidth / 3f).coerceAtMost(cropHeight / 3f)
        val bracketThickness = 4.dp.toPx()
        val bracketColor = Color.White
        val shadowColor = Color.Black.copy(alpha = 0.4f)
        val shadowOffset = 1.dp.toPx()

        fun drawBracketWithShadow(p1: Offset, p2: Offset, p3: Offset) {
            drawLine(shadowColor, p1 + Offset(shadowOffset, shadowOffset), p2 + Offset(shadowOffset, shadowOffset), strokeWidth = bracketThickness)
            drawLine(shadowColor, p2 + Offset(shadowOffset, shadowOffset), p3 + Offset(shadowOffset, shadowOffset), strokeWidth = bracketThickness)
            drawLine(bracketColor, p1, p2, strokeWidth = bracketThickness)
            drawLine(bracketColor, p2, p3, strokeWidth = bracketThickness)
        }

        drawBracketWithShadow(
            Offset(curLeftPx + bracketLen, curTopPx),
            Offset(curLeftPx, curTopPx),
            Offset(curLeftPx, curTopPx + bracketLen)
        )

        drawBracketWithShadow(
            Offset(curRightPx - bracketLen, curTopPx),
            Offset(curRightPx, curTopPx),
            Offset(curRightPx, curTopPx + bracketLen)
        )

        drawBracketWithShadow(
            Offset(curLeftPx, curBottomPx - bracketLen),
            Offset(curLeftPx, curBottomPx),
            Offset(curLeftPx + bracketLen, curBottomPx)
        )

        drawBracketWithShadow(
            Offset(curRightPx - bracketLen, curBottomPx),
            Offset(curRightPx, curBottomPx),
            Offset(curRightPx, curBottomPx - bracketLen)
        )

        val edgeLen = 18.dp.toPx().coerceAtMost(cropWidth / 4f)
        val edgeThickness = 3.dp.toPx()

        drawLine(bracketColor, Offset(curLeftPx + cropWidth / 2f - edgeLen / 2f, curTopPx), Offset(curLeftPx + cropWidth / 2f + edgeLen / 2f, curTopPx), strokeWidth = edgeThickness)
        drawLine(bracketColor, Offset(curLeftPx + cropWidth / 2f - edgeLen / 2f, curBottomPx), Offset(curLeftPx + cropWidth / 2f + edgeLen / 2f, curBottomPx), strokeWidth = edgeThickness)
        drawLine(bracketColor, Offset(curLeftPx, curTopPx + cropHeight / 2f - edgeLen / 2f), Offset(curLeftPx, curTopPx + cropHeight / 2f + edgeLen / 2f), strokeWidth = edgeThickness)
        drawLine(bracketColor, Offset(curRightPx, curTopPx + cropHeight / 2f - edgeLen / 2f), Offset(curRightPx, curTopPx + cropHeight / 2f + edgeLen / 2f), strokeWidth = edgeThickness)
    }
}
