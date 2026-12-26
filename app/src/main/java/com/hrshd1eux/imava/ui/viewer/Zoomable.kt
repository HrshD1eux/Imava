package com.hrshd1eux.imava.ui.viewer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

data class ZoomTransform(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float
)

/**
 * Computes maximum symmetric pan offsets `(maxX, maxY)` for a [ContentScale.Fit] child
 * rendered inside [layoutSize], preventing panning into empty letterbox margins.
 */
fun calculateFitPanBounds(
    layoutSize: IntSize,
    contentAspectRatio: Float,
    scale: Float
): Offset {
    if (layoutSize.width <= 0 || layoutSize.height <= 0 || scale <= 1f) {
        return Offset.Zero
    }
    val viewW = layoutSize.width.toFloat()
    val viewH = layoutSize.height.toFloat()
    val viewAspect = viewW / viewH

    val (baseW, baseH) = if (contentAspectRatio > 0f && contentAspectRatio.isFinite()) {
        if (contentAspectRatio > viewAspect) {
            viewW to (viewW / contentAspectRatio)
        } else {
            (viewH * contentAspectRatio) to viewH
        }
    } else {
        viewW to viewH
    }

    val maxX = ((baseW * scale - viewW) / 2f).coerceAtLeast(0f)
    val maxY = ((baseH * scale - viewH) / 2f).coerceAtLeast(0f)
    return Offset(maxX, maxY)
}

/**
 * Computes maximum symmetric pan offsets `(maxX, maxY)` for a [ContentScale.Crop] child
 * rendered inside [layoutSize], matching cropped wallpaper overflow along the longer axis.
 */
fun calculateCropPanBounds(
    layoutSize: IntSize,
    contentAspectRatio: Float,
    scale: Float
): Offset {
    if (layoutSize.width <= 0 || layoutSize.height <= 0) {
        return Offset.Zero
    }
    val effectiveScale = scale.coerceAtLeast(1f)
    val viewW = layoutSize.width.toFloat()
    val viewH = layoutSize.height.toFloat()
    val viewAspect = viewW / viewH

    val (baseW, baseH) = if (contentAspectRatio > 0f && contentAspectRatio.isFinite()) {
        if (contentAspectRatio > viewAspect) {
            (viewH * contentAspectRatio) to viewH
        } else {
            viewW to (viewW / contentAspectRatio)
        }
    } else {
        viewW to viewH
    }

    val maxX = ((baseW * effectiveScale - viewW) / 2f).coerceAtLeast(0f)
    val maxY = ((baseH * effectiveScale - viewH) / 2f).coerceAtLeast(0f)
    return Offset(maxX, maxY)
}

/**
 * Applies focal-point pinch scaling around [centroid] combined with [panChange] and
 * clamps resulting translations to the bounds returned by [maxBoundsProvider].
 */
fun calculateFocalZoomTransform(
    currentScale: Float,
    currentOffset: Offset,
    zoomChange: Float,
    panChange: Offset,
    centroid: Offset,
    layoutSize: IntSize,
    minScale: Float,
    maxScale: Float,
    maxBoundsProvider: (Float) -> Offset
): ZoomTransform {
    val safeZoom = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
    val targetScale = (currentScale * safeZoom).coerceIn(minScale, maxScale)
    val scaleRatio = if (currentScale > 0f) targetScale / currentScale else 1f

    val hasValidLayoutAndCentroid =
        layoutSize.width > 0 &&
            layoutSize.height > 0 &&
            centroid != Offset.Unspecified &&
            centroid.x.isFinite() &&
            centroid.y.isFinite()

    val rawX: Float
    val rawY: Float
    if (hasValidLayoutAndCentroid) {
        val focalFromCenterX = centroid.x - layoutSize.width / 2f
        val focalFromCenterY = centroid.y - layoutSize.height / 2f
        rawX = currentOffset.x * scaleRatio + focalFromCenterX * (1f - scaleRatio) + panChange.x
        rawY = currentOffset.y * scaleRatio + focalFromCenterY * (1f - scaleRatio) + panChange.y
    } else {
        rawX = currentOffset.x * scaleRatio + panChange.x
        rawY = currentOffset.y * scaleRatio + panChange.y
    }

    val bounds = maxBoundsProvider(targetScale)
    return ZoomTransform(
        scale = targetScale,
        offsetX = rawX.coerceIn(-bounds.x, bounds.x),
        offsetY = rawY.coerceIn(-bounds.y, bounds.y)
    )
}

@Composable
fun rememberZoomState(
    maxScale: Float = 15f,
    minScale: Float = 1f,
    doubleTapScale: Float = 3f,
    initialContentAspectRatio: Float = 0f
): ZoomState {
    val scope = rememberCoroutineScope()
    val state = remember(maxScale, minScale, doubleTapScale) {
        ZoomState(scope, maxScale, minScale, doubleTapScale, initialContentAspectRatio)
    }
    if (initialContentAspectRatio > 0f && state.contentAspectRatio <= 0f) {
        state.updateContentAspectRatio(initialContentAspectRatio)
    }
    return state
}

class ZoomState(
    private val scope: CoroutineScope? = null,
    val maxScale: Float = 15f,
    val minScale: Float = 1f,
    val doubleTapScale: Float = 3f,
    initialContentAspectRatio: Float = 0f
) {
    var scale by mutableFloatStateOf(1f)
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var layoutSize by mutableStateOf(IntSize.Zero)
    var contentAspectRatio by mutableFloatStateOf(
        if (initialContentAspectRatio > 0f && initialContentAspectRatio.isFinite()) initialContentAspectRatio else 0f
    )

    private var animationJob: Job? = null
    private var flingJob: Job? = null

    fun computeMaxBounds(targetScale: Float = scale): Offset {
        return calculateFitPanBounds(layoutSize, contentAspectRatio, targetScale)
    }

    fun updateContentSize(width: Float, height: Float) {
        if (width > 0f && height > 0f && width.isFinite() && height.isFinite()) {
            updateContentAspectRatio(width / height)
        }
    }

    fun updateContentAspectRatio(aspectRatio: Float) {
        if (aspectRatio > 0f && aspectRatio.isFinite() && abs(contentAspectRatio - aspectRatio) > 0.0005f) {
            contentAspectRatio = aspectRatio
            clampCurrentOffsets()
        }
    }

    fun updateLayoutSize(size: IntSize) {
        if (layoutSize != size) {
            layoutSize = size
            clampCurrentOffsets()
        }
    }

    private fun clampCurrentOffsets() {
        if (scale <= minScale) {
            offsetX = 0f
            offsetY = 0f
            return
        }
        val bounds = computeMaxBounds(scale)
        offsetX = offsetX.coerceIn(-bounds.x, bounds.x)
        offsetY = offsetY.coerceIn(-bounds.y, bounds.y)
    }

    fun stopAnimations() {
        animationJob?.cancel()
        flingJob?.cancel()
    }

    fun updateGesture(
        zoom: Float,
        pan: Offset,
        centroid: Offset = Offset.Unspecified,
        allowElasticBounds: Boolean = false
    ) {
        stopAnimations()
        val effectiveMin = if (allowElasticBounds) minScale * 0.85f else minScale
        val effectiveMax = if (allowElasticBounds) maxScale * 1.15f else maxScale

        val result = calculateFocalZoomTransform(
            currentScale = scale,
            currentOffset = Offset(offsetX, offsetY),
            zoomChange = zoom,
            panChange = pan,
            centroid = centroid,
            layoutSize = layoutSize,
            minScale = effectiveMin,
            maxScale = effectiveMax,
            maxBoundsProvider = { candidateScale ->
                computeMaxBounds(candidateScale.coerceAtLeast(minScale))
            }
        )
        scale = result.scale
        offsetX = result.offsetX
        offsetY = result.offsetY
    }

    fun onGestureRelease() {
        if (scale < minScale) {
            animateTo(minScale, 0f, 0f)
        } else if (scale > maxScale) {
            val bounds = computeMaxBounds(maxScale)
            val ratio = if (scale > 0f) maxScale / scale else 1f
            animateTo(
                maxScale,
                (offsetX * ratio).coerceIn(-bounds.x, bounds.x),
                (offsetY * ratio).coerceIn(-bounds.y, bounds.y)
            )
        }
    }

    fun fling(velocity: Velocity) {
        flingJob?.cancel()
        if (scale <= 1.01f) return
        val bounds = computeMaxBounds(scale)
        if (bounds.x <= 0f && bounds.y <= 0f) return

        val vx = if (canConsumePan(velocity.x) || (velocity.x > 0f && offsetX < bounds.x) || (velocity.x < 0f && offsetX > -bounds.x)) {
            velocity.x
        } else {
            0f
        }
        val vy = if ((velocity.y > 0f && offsetY < bounds.y) || (velocity.y < 0f && offsetY > -bounds.y)) {
            velocity.y
        } else {
            0f
        }
        if (abs(vx) < 80f && abs(vy) < 80f) return

        val currentScope = scope ?: return
        flingJob = currentScope.launch {
            val animatable = Animatable(Offset(offsetX, offsetY), Offset.VectorConverter)
            val decay = exponentialDecay<Offset>(frictionMultiplier = 1.8f)
            animatable.animateDecay(Offset(vx, vy), decay) {
                val clampedX = value.x.coerceIn(-bounds.x, bounds.x)
                val clampedY = value.y.coerceIn(-bounds.y, bounds.y)
                offsetX = clampedX
                offsetY = clampedY
                if ((clampedX != value.x || vx == 0f) && (clampedY != value.y || vy == 0f)) {
                    flingJob?.cancel()
                }
            }
        }
    }

    fun handleDoubleTap(tapOffset: Offset) {
        if (scale > 1.05f) {
            animateTo(minScale, 0f, 0f)
        } else {
            val targetScale = doubleTapScale.coerceIn(minScale, maxScale)
            val result = calculateFocalZoomTransform(
                currentScale = 1f,
                currentOffset = Offset.Zero,
                zoomChange = targetScale,
                panChange = Offset.Zero,
                centroid = tapOffset,
                layoutSize = layoutSize,
                minScale = minScale,
                maxScale = maxScale,
                maxBoundsProvider = ::computeMaxBounds
            )
            animateTo(result.scale, result.offsetX, result.offsetY)
        }
    }

    fun animateTo(targetScale: Float, targetOffsetX: Float, targetOffsetY: Float) {
        stopAnimations()
        val bounds = computeMaxBounds(targetScale)
        val clampedTargetX = if (targetScale <= minScale) 0f else targetOffsetX.coerceIn(-bounds.x, bounds.x)
        val clampedTargetY = if (targetScale <= minScale) 0f else targetOffsetY.coerceIn(-bounds.y, bounds.y)

        val currentScope = scope
        if (currentScope != null) {
            animationJob = currentScope.launch {
                val initialScale = scale
                val initialX = offsetX
                val initialY = offsetY
                val animatable = Animatable(0f)
                animatable.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                ) {
                    scale = initialScale + (targetScale - initialScale) * value
                    offsetX = initialX + (clampedTargetX - initialX) * value
                    offsetY = initialY + (clampedTargetY - initialY) * value
                }
            }
        } else {
            scale = targetScale
            offsetX = clampedTargetX
            offsetY = clampedTargetY
        }
    }

    fun reset() {
        stopAnimations()
        scale = 1f
        offsetX = 0f
        offsetY = 0f
    }

    fun canConsumePan(panX: Float): Boolean {
        if (scale <= 1.01f) return false
        val boundX = computeMaxBounds(scale).x
        if (boundX <= 1f) return false
        val tolerance = 2f
        if (panX > 0f && offsetX >= boundX - tolerance) return false
        if (panX < 0f && offsetX <= -boundX + tolerance) return false
        return true
    }
}

private enum class ZoomGestureMode {
    UNDECIDED,
    PINCH,
    PAN,
    PASS_TO_PARENT
}

@Composable
fun Modifier.zoomable(
    state: ZoomState,
    onTap: () -> Unit = {},
    onDoubleTap: (Offset) -> Unit = { state.handleDoubleTap(it) }
): Modifier {
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    return this
        .onSizeChanged { state.updateLayoutSize(it) }
        .pointerInput(state) {
            detectTapGestures(
                onDoubleTap = { currentOnDoubleTap(it) },
                onTap = { currentOnTap() }
            )
        }
    .pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (state.scale > 1.01f) {
                state.stopAnimations()
            }

            var mode = ZoomGestureMode.UNDECIDED
            val downPosition = down.position
            val touchSlopThreshold = viewConfiguration.touchSlop * 0.75f
            val velocityTracker = VelocityTracker()

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) {
                    if (mode == ZoomGestureMode.PINCH) {
                        state.onGestureRelease()
                    } else if (mode == ZoomGestureMode.PAN && state.scale > 1.01f) {
                        state.fling(velocityTracker.calculateVelocity())
                    }
                    break
                }

                if (pressed.size >= 2) {
                    mode = ZoomGestureMode.PINCH
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    val centroid = event.calculateCentroid(useCurrent = true)
                    event.changes.forEach { change ->
                        if (change.positionChanged()) {
                            change.consume()
                        }
                    }
                    state.updateGesture(zoom, pan, centroid, allowElasticBounds = true)
                    continue
                }

                // Single pointer active
                val primary = pressed.first()
                if (mode != ZoomGestureMode.PASS_TO_PARENT) {
                    velocityTracker.addPosition(primary.uptimeMillis, primary.position)
                }

                when (mode) {
                    ZoomGestureMode.PINCH -> {
                        // A second finger lifted mid-pinch: absorb single-finger drift until release
                        // so asymmetrical finger lifting never triggers an unintended pager swipe.
                        if (primary.positionChanged()) {
                            val pan = event.calculatePan()
                            primary.consume()
                            if (state.scale > 1.01f) {
                                state.updateGesture(1f, pan, primary.position, allowElasticBounds = true)
                            }
                        }
                    }
                    ZoomGestureMode.PASS_TO_PARENT -> {
                        // Parent (HorizontalPager / vertical dismiss) owns this gesture.
                    }
                    ZoomGestureMode.PAN -> {
                        if (primary.positionChanged()) {
                            val pan = event.calculatePan()
                            primary.consume()
                            state.updateGesture(1f, pan, primary.position)
                        }
                    }
                    ZoomGestureMode.UNDECIDED -> {
                        if (event.changes.any { it.isConsumed }) {
                            mode = ZoomGestureMode.PASS_TO_PARENT
                            continue
                        }
                        if (state.scale <= 1.01f) {
                            // Never consume 1-finger drags while unzoomed; keep waiting only for multi-touch pinch.
                            continue
                        }
                        val totalDelta = primary.position - downPosition
                        if (totalDelta.getDistance() > touchSlopThreshold) {
                            val isHorizontal = abs(totalDelta.x) > abs(totalDelta.y)
                            if (isHorizontal && !state.canConsumePan(totalDelta.x)) {
                                mode = ZoomGestureMode.PASS_TO_PARENT
                            } else {
                                mode = ZoomGestureMode.PAN
                                primary.consume()
                                state.updateGesture(1f, totalDelta, primary.position)
                            }
                        }
                    }
                }
            }
        }
    }
        .graphicsLayer {
            scaleX = state.scale
            scaleY = state.scale
            translationX = state.offsetX
            translationY = state.offsetY
        }
}
