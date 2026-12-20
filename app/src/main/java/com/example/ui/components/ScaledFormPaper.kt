package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private val ScaledPaperDeskBg = Color(0xFFEDF1F6)

@Composable
fun ScaledFormPaperViewport(
    baseWidthDp: Float,
    userZoom: Float,
    minZoom: Float = 0.65f,
    maxZoom: Float = 3.50f,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    fitWidthDp: Float = baseWidthDp,
    deskBackgroundColor: Color = ScaledPaperDeskBg,
    fillViewportHeight: Boolean = false,
    showOuterFormBorder: Boolean = false,
    horizontalScroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    verticalScroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    content: @Composable (scale: Float, sdp: (Float) -> Dp, ssp: (Float) -> TextUnit) -> Unit
) {
    val currentZoom by rememberUpdatedState(userZoom)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)
    var livePinchScale by remember { mutableFloatStateOf(1f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(deskBackgroundColor)
            .pointerInput(minZoom, maxZoom) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var activePinch = 1f
                    var didPinch = false
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val zoomChange = event.calculateZoom()
                            if (zoomChange != 1f) {
                                didPinch = true
                                val amplified = 1f + (zoomChange - 1f) * 1.35f
                                val clampedTotal = (currentZoom * activePinch * amplified)
                                    .coerceIn(minZoom, maxZoom)
                                activePinch = clampedTotal / currentZoom.coerceAtLeast(0.01f)
                                livePinchScale = activePinch
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (didPinch && abs(activePinch - 1f) > 0.005f) {
                        val committed = (currentZoom * activePinch).coerceIn(minZoom, maxZoom)
                        livePinchScale = 1f
                        latestOnZoomChange(committed)
                    } else if (livePinchScale != 1f) {
                        livePinchScale = 1f
                    }
                }
            }
    ) {
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        val horizontalDeskPadding = when {
            fillViewportHeight && viewportWidth < 640.dp -> 0.dp
            viewportWidth >= 640.dp -> 24.dp
            else -> 6.dp
        }
        val verticalDeskPadding = if (fillViewportHeight && viewportWidth < 640.dp) 0.dp else 4.dp
        val availablePaperWidth = (viewportWidth - horizontalDeskPadding * 2).coerceAtLeast(240.dp)
        val fitScale = (availablePaperWidth.value / fitWidthDp.coerceAtLeast(240f)).coerceIn(0.45f, 1.50f)
        val s = fitScale * userZoom

        fun sdp(base: Float): Dp = (base * s).dp
        fun ssp(base: Float): TextUnit = (base * s).sp

        val paperWidth = sdp(baseWidthDp)
        val minPaperHeight = if (fillViewportHeight) {
            (viewportHeight - verticalDeskPadding * 2).coerceAtLeast(0.dp)
        } else {
            0.dp
        }

        // Reset horizontal scroll automatically when returning to 100% Fit on standard-width sheets
        LaunchedEffect(userZoom, baseWidthDp, fitWidthDp) {
            if (baseWidthDp <= fitWidthDp && abs(userZoom - 1.0f) < 0.02f && horizontalScroll.value > 0) {
                horizontalScroll.scrollTo(0)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScroll)
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = viewportWidth)
                    .fillMaxHeight()
                    .verticalScroll(verticalScroll)
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(min = viewportWidth)
                        .navigationBarsPadding()
                        .padding(horizontal = horizontalDeskPadding, vertical = verticalDeskPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                Surface(
                    color = Color.White,
                    shape = if (fillViewportHeight && viewportWidth < 640.dp) RoundedCornerShape(0.dp) else RoundedCornerShape(sdp(6f)),
                    shadowElevation = if (fillViewportHeight && viewportWidth < 640.dp) 0.dp else 4.dp,
                    border = if (fillViewportHeight && viewportWidth < 640.dp) null else BorderStroke(1.dp, Color(0xFFD6DFE9)),
                    modifier = Modifier
                        .width(paperWidth)
                        .heightIn(min = minPaperHeight)
                        .then(
                            if (livePinchScale != 1f) {
                                Modifier.graphicsLayer {
                                    scaleX = livePinchScale
                                    scaleY = livePinchScale
                                    transformOrigin = TransformOrigin(0f, 0f)
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(sdp(if (showOuterFormBorder) 6f else 8f))
                            .then(
                                if (showOuterFormBorder) {
                                    Modifier
                                        .border((1.5f * s).coerceAtLeast(1.2f).dp, FormSheetBorder)
                                        .padding(sdp(6f))
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        content(s, ::sdp, ::ssp)
                    }
                }
            }
        }
    }
    }
}
