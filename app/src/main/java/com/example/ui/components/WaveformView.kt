package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.audio.DeckId
import com.example.audio.DeckState
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DeckACyan
import com.example.ui.theme.DeckBAmber
import com.example.ui.theme.LedGold
import com.example.ui.theme.LedGreen
import com.example.ui.theme.LedPurple
import com.example.ui.theme.LedRed
import com.example.ui.theme.VoidBase
import com.example.ui.theme.WaveBass
import com.example.ui.theme.WaveHigh
import com.example.ui.theme.WaveMid

private val HotCueColors = listOf(LedGreen, LedGold, LedPurple, LedRed)

/**
 * Full-track overview waveform with 3-band spectral coloring, cue pins, loop highlight,
 * and tap/drag seeking.
 */
@Composable
fun OverviewWaveform(
    deck: DeckState,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (deck.id == DeckId.A) DeckACyan else DeckBAmber
    val currentOnSeek by rememberUpdatedState(onSeek)

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(VoidBase)
            .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
            .pointerInput(deck.id) {
                detectTapGestures { offset ->
                    if (size.width > 0) currentOnSeek((offset.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(deck.id) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) currentOnSeek((change.position.x / size.width).coerceIn(0f, 1f))
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val wf = deck.waveform

        // Center baseline
        drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, midY), Offset(w, midY), 1f)

        // Active loop shaded region
        if (deck.loopActive && deck.totalFrames > 0) {
            val x0 = (deck.loopStartFrame.toFloat() / deck.totalFrames) * w
            val x1 = (deck.loopEndFrame.toFloat() / deck.totalFrames) * w
            drawRect(
                color = LedGreen.copy(alpha = 0.22f),
                topLeft = Offset(x0, 0f),
                size = Size((x1 - x0).coerceAtLeast(3f), h),
            )
            drawLine(LedGreen, Offset(x0, 0f), Offset(x0, h), 2f)
            drawLine(LedGreen, Offset(x1, 0f), Offset(x1, h), 2f)
        }

        if (wf.size > 0) {
            val bars = (w / 3f).toInt().coerceIn(48, 260)
            val progressX = deck.progress * w
            for (i in 0 until bars) {
                val frac = i.toFloat() / bars
                val bin = (frac * wf.size).toInt().coerceIn(0, wf.size - 1)
                val x = frac * w
                val amp = (wf.peaks[bin] * midY * 0.88f).coerceAtLeast(1.5f)
                val baseColor = spectralColor(wf.lowEnergy[bin], wf.midEnergy[bin], wf.highEnergy[bin])
                val color = if (x <= progressX) baseColor.copy(alpha = 0.35f) else baseColor
                drawLine(
                    color = color,
                    start = Offset(x, midY - amp),
                    end = Offset(x, midY + amp),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Hot cue flags
        if (deck.totalFrames > 0) {
            deck.hotCues.forEach { (slot, cue) ->
                val cx = (cue.samplePosition.toFloat() / deck.totalFrames) * w
                val c = HotCueColors[slot % HotCueColors.size]
                drawLine(c, Offset(cx, 0f), Offset(cx, h), 2f)
                drawCircle(c, radius = 4f, center = Offset(cx, 5f))
            }
        }

        // Playhead needle
        val px = (deck.progress * w).coerceIn(1f, w - 1f)
        drawLine(accent, Offset(px, 0f), Offset(px, h), 2.5f)
        drawLine(Color.White, Offset(px, 0f), Offset(px, h), 1.2f)
    }
}

/**
 * Zoomed rolling beatgrid waveform centered around the playhead needle —
 * lets tablet DJs visually beatmatch Deck A (top) and Deck B (bottom) just like Pioneer/Serato.
 */
@Composable
fun RollingBeatgridWaveform(
    deck: DeckState,
    windowSeconds: Float = 8f,
    modifier: Modifier = Modifier,
) {
    val accent = if (deck.id == DeckId.A) DeckACyan else DeckBAmber
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBase),
    ) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val centerX = w / 2f
        val totalSec = if (deck.sampleRate > 0) deck.totalFrames.toFloat() / deck.sampleRate else 1f
        val curSec = if (deck.sampleRate > 0) deck.positionFrames.toFloat() / deck.sampleRate else 0f
        val halfWin = windowSeconds / 2f

        // Beat grid vertical bars
        val secPerBeat = 60f / deck.baseBpm.coerceAtLeast(60f)
        val firstBeat = kotlin.math.floor(((curSec - halfWin) / secPerBeat).toDouble()).toInt()
        val lastBeat = kotlin.math.ceil(((curSec + halfWin) / secPerBeat).toDouble()).toInt()
        for (b in firstBeat..lastBeat) {
            val beatSec = b * secPerBeat
            val x = centerX + ((beatSec - curSec) / halfWin) * centerX
            if (x in 0f..w) {
                val isBar = (b % 4 == 0)
                drawLine(
                    color = if (isBar) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = if (isBar) 2f else 1f,
                )
            }
        }

        // Loop region tint
        if (deck.loopActive && deck.sampleRate > 0) {
            val l0Sec = deck.loopStartFrame.toFloat() / deck.sampleRate
            val l1Sec = deck.loopEndFrame.toFloat() / deck.sampleRate
            val x0 = (centerX + ((l0Sec - curSec) / halfWin) * centerX).coerceIn(0f, w)
            val x1 = (centerX + ((l1Sec - curSec) / halfWin) * centerX).coerceIn(0f, w)
            if (x1 > x0) {
                drawRect(LedGreen.copy(alpha = 0.18f), Offset(x0, 0f), Size(x1 - x0, h))
            }
        }

        // Zoomed 3-band spectral bars
        val wf = deck.waveform
        if (wf.size > 0 && totalSec > 0.1f) {
            val bars = (w / 4f).toInt().coerceIn(60, 260)
            for (i in 0 until bars) {
                val x = (i.toFloat() / bars) * w
                val sampleSec = curSec + ((x - centerX) / centerX) * halfWin
                if (sampleSec < 0f || sampleSec > totalSec) continue
                val bin = ((sampleSec / totalSec) * wf.size).toInt().coerceIn(0, wf.size - 1)
                val amp = (wf.peaks[bin] * midY * 0.85f).coerceAtLeast(1.5f)
                val color = spectralColor(wf.lowEnergy[bin], wf.midEnergy[bin], wf.highEnergy[bin])
                val alpha = if (x < centerX) 0.45f else 0.95f
                drawLine(
                    color = color.copy(alpha = alpha),
                    start = Offset(x, midY - amp),
                    end = Offset(x, midY + amp),
                    strokeWidth = 2.8f,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Hot cues in view
        if (deck.sampleRate > 0) {
            deck.hotCues.forEach { (slot, cue) ->
                val cueSec = cue.samplePosition.toFloat() / deck.sampleRate
                val cx = centerX + ((cueSec - curSec) / halfWin) * centerX
                if (cx in 0f..w) {
                    val col = HotCueColors[slot % HotCueColors.size]
                    drawLine(col, Offset(cx, 0f), Offset(cx, h), 2.5f)
                }
            }
        }

        // Playhead center laser line
        drawLine(Color.White.copy(alpha = 0.92f), Offset(centerX, 0f), Offset(centerX, h), 2.5f)
    }
}

private fun spectralColor(low: Float, mid: Float, high: Float): Color {
    val total = (low + mid + high).coerceAtLeast(0.01f)
    val r = ((WaveBass.red * low + WaveMid.red * mid + WaveHigh.red * high) / total).coerceIn(0f, 1f)
    val g = ((WaveBass.green * low + WaveMid.green * mid + WaveHigh.green * high) / total).coerceIn(0f, 1f)
    val b = ((WaveBass.blue * low + WaveMid.blue * mid + WaveHigh.blue * high) / total).coerceIn(0f, 1f)
    return Color(r, g, b, 1f)
}
