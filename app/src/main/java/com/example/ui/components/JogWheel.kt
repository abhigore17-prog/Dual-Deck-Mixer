package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SpaceGroteskFamily
import java.util.Locale
import com.example.audio.DeckId
import com.example.audio.GuideDirection
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.DeckACyan
import com.example.ui.theme.DeckACyanDim
import com.example.ui.theme.DeckBAmber
import com.example.ui.theme.DeckBAmberDim
import com.example.ui.theme.LedGold
import com.example.ui.theme.LedGreen
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDeck
import com.example.ui.theme.VoidBase
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JogWheel(
    deckId: DeckId,
    effectiveBpm: Float,
    hasTrack: Boolean,
    angleDegrees: Float,
    progress: Float,
    isPlaying: Boolean,
    isScratching: Boolean,
    isVinylMode: Boolean,
    beatAlignGuide: GuideDirection,
    showBeatmatchGuide: Boolean,
    onTouchStart: () -> Unit,
    onDragDeltaRad: (Float) -> Unit,
    onTouchEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (deckId == DeckId.A) DeckACyan else DeckBAmber
    val accentDim = if (deckId == DeckId.A) DeckACyanDim else DeckBAmberDim
    val currentOnStart by rememberUpdatedState(onTouchStart)
    val currentOnDelta by rememberUpdatedState(onDragDeltaRad)
    val currentOnEnd by rememberUpdatedState(onTouchEnd)
    var lastAngle by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(4.dp)
            .testTag("jog_wheel_${deckId.name.lowercase()}")
            .semantics {
                contentDescription = "Deck ${deckId.name} jog wheel, ${if (isVinylMode) "vinyl scratch" else "pitch bend"} mode"
            }
            .pointerInput(deckId) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        lastAngle = atan2(offset.y - cy, offset.x - cx)
                        currentOnStart()
                    },
                    onDragEnd = { currentOnEnd() },
                    onDragCancel = { currentOnEnd() },
                    onDrag = { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val cur = atan2(change.position.y - cy, change.position.x - cx)
                        var delta = cur - lastAngle
                        if (delta > PI.toFloat()) delta -= (2f * PI.toFloat())
                        if (delta < -PI.toFloat()) delta += (2f * PI.toFloat())
                        lastAngle = cur
                        currentOnDelta(delta)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val diameter = size.minDimension
            val radius = diameter / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Subtle ambient glow under platter when playing or scratching
            if (isPlaying || isScratching) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = if (isScratching) 0.42f else 0.22f), Color.Transparent),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }

            // Outer metallic housing bezel
            val outerR = radius * 0.94f
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(SurfaceControl, VoidBase, SurfaceControl),
                    start = Offset(center.x - outerR, center.y - outerR),
                    end = Offset(center.x + outerR, center.y + outerR),
                ),
                radius = outerR,
                center = center,
            )
            drawCircle(
                color = if (isScratching) accent else BorderHairline,
                radius = outerR,
                center = center,
                style = Stroke(width = if (isScratching) 3f else 2f),
            )

            // Strobe tick marks around outer jog rim (classic DJ platter grip)
            val tickCount = 48
            for (i in 0 until tickCount) {
                val a = (i * (360f / tickCount) + angleDegrees) * (PI / 180.0)
                val rIn = outerR * 0.90f
                val rOut = outerR * 0.96f
                drawLine(
                    color = if (i % 6 == 0) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.14f),
                    start = Offset(center.x + (cos(a) * rIn).toFloat(), center.y + (sin(a) * rIn).toFloat()),
                    end = Offset(center.x + (cos(a) * rOut).toFloat(), center.y + (sin(a) * rOut).toFloat()),
                    strokeWidth = if (i % 6 == 0) 2.5f else 1.2f,
                )
            }

            // Beatmatch Guide LED arrows flanking top edge (mirrors Hercules Inpulse 200 Mk2!)
            if (showBeatmatchGuide && beatAlignGuide != GuideDirection.NONE) {
                val guideColor = if (beatAlignGuide == GuideDirection.LOCKED) LedGreen else LedGold
                val arrowSize = radius * 0.13f
                val leftPos = Offset(center.x - outerR * 0.72f, center.y - outerR * 0.78f)
                val rightPos = Offset(center.x + outerR * 0.72f, center.y - outerR * 0.78f)

                // Left arrow (nudge backward)
                if (beatAlignGuide == GuideDirection.DOWN_OR_LEFT || beatAlignGuide == GuideDirection.LOCKED) {
                    val p = Path().apply {
                        moveTo(leftPos.x - arrowSize, leftPos.y)
                        lineTo(leftPos.x + arrowSize * 0.4f, leftPos.y - arrowSize * 0.65f)
                        lineTo(leftPos.x + arrowSize * 0.4f, leftPos.y + arrowSize * 0.65f)
                        close()
                    }
                    drawPath(p, color = guideColor)
                }
                // Right arrow (nudge forward)
                if (beatAlignGuide == GuideDirection.UP_OR_RIGHT || beatAlignGuide == GuideDirection.LOCKED) {
                    val p = Path().apply {
                        moveTo(rightPos.x + arrowSize, rightPos.y)
                        lineTo(rightPos.x - arrowSize * 0.4f, rightPos.y - arrowSize * 0.65f)
                        lineTo(rightPos.x - arrowSize * 0.4f, rightPos.y + arrowSize * 0.65f)
                        close()
                    }
                    drawPath(p, color = guideColor)
                }
            }

            // Vinyl platter disc with fine concentric grooves
            val vinylR = outerR * 0.84f
            drawCircle(
                color = Color(0xFF0E131B),
                radius = vinylR,
                center = center,
            )
            for (g in 1..6) {
                val gr = vinylR * (0.48f + g * 0.075f)
                drawCircle(
                    color = Color.White.copy(alpha = if (g % 2 == 0) 0.055f else 0.03f),
                    radius = gr,
                    center = center,
                    style = Stroke(width = 1.2f),
                )
            }

            // Track playback progress ring
            val arcR = vinylR * 0.88f
            drawArc(
                color = accentDim,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(center.x - arcR, center.y - arcR),
                size = Size(arcR * 2f, arcR * 2f),
                style = Stroke(width = diameter * 0.032f, cap = StrokeCap.Round),
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = (progress * 360f).coerceIn(0f, 360f),
                useCenter = false,
                topLeft = Offset(center.x - arcR, center.y - arcR),
                size = Size(arcR * 2f, arcR * 2f),
                style = Stroke(width = diameter * 0.032f, cap = StrokeCap.Round),
            )

            // Rotating position marker needle + strobe wedge
            rotate(degrees = angleDegrees, pivot = center) {
                drawLine(
                    color = Color.White,
                    start = Offset(center.x, center.y - vinylR * 0.36f),
                    end = Offset(center.x, center.y - vinylR * 0.78f),
                    strokeWidth = diameter * 0.022f,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = accent,
                    radius = diameter * 0.022f,
                    center = Offset(center.x, center.y - vinylR * 0.78f),
                )
            }

            // Center brushed spindle hub
            val hubR = vinylR * 0.33f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SurfaceDeck, Color(0xFF0A0E14)),
                    center = center,
                    radius = hubR,
                ),
                radius = hubR,
                center = center,
            )
            // Center spindle ring border
            drawCircle(
                color = if (hasTrack) accent.copy(alpha = if (isPlaying) 0.95f else 0.55f) else Color(0xFF3E4C63),
                radius = hubR,
                center = center,
                style = Stroke(width = 2.5f),
            )
        }

        // Crisp center platter LCD readout
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (hasTrack) String.format(Locale.US, "%.1f", effectiveBpm) else "--.-",
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = if (hasTrack) InkPrimary else InkMuted,
            )
            Text(
                text = when {
                    !hasTrack -> "EMPTY"
                    isScratching -> "SCRATCH"
                    isPlaying -> if (isVinylMode) "VINYL" else "BEND"
                    else -> "DECK ${deckId.name}"
                },
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                letterSpacing = 0.6.sp,
                color = when {
                    !hasTrack -> InkMuted
                    isScratching -> LedGold
                    isPlaying -> LedGreen
                    else -> accent
                },
            )
        }
    }
}
