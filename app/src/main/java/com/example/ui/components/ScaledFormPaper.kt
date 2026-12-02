package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs

private val ScaledPaperDeskBg = Color(0xFFE2E8F0)

@Composable
fun ScaledFormPaperViewport(
    baseWidthDp: Float,
    userZoom: Float,
    minZoom: Float = 0.75f,
    maxZoom: Float = 2.60f,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    horizontalScroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    verticalScroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    content: @Composable (scale: Float, sdp: (Float) -> Dp, ssp: (Float) -> TextUnit) -> Unit
) {
    val scope = rememberCoroutineScope()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ScaledPaperDeskBg)
            .pointerInput(userZoom, minZoom, maxZoom) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val zoomChange = event.calculateZoom()
                            if (zoomChange != 1f) {
                                onZoomChange((userZoom * zoomChange).coerceIn(minZoom, maxZoom))
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        val viewportWidth = maxWidth
        val horizontalDeskPadding = if (viewportWidth >= 640.dp) 24.dp else 6.dp
        val availablePaperWidth = (viewportWidth - horizontalDeskPadding * 2).coerceAtLeast(240.dp)
        val fitScale = (availablePaperWidth.value / baseWidthDp).coerceIn(0.42f, 1.50f)
        val s = fitScale * userZoom

        fun sdp(base: Float): Dp = (base * s).dp
        fun ssp(base: Float): TextUnit = (base * s).sp

        val paperWidth = sdp(baseWidthDp)

        // Reset horizontal scroll automatically when returning to 100% Fit
        if (abs(userZoom - 1.0f) < 0.02f && horizontalScroll.value > 0) {
            scope.launch { horizontalScroll.scrollTo(0) }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScroll)
                .verticalScroll(verticalScroll)
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = viewportWidth)
                    .padding(horizontal = horizontalDeskPadding, vertical = 10.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(sdp(4f)),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier.width(paperWidth)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(sdp(12f))
                    ) {
                        content(s, ::sdp, ::ssp)
                    }
                }
            }
        }
    }
}
