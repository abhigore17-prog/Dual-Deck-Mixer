package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LedRed
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.VoidBase
import kotlin.math.abs

/**
 * Tactile studio rotary knob for EQ (High/Mid/Low), Gain/Trim, and Bipolar Filter.
 * Features a 12-o'clock center detent pip, red KILL indicator at minimum on bipolar EQs,
 * vertical drag control, and double-tap reset to center.
 */
@Composable
fun RotaryKnob(
    label: String,
    value: Float,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    resetValue: Float = 0.5f,
    isBipolar: Boolean = true,
    showKillState: Boolean = false,
    knobSize: Dp = 48.dp,
    modifier: Modifier = Modifier,
) {
    val clamped = value.coerceIn(0f, 1f)
    val currentVal by rememberUpdatedState(clamped)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val isCentered = abs(clamped - resetValue) < 0.035f
    val isKilled = showKillState && clamped <= 0.04f
    val effectiveColor = when {
        isKilled -> LedRed
        isCentered && isBipolar -> InkMuted
        else -> accentColor
    }
    val boxSize = knobSize.coerceAtLeast(48.dp)

    Box(
        modifier = modifier
            .size(boxSize)
            .semantics { contentDescription = "$label knob" }
            .pointerInput(label) {
                detectTapGestures(onDoubleTap = { currentOnChange(resetValue) })
            }
            .pointerInput(label) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    val delta = -dragAmount / 160f
                    currentOnChange((currentVal + delta).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(modifier = Modifier.size(boxSize)) {
            val d = size.minDimension * 0.78f
            val center = Offset(size.width / 2f, size.height * 0.43f)
            val arcR = d / 2f
            val strokeW = 4.5f

            // Background sweep track (-135° to +135° = 270°)
            drawArc(
                color = BorderHairline,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(center.x - arcR, center.y - arcR),
                size = Size(arcR * 2f, arcR * 2f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )

            // 12 o'clock center detent pip for bipolar knobs
            if (isBipolar) {
                drawCircle(
                    color = if (isCentered) accentColor.copy(alpha = 0.7f) else InkMuted.copy(alpha = 0.6f),
                    radius = 2f,
                    center = Offset(center.x, center.y - arcR - 3.5f),
                )
            }

            // Active arc
            if (isBipolar) {
                val sweep = (clamped - 0.5f) * 270f
                drawArc(
                    color = effectiveColor,
                    startAngle = 270f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - arcR, center.y - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
            } else {
                drawArc(
                    color = accentColor,
                    startAngle = 135f,
                    sweepAngle = clamped * 270f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcR, center.y - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
            }

            // Knob cap body
            val bodyR = arcR * 0.70f
            drawCircle(VoidBase, radius = bodyR + 1.5f, center = center)
            drawCircle(SurfaceControl, radius = bodyR, center = center)
            drawCircle(
                color = if (isKilled) LedRed.copy(alpha = 0.85f) else BorderHairline,
                radius = bodyR,
                center = center,
                style = Stroke(width = if (isKilled) 2f else 1.4f),
            )

            // Pointer line
            val deg = -135f + clamped * 270f
            rotate(degrees = deg, pivot = center) {
                drawLine(
                    color = if (isCentered && isBipolar) InkSecondary else effectiveColor,
                    start = Offset(center.x, center.y - bodyR * 0.2f),
                    end = Offset(center.x, center.y - bodyR * 0.85f),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round,
                )
            }
        }
        Text(
            text = if (isKilled) "KILL" else label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = when {
                isKilled -> LedRed
                isCentered && isBipolar -> InkMuted
                else -> InkSecondary
            },
            letterSpacing = 0.4.sp,
            modifier = Modifier.padding(bottom = 1.dp),
        )
    }
}
