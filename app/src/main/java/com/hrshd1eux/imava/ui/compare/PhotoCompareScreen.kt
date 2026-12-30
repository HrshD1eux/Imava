package com.hrshd1eux.imava.ui.compare

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.HorizontalSplit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.hrshd1eux.imava.ui.common.ImavaTestTags
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.ui.viewer.calculateFitPanBounds
import com.hrshd1eux.imava.ui.viewer.calculateFocalZoomTransform

enum class CompareLayoutMode {
    VERTICAL, HORIZONTAL
}

private class ComparePaneState(initialAspectRatio: Float) {
    var scale by mutableFloatStateOf(1f)
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var paneSize by mutableStateOf(IntSize.Zero)
    var contentAspectRatio by mutableFloatStateOf(initialAspectRatio)

    fun reset() {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
    }

    fun clampOffsets() {
        val bounds = calculateFitPanBounds(paneSize, contentAspectRatio, scale)
        offsetX = offsetX.coerceIn(-bounds.x, bounds.x)
        offsetY = offsetY.coerceIn(-bounds.y, bounds.y)
    }

    fun syncFrom(other: ComparePaneState) {
        scale = other.scale
        val bounds = calculateFitPanBounds(paneSize, contentAspectRatio, scale)
        offsetX = other.offsetX.coerceIn(-bounds.x, bounds.x)
        offsetY = other.offsetY.coerceIn(-bounds.y, bounds.y)
    }
}

@Composable
fun PhotoCompareScreen(
    item1: MediaItem,
    item2: MediaItem,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isSynchronized by remember { mutableStateOf(true) }
    var layoutMode by remember { mutableStateOf(CompareLayoutMode.VERTICAL) }

    val pane1State = remember(item1.id) {
        ComparePaneState(if (item1.width > 0 && item1.height > 0) item1.width.toFloat() / item1.height.toFloat() else 0f)
    }
    val pane2State = remember(item2.id) {
        ComparePaneState(if (item2.width > 0 && item2.height > 0) item2.width.toFloat() / item2.height.toFloat() else 0f)
    }

    fun applyTransform(primary: ComparePaneState, partner: ComparePaneState, centroid: Offset, pan: Offset, zoom: Float) {
        val result = calculateFocalZoomTransform(
            currentScale = primary.scale,
            currentOffset = Offset(primary.offsetX, primary.offsetY),
            zoomChange = zoom,
            panChange = pan,
            centroid = centroid,
            layoutSize = primary.paneSize,
            minScale = 1f,
            maxScale = 10f,
            maxBoundsProvider = { s -> calculateFitPanBounds(primary.paneSize, primary.contentAspectRatio, s) }
        )
        primary.scale = result.scale
        primary.offsetX = result.offsetX
        primary.offsetY = result.offsetY
        if (isSynchronized) {
            partner.syncFrom(primary)
        }
    }

    fun applyDoubleTap(primary: ComparePaneState, partner: ComparePaneState, tapOffset: Offset) {
        if (primary.scale > 1.05f) {
            primary.reset()
        } else {
            val result = calculateFocalZoomTransform(
                currentScale = 1f,
                currentOffset = Offset.Zero,
                zoomChange = 3f,
                panChange = Offset.Zero,
                centroid = tapOffset,
                layoutSize = primary.paneSize,
                minScale = 1f,
                maxScale = 10f,
                maxBoundsProvider = { s -> calculateFitPanBounds(primary.paneSize, primary.contentAspectRatio, s) }
            )
            primary.scale = result.scale
            primary.offsetX = result.offsetX
            primary.offsetY = result.offsetY
        }
        if (isSynchronized) {
            partner.syncFrom(primary)
        }
    }

    fun resetZoom() {
        pane1State.reset()
        pane2State.reset()
    }

    BackHandler(onBack = onBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag(ImavaTestTags.OVERLAY_COMPARE)
    ) {
        val pane1Content: @Composable (Modifier) -> Unit = { paneModifier ->
            Box(modifier = paneModifier) {
                ComparePane(
                    item = item1,
                    state = pane1State,
                    onTransform = { centroid, pan, zoom -> applyTransform(pane1State, pane2State, centroid, pan, zoom) },
                    onDoubleTap = { tapOffset -> applyDoubleTap(pane1State, pane2State, tapOffset) },
                    label = stringResource(R.string.compare_photo_a)
                )
            }
        }
        val pane2Content: @Composable (Modifier) -> Unit = { paneModifier ->
            Box(modifier = paneModifier) {
                ComparePane(
                    item = item2,
                    state = pane2State,
                    onTransform = { centroid, pan, zoom -> applyTransform(pane2State, pane1State, centroid, pan, zoom) },
                    onDoubleTap = { tapOffset -> applyDoubleTap(pane2State, pane1State, tapOffset) },
                    label = stringResource(R.string.compare_photo_b)
                )
            }
        }

        if (layoutMode == CompareLayoutMode.VERTICAL) {
            Column(modifier = Modifier.fillMaxSize()) {
                pane1Content(Modifier.weight(1f).fillMaxWidth())
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color.DarkGray)
                )
                pane2Content(Modifier.weight(1f).fillMaxWidth())
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                pane1Content(Modifier.weight(1f).fillMaxHeight())
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(2.dp)
                        .background(Color.DarkGray)
                )
                pane2Content(Modifier.weight(1f).fillMaxHeight())
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = Color.White
                )
            }

            Text(
                text = stringResource(R.string.compare_title),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        layoutMode = if (layoutMode == CompareLayoutMode.VERTICAL) {
                            CompareLayoutMode.HORIZONTAL
                        } else {
                            CompareLayoutMode.VERTICAL
                        }
                    },
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                ) {
                    Icon(
                        imageVector = if (layoutMode == CompareLayoutMode.VERTICAL) Icons.Rounded.VerticalSplit else Icons.Rounded.HorizontalSplit,
                        contentDescription = stringResource(R.string.compare_toggle_split_cd),
                        tint = Color.White
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = { isSynchronized = !isSynchronized },
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                ) {
                    Icon(
                        imageVector = if (isSynchronized) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = stringResource(R.string.compare_toggle_sync_cd),
                        tint = if (isSynchronized) MaterialTheme.colorScheme.primary else Color.White
                    )
                }
            }
        }

        Surface(
            color = Color.Black.copy(alpha = 0.7f),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSynchronized) stringResource(R.string.compare_sync_active) else stringResource(R.string.compare_independent_pan),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            com.hrshd1eux.imava.core.util.DuplicateFinder.ignorePair(context, item1.id, item2.id)
                            android.widget.Toast.makeText(context, context.getString(R.string.compare_not_dup_toast), android.widget.Toast.LENGTH_SHORT).show()
                            onBack()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(stringResource(R.string.compare_not_same_btn))
                    }

                    Button(
                        onClick = { resetZoom() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.2f),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(stringResource(R.string.compare_reset_zoom_btn))
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparePane(
    item: MediaItem,
    state: ComparePaneState,
    onTransform: (centroid: Offset, panChange: Offset, zoomChange: Float) -> Unit,
    onDoubleTap: (Offset) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnTransform by rememberUpdatedState(onTransform)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { newSize ->
                state.paneSize = newSize
                state.clampOffsets()
            }
            .pointerInput(state) {
                detectTapGestures(onDoubleTap = { currentOnDoubleTap(it) })
            }
            .pointerInput(state) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    currentOnTransform(centroid, pan, zoom)
                }
            }
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(item.uri)
                .crossfade(false)
                .size(2048, 2048)
                .build(),
            contentDescription = item.path.substringAfterLast('/'),
            contentScale = ContentScale.Fit,
            onSuccess = { success ->
                val intrinsic = success.painter.intrinsicSize
                if (intrinsic.width > 0f && intrinsic.height > 0f) {
                    state.contentAspectRatio = intrinsic.width / intrinsic.height
                    state.clampOffsets()
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = state.scale,
                    scaleY = state.scale,
                    translationX = state.offsetX,
                    translationY = state.offsetY
                )
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = item.path.substringAfterLast('/'),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1
                )
            }
        }
    }
}
