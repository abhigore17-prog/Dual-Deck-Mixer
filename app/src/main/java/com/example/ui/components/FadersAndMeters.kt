package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.DeckACyan
import com.example.ui.theme.DeckBAmber
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.LedGold
import com.example.ui.theme.LedGreen
import com.example.ui.theme.LedRed
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.VoidBase

/**
 * Vertical channel volume or tempo/pitch fader with metallic cap and calibrated tick marks.
 */
@Composable
fun VerticalFader(
    value: Float, // 0f (bottom) .. 1f (top)
    accentColor: Color,
    description: String,
    resetValue: Float = 0.85f,
    centerDetent: Boolean = false,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped = value.coerceIn(0f, 1f)
    val currentOnChange by rememberUpdatedState(onValueChange)

    Canvas(
        modifier = modifier
            .width(48.dp)
            .fillMaxHeight()
            .semantics { contentDescription = description }
            .pointerInput(description) {
                detectTapGestures(
                    onDoubleTap = { currentOnChange(resetValue) },
                    onTap = { offset ->
                        val pad = 18f
                        val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                        val v = 1f - ((offset.y - pad) / usable).coerceIn(0f, 1f)
                        currentOnChange(v)
                    },
                )
            }
            .pointerInput(description) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    val pad = 18f
                    val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                    val v = 1f - ((change.position.y - pad) / usable).coerceIn(0f, 1f)
                    currentOnChange(v)
                }
            },
    ) {
        val cx = size.width / 2f
        val pad = 18.dp.toPx()
        val trackH = (size.height - pad * 2f).coerceAtLeast(10f)

        // Calibration ticks
        val ticks = 8
        for (i in 0..ticks) {
            val ty = pad + (trackH * i) / ticks
            val isMajor = (centerDetent && i == ticks / 2) || i == 0 || i == ticks
            val tickLen = if (isMajor) 14.dp.toPx() else 7.dp.toPx()
            drawLine(
                color = if (centerDetent && i == ticks / 2) accentColor.copy(alpha = 0.8f) else BorderHairline,
                start = Offset(cx - tickLen, ty),
                end = Offset(cx - 4.dp.toPx(), ty),
                strokeWidth = if (isMajor) 2f else 1.2f,
            )
            drawLine(
                color = if (centerDetent && i == ticks / 2) accentColor.copy(alpha = 0.8f) else BorderHairline,
                start = Offset(cx + 4.dp.toPx(), ty),
                end = Offset(cx + tickLen, ty),
                strokeWidth = if (isMajor) 2f else 1.2f,
            )
        }

        // Recessed slot
        drawRoundRect(
            color = VoidBase,
            topLeft = Offset(cx - 3.dp.toPx(), pad),
            size = Size(6.dp.toPx(), trackH),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )

        // Active fill glow
        val capY = pad + (1f - clamped) * trackH
        val fillTop = if (centerDetent) minOf(capY, pad + trackH / 2f) else capY
        val fillBottom = if (centerDetent) maxOf(capY, pad + trackH / 2f) else pad + trackH
        drawRoundRect(
            color = accentColor.copy(alpha = 0.65f),
            topLeft = Offset(cx - 2.dp.toPx(), fillTop),
            size = Size(4.dp.toPx(), (fillBottom - fillTop).coerceAtLeast(2f)),
            cornerRadius = CornerRadius(2.dp.toPx()),
        )

        // Metallic fader cap
        val capW = 30.dp.toPx()
        val capH = 18.dp.toPx()
        drawRoundRect(
            color = SurfaceElevated,
            topLeft = Offset(cx - capW / 2f, capY - capH / 2f),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
        drawRoundRect(
            color = BorderHairline,
            topLeft = Offset(cx - capW / 2f, capY - capH / 2f),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = Stroke(width = 1.5f),
        )
        // Bright center stripe on cap
        drawLine(
            color = InkPrimary,
            start = Offset(cx - capW * 0.38f, capY),
            end = Offset(cx + capW * 0.38f, capY),
            strokeWidth = 2.5f,
        )
    }
}

/**
 * Horizontal DJ crossfader bridging Deck A (cyan left) and Deck B (amber right).
 */
@Composable
fun Crossfader(
    value: Float, // 0f = Deck A, 0.5f = Center, 1f = Deck B
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped = value.coerceIn(0f, 1f)
    val currentOnChange by rememberUpdatedState(onValueChange)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .semantics { contentDescription = "Crossfader" }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { currentOnChange(0.5f) },
                    onTap = { offset ->
                        val pad = 22f
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        currentOnChange(((offset.x - pad) / usable).coerceIn(0f, 1f))
                    },
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val pad = 22f
                    val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                    currentOnChange(((change.position.x - pad) / usable).coerceIn(0f, 1f))
                }
            },
    ) {
        val cy = size.height / 2f
        val pad = 20.dp.toPx()
        val trackW = (size.width - pad * 2f).coerceAtLeast(10f)

        // Calibration ticks
        for (i in 0..8) {
            val tx = pad + (trackW * i) / 8f
            val major = i == 0 || i == 4 || i == 8
            val len = if (major) 15.dp.toPx() else 8.dp.toPx()
            val c = when {
                i == 0 -> DeckACyan
                i == 8 -> DeckBAmber
                else -> BorderHairline
            }
            drawLine(c, Offset(tx, cy - len), Offset(tx, cy - 5.dp.toPx()), if (major) 2.2f else 1.2f)
            drawLine(c, Offset(tx, cy + 5.dp.toPx()), Offset(tx, cy + len), if (major) 2.2f else 1.2f)
        }

        // Recessed rail
        drawRoundRect(
            color = VoidBase,
            topLeft = Offset(pad, cy - 3.5.dp.toPx()),
            size = Size(trackW, 7.dp.toPx()),
            cornerRadius = CornerRadius(3.5.dp.toPx()),
        )

        // Slider handle cap
        val capX = pad + clamped * trackW
        val capW = 24.dp.toPx()
        val capH = 34.dp.toPx()
        drawRoundRect(
            color = SurfaceControl,
            topLeft = Offset(capX - capW / 2f, cy - capH / 2f),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
        drawRoundRect(
            color = if (clamped < 0.45f) DeckACyan else if (clamped > 0.55f) DeckBAmber else BorderHairline,
            topLeft = Offset(capX - capW / 2f, cy - capH / 2f),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = Stroke(width = 1.8f),
        )
        drawLine(
            color = InkPrimary,
            start = Offset(capX, cy - capH * 0.36f),
            end = Offset(capX, cy + capH * 0.36f),
            strokeWidth = 2.5f,
        )
    }
}

/**
 * Segmented vertical LED VU meter with peak hold indicator.
 */
@Composable
fun VuMeter(
    level: Float,
    peak: Float,
    segments: Int = 12,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.width(8.dp).fillMaxHeight()) {
        val gap = 2.dp.toPx()
        val segH = ((size.height - gap * (segments - 1)) / segments).coerceAtLeast(2f)
        val activeCount = (level.coerceIn(0f, 1f) * segments).toInt()
        val peakIdx = ((peak.coerceIn(0f, 1f) * segments).toInt() - 1).coerceIn(-1, segments - 1)

        for (i in 0 until segments) {
            val frac = (i + 1).toFloat() / segments
            val y = size.height - (i + 1) * segH - i * gap
            val baseColor = when {
                frac > 0.85f -> LedRed
                frac > 0.65f -> LedGold
                else -> LedGreen
            }
            val lit = i < activeCount || i == peakIdx
            drawRoundRect(
                color = if (lit) baseColor else baseColor.copy(alpha = 0.14f),
                topLeft = Offset(0f, y),
                size = Size(size.width, segH),
                cornerRadius = CornerRadius(1.5.dp.toPx()),
            )
        }
    }
}
