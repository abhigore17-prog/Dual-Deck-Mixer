package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import com.example.audio.DeckFxType
import com.example.audio.DeckId
import com.example.audio.DeckState
import com.example.audio.GuideDirection
import com.example.audio.PadMode
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DeckACyan
import com.example.ui.theme.DeckACyanDim
import com.example.ui.theme.DeckBAmber
import com.example.ui.theme.DeckBAmberDim
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkOnAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LedGold
import com.example.ui.theme.LedGoldDim
import com.example.ui.theme.LedGreen
import com.example.ui.theme.LedGreenDim
import com.example.ui.theme.LedPurple
import com.example.ui.theme.LedRed
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDeck
import com.example.ui.theme.SurfaceStrip
import com.example.ui.theme.VoidBase
import java.util.Locale

private val HotCuePadColors = listOf(LedGreen, LedGold, LedPurple, LedRed)
private val AutoLoopBeats = listOf(1f, 2f, 4f, 8f)
private val BeatRollBeats = listOf(0.5f, 0.25f, 0.125f, 0.0625f)
private val BeatRollLabels = listOf("1/2", "1/4", "1/8", "1/16")
private val BeatJumpValues = listOf(-4f, -1f, 1f, 4f)
private val BeatJumpLabels = listOf("« 4", "‹ 1", "1 ›", "4 »")
private val StemLabels = listOf("VOCAL", "INSTR", "BASS", "DRUMS")
private val StemColors = listOf(LedPurple, DeckACyan, LedGold, LedGreen)
private val DeckFxChoices = listOf(DeckFxType.ECHO, DeckFxType.FLANGE, DeckFxType.GATE, DeckFxType.CRUSH)

@Composable
fun DeckPanel(
    deck: DeckState,
    showBeatmatchGuide: Boolean,
    activeSamplerFlash: Int?,
    samplerLabels: List<String> = listOf("HORN", "RISER", "DROP", "CLAP"),
    customSamplerSlots: Set<Int> = emptySet(),
    onOpenLoadCrate: () -> Unit,
    onEjectTrack: () -> Unit,
    onTogglePlay: () -> Unit,
    onTriggerCue: () -> Unit,
    onSync: () -> Unit,
    onToggleVinyl: () -> Unit,
    onSeek: (Float) -> Unit,
    onJogTouchStart: () -> Unit,
    onJogDragDelta: (Float) -> Unit,
    onJogTouchEnd: () -> Unit,
    onPitchChange: (Float) -> Unit,
    onPadModeChange: (PadMode) -> Unit,
    onHotCueTap: (Int) -> Unit,
    onHotCueLongPress: (Int) -> Unit,
    onLoopTap: (Float) -> Unit,
    onBeatRollPress: (Float) -> Unit = {},
    onBeatRollRelease: () -> Unit = {},
    onSlicePress: (Int) -> Unit = {},
    onSliceRelease: () -> Unit = {},
    onStemTap: (Int) -> Unit,
    onBeatJumpTap: (Float) -> Unit,
    onFxTap: (DeckFxType) -> Unit,
    onFxDepthChange: (Float) -> Unit,
    onSamplerTap: (Int) -> Unit,
    onSamplerLongPress: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = if (deck.id == DeckId.A) DeckACyan else DeckBAmber
    val accentDim = if (deck.id == DeckId.A) DeckACyanDim else DeckBAmberDim
    val tagSuffix = deck.id.name.lowercase()
    val pitchLeftSide = deck.id == DeckId.A

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceDeck)
            .border(1.dp, if (deck.isPlaying) accent.copy(alpha = 0.55f) else BorderHairline, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 1. Track Info Header + BPM Readout + Crate Load button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceStrip)
                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accentDim)
                    .border(1.dp, accent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = deck.id.name,
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = accent,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = deck.track?.title ?: "No Track Loaded",
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = deck.track?.artist ?: "Tap load to choose track",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = "-${formatTime(deck.remainingMs)}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                    if (!deck.track?.musicalKey.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(SurfaceControl)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = deck.track!!.musicalKey,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = InkPrimary,
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(Locale.US, "%.1f", deck.effectiveBpm),
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = if (deck.tempoGuide == GuideDirection.LOCKED) LedGreen else InkPrimary,
                )
                Text(
                    text = String.format(Locale.US, "%+.1f%%", deck.pitchPercentDisplay),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = InkSecondary,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (deck.track != null) {
                    Surface(
                        onClick = onEjectTrack,
                        shape = RoundedCornerShape(8.dp),
                        color = VoidBase,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                            .testTag("eject_deck_${tagSuffix}_button"),
                    ) {
                        Box(
                            modifier = Modifier.padding(8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Eject track from Deck ${deck.id.name}",
                                tint = InkMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Surface(
                    onClick = onOpenLoadCrate,
                    shape = RoundedCornerShape(8.dp),
                    color = accentDim,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .testTag("load_deck_${tagSuffix}_button"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (deck.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = accent,
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LibraryMusic,
                                    contentDescription = "Load track into Deck ${deck.id.name}",
                                    tint = accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (deck.track == null) "LOAD" else "SWAP",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = accent,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Interactive Full-Track Overview Waveform
        OverviewWaveform(
            deck = deck,
            onSeek = onSeek,
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
        )

        // 2b. VirtualDJ Per-Deck FX Rack Strip (Echo / Flanger / Gate / Bitcrush + Depth)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(VoidBase)
                .border(1.dp, if (deck.fxType != DeckFxType.NONE) accent.copy(alpha = 0.65f) else BorderSubtle, RoundedCornerShape(7.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "FX",
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = if (deck.fxType != DeckFxType.NONE) accent else InkMuted,
            )
            DeckFxChoices.forEach { fx ->
                val active = deck.fxType == fx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (active) accentDim else SurfaceStrip)
                        .border(1.dp, if (active) accent else BorderSubtle, RoundedCornerShape(5.dp))
                        .clickable { onFxTap(fx) }
                        .padding(vertical = 6.dp)
                        .testTag("fx_${fx.name.lowercase()}_deck_${tagSuffix}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = fx.label,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = if (active) accent else InkSecondary,
                    )
                }
            }
            if (deck.fxType != DeckFxType.NONE) {
                Slider(
                    value = deck.fxDepth,
                    onValueChange = onFxDepthChange,
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = BorderHairline,
                    ),
                    modifier = Modifier
                        .width(72.dp)
                        .height(32.dp)
                        .testTag("fx_depth_deck_${tagSuffix}"),
                )
            }
        }

        // 3. Center Platter + Tempo Fader (mirrored layout like real Inpulse 200 Mk2!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (pitchLeftSide) {
                TempoFaderColumn(
                    deck = deck,
                    accent = accent,
                    showBeatmatchGuide = showBeatmatchGuide,
                    onPitchChange = onPitchChange,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                JogWheel(
                    deckId = deck.id,
                    effectiveBpm = deck.effectiveBpm,
                    hasTrack = deck.track != null,
                    angleDegrees = deck.platterAngleDegrees,
                    progress = deck.progress,
                    isPlaying = deck.isPlaying,
                    isScratching = deck.isScratching,
                    isVinylMode = deck.isVinylMode,
                    beatAlignGuide = deck.beatAlignGuide,
                    showBeatmatchGuide = showBeatmatchGuide,
                    onTouchStart = onJogTouchStart,
                    onDragDeltaRad = onJogDragDelta,
                    onTouchEnd = onJogTouchEnd,
                )
            }

            if (!pitchLeftSide) {
                TempoFaderColumn(
                    deck = deck,
                    accent = accent,
                    showBeatmatchGuide = showBeatmatchGuide,
                    onPitchChange = onPitchChange,
                )
            }
        }

        // 4. Transport Controls: CUE | PLAY/PAUSE | SYNC | VINYL
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // CUE button
            Surface(
                onClick = onTriggerCue,
                shape = RoundedCornerShape(8.dp),
                color = if (!deck.isPlaying) LedGoldDim else SurfaceControl,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(1.5.dp, LedGold, RoundedCornerShape(8.dp))
                    .testTag("cue_deck_${tagSuffix}_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "CUE",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 1.sp,
                        color = LedGold,
                    )
                }
            }

            // PLAY / PAUSE primary button
            Surface(
                onClick = onTogglePlay,
                shape = RoundedCornerShape(8.dp),
                color = if (deck.isPlaying) LedGreen else SurfaceControl,
                modifier = Modifier
                    .weight(1.35f)
                    .height(48.dp)
                    .border(1.5.dp, if (deck.isPlaying) LedGreen else accent, RoundedCornerShape(8.dp))
                    .testTag("play_deck_${tagSuffix}_button"),
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (deck.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (deck.isPlaying) "Pause Deck ${deck.id.name}" else "Play Deck ${deck.id.name}",
                        tint = if (deck.isPlaying) InkOnAccent else InkPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (deck.isPlaying) "PAUSE" else "PLAY",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 0.8.sp,
                        color = if (deck.isPlaying) InkOnAccent else InkPrimary,
                    )
                }
            }

            // SYNC button
            Surface(
                onClick = onSync,
                shape = RoundedCornerShape(8.dp),
                color = if (deck.isSynced || deck.tempoGuide == GuideDirection.LOCKED) LedGreenDim else SurfaceControl,
                modifier = Modifier
                    .weight(0.95f)
                    .height(48.dp)
                    .border(
                        1.dp,
                        if (deck.isSynced || deck.tempoGuide == GuideDirection.LOCKED) LedGreen else BorderHairline,
                        RoundedCornerShape(8.dp),
                    )
                    .testTag("sync_deck_${tagSuffix}_button"),
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = "Sync Deck ${deck.id.name}",
                        tint = if (deck.isSynced || deck.tempoGuide == GuideDirection.LOCKED) LedGreen else InkSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "SYNC",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (deck.isSynced || deck.tempoGuide == GuideDirection.LOCKED) LedGreen else InkPrimary,
                    )
                }
            }

            // VINYL toggle
            Surface(
                onClick = onToggleVinyl,
                shape = RoundedCornerShape(8.dp),
                color = if (deck.isVinylMode) accentDim else SurfaceControl,
                modifier = Modifier
                    .weight(0.85f)
                    .height(48.dp)
                    .border(1.dp, if (deck.isVinylMode) accent else BorderHairline, RoundedCornerShape(8.dp))
                    .testTag("vinyl_deck_${tagSuffix}_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (deck.isVinylMode) "VINYL" else "BEND",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (deck.isVinylMode) accent else InkSecondary,
                    )
                }
            }
        }

        // 5. Performance Pads Mode Selector + 4 Hardware Pads
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(VoidBase)
                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                PadMode.entries.forEach { mode ->
                    val selected = deck.padMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (selected) accentDim else SurfaceStrip)
                            .border(1.dp, if (selected) accent else BorderSubtle, RoundedCornerShape(5.dp))
                            .clickable { onPadModeChange(mode) }
                            .padding(horizontal = 1.dp, vertical = 5.dp)
                            .testTag("pad_mode_${mode.name.lowercase()}_deck_${tagSuffix}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            color = if (selected) accent else InkMuted,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (slot in 0 until 4) {
                    PerformancePadCell(
                        deck = deck,
                        slot = slot,
                        accent = accent,
                        activeSamplerFlash = activeSamplerFlash,
                        samplerLabel = samplerLabels.getOrElse(slot) { "PAD ${slot + 1}" },
                        isCustomSample = customSamplerSlots.contains(slot),
                        onHotCueTap = { onHotCueTap(slot) },
                        onHotCueLongPress = { onHotCueLongPress(slot) },
                        onLoopTap = { onLoopTap(AutoLoopBeats[slot]) },
                        onBeatRollPress = { onBeatRollPress(BeatRollBeats[slot]) },
                        onBeatRollRelease = onBeatRollRelease,
                        onSlicePress = { onSlicePress(slot) },
                        onSliceRelease = onSliceRelease,
                        onStemTap = { onStemTap(slot) },
                        onBeatJumpTap = { onBeatJumpTap(BeatJumpValues[slot]) },
                        onSamplerTap = { onSamplerTap(slot) },
                        onSamplerLongPress = { onSamplerLongPress(slot) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TempoFaderColumn(
    deck: DeckState,
    accent: Color,
    showBeatmatchGuide: Boolean,
    onPitchChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(50.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceStrip)
            .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.ArrowDropUp,
            contentDescription = "Tempo up guide",
            tint = if (showBeatmatchGuide && deck.tempoGuide == GuideDirection.UP_OR_RIGHT) LedGold else InkMuted.copy(alpha = 0.25f),
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = deck.pitchRange.label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.sp,
            color = InkMuted,
        )
        VerticalFader(
            value = ((deck.pitchNormalized + 1f) / 2f).coerceIn(0f, 1f),
            accentColor = if (deck.tempoGuide == GuideDirection.LOCKED && showBeatmatchGuide) LedGreen else accent,
            description = "Deck ${deck.id.name} tempo fader",
            resetValue = 0.5f,
            centerDetent = true,
            onValueChange = { onPitchChange((it * 2f) - 1f) },
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Filled.ArrowDropDown,
            contentDescription = "Tempo down guide",
            tint = if (showBeatmatchGuide && deck.tempoGuide == GuideDirection.DOWN_OR_LEFT) LedGold else InkMuted.copy(alpha = 0.25f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PerformancePadCell(
    deck: DeckState,
    slot: Int,
    accent: Color,
    activeSamplerFlash: Int?,
    samplerLabel: String,
    isCustomSample: Boolean,
    onHotCueTap: () -> Unit,
    onHotCueLongPress: () -> Unit,
    onLoopTap: () -> Unit,
    onBeatRollPress: () -> Unit,
    onBeatRollRelease: () -> Unit,
    onSlicePress: () -> Unit,
    onSliceRelease: () -> Unit,
    onStemTap: () -> Unit,
    onBeatJumpTap: () -> Unit,
    onSamplerTap: () -> Unit,
    onSamplerLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val deckTag = deck.id.name.lowercase()
    when (deck.padMode) {
        PadMode.HOT_CUE -> {
            val cue = deck.hotCues[slot]
            val c = HotCuePadColors[slot]
            Box(
                modifier = modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (cue != null) c.copy(alpha = 0.22f) else SurfaceControl)
                    .border(1.5.dp, if (cue != null) c else BorderHairline, RoundedCornerShape(7.dp))
                    .combinedClickable(onClick = onHotCueTap, onLongClick = onHotCueLongPress),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "C${slot + 1}",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (cue != null) c else InkSecondary,
                    )
                    Text(
                        text = if (cue != null && deck.sampleRate > 0) {
                            formatTime((cue.samplePosition * 1000L) / deck.sampleRate)
                        } else "SET",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        color = if (cue != null) InkPrimary else InkMuted,
                    )
                }
            }
        }
        PadMode.AUTO_LOOP -> {
            val beats = AutoLoopBeats[slot]
            val active = deck.loopActive && deck.loopBeats == beats
            Box(
                modifier = modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) LedGreenDim else SurfaceControl)
                    .border(1.5.dp, if (active) LedGreen else BorderHairline, RoundedCornerShape(7.dp))
                    .clickable(onClick = onLoopTap),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${beats.toInt()}",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (active) LedGreen else InkPrimary,
                    )
                    Text(
                        text = if (active) "ON" else "BEAT",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        color = if (active) LedGreen else InkMuted,
                    )
                }
            }
        }
        PadMode.BEAT_ROLL -> {
            val beats = BeatRollBeats[slot]
            val held = deck.activeRollBeats == beats
            Box(
                modifier = modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (held) LedRed.copy(alpha = 0.28f) else SurfaceControl)
                    .border(1.5.dp, if (held) LedRed else LedGold.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                    .pointerInput(deck.id, beats) {
                        detectTapGestures(
                            onPress = {
                                onBeatRollPress()
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    onBeatRollRelease()
                                }
                            },
                        )
                    }
                    .testTag("roll_pad_${slot}_deck_${deckTag}"),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = BeatRollLabels[slot],
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (held) LedRed else LedGold,
                    )
                    Text(
                        text = if (held) "ROLL" else "HOLD",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.sp,
                        color = if (held) InkPrimary else InkMuted,
                    )
                }
            }
        }
        PadMode.SLICER -> {
            val isCurrentBeat = deck.track != null && deck.slicerCurrentBeat == slot
            val isHeld = deck.slicerHeldSlice == slot
            val bg = when {
                isHeld -> accent.copy(alpha = 0.35f)
                isCurrentBeat -> LedGreenDim
                else -> SurfaceControl
            }
            val borderColor = when {
                isHeld -> accent
                isCurrentBeat -> LedGreen
                else -> BorderHairline
            }
            Box(
                modifier = modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(bg)
                    .border(1.5.dp, borderColor, RoundedCornerShape(7.dp))
                    .pointerInput(deck.id, slot) {
                        detectTapGestures(
                            onPress = {
                                onSlicePress()
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    onSliceRelease()
                                }
                            },
                        )
                    }
                    .testTag("slice_pad_${slot}_deck_${deckTag}"),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "S${slot + 1}",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = when {
                            isHeld -> accent
                            isCurrentBeat -> LedGreen
                            else -> InkPrimary
                        },
                    )
                    Text(
                        text = when {
                            isHeld -> "LOOP"
                            isCurrentBeat -> "NOW"
                            else -> "BEAT"
                        },
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.sp,
                        color = if (isCurrentBeat || isHeld) InkPrimary else InkMuted,
                    )
                }
            }
        }
        PadMode.STEMS -> {
            val isOn = when (slot) {
                0 -> deck.stemVocalOn
                1 -> deck.stemInstrOn
                2 -> deck.stemBassOn
                else -> deck.stemDrumsOn
            }
            val c = StemColors[slot]
            Box(
                modifier = modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (isOn) c.copy(alpha = 0.22f) else VoidBase)
                    .border(1.5.dp, if (isOn) c else LedRed.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                    .clickable(onClick = onStemTap),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = StemLabels[slot],
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (isOn) c else InkMuted,
                    )
                    Text(
                        text = if (isOn) "ON" else "MUTE",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.sp,
                        color = if (isOn) InkPrimary else LedRed,
                    )
                }
            }
        }
        PadMode.BEAT_JUMP -> {
            Box(
                modifier = modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(SurfaceControl)
                    .border(1.5.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                    .clickable(onClick = onBeatJumpTap),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = BeatJumpLabels[slot],
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = accent,
                    )
                    Text(
                        text = "JUMP",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.sp,
                        color = InkMuted,
                    )
                }
            }
        }
        PadMode.SAMPLER -> {
            val flashing = activeSamplerFlash == slot
            val borderClr = when {
                flashing -> accent
                isCustomSample -> LedGold
                else -> BorderHairline
            }
            Box(
                modifier = modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (flashing) accent.copy(alpha = 0.45f) else SurfaceControl)
                    .border(1.5.dp, borderClr, RoundedCornerShape(7.dp))
                    .combinedClickable(onClick = onSamplerTap, onLongClick = onSamplerLongPress)
                    .testTag("sampler_pad_${slot}_deck_${deckTag}"),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = samplerLabel,
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = when {
                            flashing -> InkPrimary
                            isCustomSample -> LedGold
                            else -> accent
                        },
                    )
                    Text(
                        text = if (isCustomSample) "CUSTOM" else "HOLD LOAD",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 7.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = if (isCustomSample) LedGold.copy(alpha = 0.85f) else InkMuted,
                    )
                }
            }
        }
    }
}

fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}
