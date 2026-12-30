package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FiberManualRecord
import com.example.audio.CamelotHelper
import com.example.audio.DeckId
import com.example.ui.components.DeckPanel
import com.example.ui.components.MixerStrip
import com.example.ui.components.RollingBeatgridWaveform
import com.example.ui.components.formatTime
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DeckACyan
import com.example.ui.theme.DeckACyanDim
import com.example.ui.theme.DeckBAmber
import com.example.ui.theme.DeckBAmberDim
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LedGold
import com.example.ui.theme.LedGoldDim
import com.example.ui.theme.LedGreen
import com.example.ui.theme.LedGreenDim
import com.example.ui.theme.LedRed
import com.example.ui.theme.LedRedDim
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDeck
import com.example.ui.theme.SurfaceStrip
import com.example.ui.theme.VoidBase
import com.example.viewmodel.ActiveOverlay
import com.example.viewmodel.DjUiState
import com.example.viewmodel.DjViewModel

@Composable
fun ConsoleScreen(
    state: DjUiState,
    viewModel: DjViewModel,
    onPickAudioFile: () -> Unit,
    onPickSamplerFile: (Int) -> Unit = {},
) {
    var compactTab by remember { mutableIntStateOf(0) } // 0 = Deck A, 1 = Mixer, 2 = Deck B

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBase)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // 1. Hardware Header Bar
            ConsoleTopBar(
                state = state,
                onToggleRecord = viewModel::toggleRecording,
                onTriggerAutomix = viewModel::triggerAutomixTransition,
                onOpenMidiHub = { viewModel.setOverlay(ActiveOverlay.MIDI_HUB) },
                onOpenLibrary = { viewModel.setOverlay(ActiveOverlay.LIBRARY) },
                onOpenSettings = { viewModel.setOverlay(ActiveOverlay.SETTINGS) },
            )

            // Transient toast banner (e.g., "Mapped Deck A Play" / "Added track to crate")
            AnimatedVisibility(visible = state.statusBanner != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LedGreenDim)
                        .border(1.dp, LedGreen, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = state.statusBanner.orEmpty(),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = LedGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = viewModel::clearBanner) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss message", tint = LedGreen, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // 2. Synced Dual-Deck Zoomed Beatgrid Waveforms (edge-to-edge on Redmi Pad SE!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, BorderHairline, RoundedCornerShape(10.dp)),
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    RollingBeatgridWaveform(deck = state.deckA)
                    Text(
                        text = "A · ${String.format(java.util.Locale.US, "%.1f BPM", state.deckA.effectiveBpm)}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeckACyan,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .background(VoidBase.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp),
                    )
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    RollingBeatgridWaveform(deck = state.deckB)
                    Text(
                        text = "B · ${String.format(java.util.Locale.US, "%.1f BPM", state.deckB.effectiveBpm)}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = DeckBAmber,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .background(VoidBase.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp),
                    )
                }
            }

            // 3. Adaptive Main Console Body
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val isTabletWide = maxWidth >= 780.dp
                if (isTabletWide) {
                    // Redmi Pad SE 11" Landscape Pro Layout: Deck A | Center Mixer | Deck B
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DeckPanel(
                            deck = state.deckA,
                            showBeatmatchGuide = state.beatmatchGuideEnabled,
                            activeSamplerFlash = state.activeSamplerFlash,
                            samplerLabels = state.samplerLabels,
                            customSamplerSlots = state.customSamplerSlots,
                            onOpenLoadCrate = { viewModel.openLibraryForDeck(DeckId.A) },
                            onEjectTrack = { viewModel.ejectTrack(DeckId.A) },
                            onTogglePlay = { viewModel.togglePlay(DeckId.A) },
                            onTriggerCue = { viewModel.triggerCue(DeckId.A) },
                            onSync = { viewModel.syncDeck(DeckId.A) },
                            onToggleVinyl = { viewModel.toggleVinylMode(DeckId.A) },
                            onSeek = { viewModel.seekNormalized(DeckId.A, it) },
                            onJogTouchStart = { viewModel.onJogTouchStart(DeckId.A) },
                            onJogDragDelta = { viewModel.onJogDragDelta(DeckId.A, it) },
                            onJogTouchEnd = { viewModel.onJogTouchEnd(DeckId.A) },
                            onPitchChange = { viewModel.setPitch(DeckId.A, it) },
                            onPadModeChange = { viewModel.setPadMode(DeckId.A, it) },
                            onHotCueTap = { viewModel.triggerHotCue(DeckId.A, it) },
                            onHotCueLongPress = { viewModel.clearHotCue(DeckId.A, it) },
                            onLoopTap = { viewModel.toggleAutoLoop(DeckId.A, it) },
                            onBeatRollPress = { viewModel.startBeatRoll(DeckId.A, it) },
                            onBeatRollRelease = { viewModel.stopBeatRoll(DeckId.A) },
                            onSlicePress = { viewModel.startSlice(DeckId.A, it) },
                            onSliceRelease = { viewModel.stopSlice(DeckId.A) },
                            onStemTap = { viewModel.toggleStem(DeckId.A, it) },
                            onBeatJumpTap = { viewModel.beatJump(DeckId.A, it) },
                            onFxTap = { viewModel.setDeckFx(DeckId.A, it) },
                            onFxDepthChange = { viewModel.setDeckFxDepth(DeckId.A, it) },
                            onSamplerTap = { viewModel.triggerSamplerPad(it) },
                            onSamplerLongPress = onPickSamplerFile,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )

                        MixerStrip(
                            deckA = state.deckA,
                            deckB = state.deckB,
                            crossfader = state.crossfader,
                            masterGain = state.masterGain,
                            masterVuL = state.masterVuL,
                            masterVuR = state.masterVuR,
                            masterPeakL = state.masterPeakL,
                            masterPeakR = state.masterPeakR,
                            masterClipping = state.masterClipping,
                            masterCueMonitoring = state.masterCueMonitoring,
                            onGainChange = viewModel::setGain,
                            onEqHighChange = viewModel::setEqHigh,
                            onEqMidChange = viewModel::setEqMid,
                            onEqLowChange = viewModel::setEqLow,
                            onFilterChange = viewModel::setFilter,
                            onVolumeChange = viewModel::setVolume,
                            onTogglePfl = viewModel::toggleCueMonitoring,
                            onToggleMasterPfl = viewModel::toggleMasterCueMonitoring,
                            onCrossfaderChange = viewModel::setCrossfader,
                            onMasterGainChange = viewModel::setMasterGain,
                            modifier = Modifier.width(264.dp).fillMaxHeight(),
                        )

                        DeckPanel(
                            deck = state.deckB,
                            showBeatmatchGuide = state.beatmatchGuideEnabled,
                            activeSamplerFlash = state.activeSamplerFlash,
                            samplerLabels = state.samplerLabels,
                            customSamplerSlots = state.customSamplerSlots,
                            onOpenLoadCrate = { viewModel.openLibraryForDeck(DeckId.B) },
                            onEjectTrack = { viewModel.ejectTrack(DeckId.B) },
                            onTogglePlay = { viewModel.togglePlay(DeckId.B) },
                            onTriggerCue = { viewModel.triggerCue(DeckId.B) },
                            onSync = { viewModel.syncDeck(DeckId.B) },
                            onToggleVinyl = { viewModel.toggleVinylMode(DeckId.B) },
                            onSeek = { viewModel.seekNormalized(DeckId.B, it) },
                            onJogTouchStart = { viewModel.onJogTouchStart(DeckId.B) },
                            onJogDragDelta = { viewModel.onJogDragDelta(DeckId.B, it) },
                            onJogTouchEnd = { viewModel.onJogTouchEnd(DeckId.B) },
                            onPitchChange = { viewModel.setPitch(DeckId.B, it) },
                            onPadModeChange = { viewModel.setPadMode(DeckId.B, it) },
                            onHotCueTap = { viewModel.triggerHotCue(DeckId.B, it) },
                            onHotCueLongPress = { viewModel.clearHotCue(DeckId.B, it) },
                            onLoopTap = { viewModel.toggleAutoLoop(DeckId.B, it) },
                            onBeatRollPress = { viewModel.startBeatRoll(DeckId.B, it) },
                            onBeatRollRelease = { viewModel.stopBeatRoll(DeckId.B) },
                            onSlicePress = { viewModel.startSlice(DeckId.B, it) },
                            onSliceRelease = { viewModel.stopSlice(DeckId.B) },
                            onStemTap = { viewModel.toggleStem(DeckId.B, it) },
                            onBeatJumpTap = { viewModel.beatJump(DeckId.B, it) },
                            onFxTap = { viewModel.setDeckFx(DeckId.B, it) },
                            onFxDepthChange = { viewModel.setDeckFxDepth(DeckId.B, it) },
                            onSamplerTap = { viewModel.triggerSamplerPad(it) },
                            onSamplerLongPress = onPickSamplerFile,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                } else {
                    // Compact / Portrait Layout (also handles split-screen gracefully)
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceDeck)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf("DECK A" to DeckACyan, "MIXER" to InkPrimary, "DECK B" to DeckBAmber)
                                .forEachIndexed { idx, (label, col) ->
                                    val selected = compactTab == idx
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (selected) SurfaceControl else VoidBase)
                                            .border(1.dp, if (selected) col else BorderSubtle, RoundedCornerShape(7.dp))
                                            .clickable { compactTab = idx },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            fontFamily = SpaceGroteskFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (selected) col else InkSecondary,
                                        )
                                    }
                                }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (compactTab) {
                                0 -> DeckPanel(
                                    deck = state.deckA,
                                    showBeatmatchGuide = state.beatmatchGuideEnabled,
                                    activeSamplerFlash = state.activeSamplerFlash,
                                    samplerLabels = state.samplerLabels,
                                    customSamplerSlots = state.customSamplerSlots,
                                    onOpenLoadCrate = { viewModel.openLibraryForDeck(DeckId.A) },
                                    onEjectTrack = { viewModel.ejectTrack(DeckId.A) },
                                    onTogglePlay = { viewModel.togglePlay(DeckId.A) },
                                    onTriggerCue = { viewModel.triggerCue(DeckId.A) },
                                    onSync = { viewModel.syncDeck(DeckId.A) },
                                    onToggleVinyl = { viewModel.toggleVinylMode(DeckId.A) },
                                    onSeek = { viewModel.seekNormalized(DeckId.A, it) },
                                    onJogTouchStart = { viewModel.onJogTouchStart(DeckId.A) },
                                    onJogDragDelta = { viewModel.onJogDragDelta(DeckId.A, it) },
                                    onJogTouchEnd = { viewModel.onJogTouchEnd(DeckId.A) },
                                    onPitchChange = { viewModel.setPitch(DeckId.A, it) },
                                    onPadModeChange = { viewModel.setPadMode(DeckId.A, it) },
                                    onHotCueTap = { viewModel.triggerHotCue(DeckId.A, it) },
                                    onHotCueLongPress = { viewModel.clearHotCue(DeckId.A, it) },
                                    onLoopTap = { viewModel.toggleAutoLoop(DeckId.A, it) },
                                    onBeatRollPress = { viewModel.startBeatRoll(DeckId.A, it) },
                                    onBeatRollRelease = { viewModel.stopBeatRoll(DeckId.A) },
                                    onSlicePress = { viewModel.startSlice(DeckId.A, it) },
                                    onSliceRelease = { viewModel.stopSlice(DeckId.A) },
                                    onStemTap = { viewModel.toggleStem(DeckId.A, it) },
                                    onBeatJumpTap = { viewModel.beatJump(DeckId.A, it) },
                                    onFxTap = { viewModel.setDeckFx(DeckId.A, it) },
                                    onFxDepthChange = { viewModel.setDeckFxDepth(DeckId.A, it) },
                                    onSamplerTap = { viewModel.triggerSamplerPad(it) },
                                    onSamplerLongPress = onPickSamplerFile,
                                )
                                1 -> MixerStrip(
                                    deckA = state.deckA,
                                    deckB = state.deckB,
                                    crossfader = state.crossfader,
                                    masterGain = state.masterGain,
                                    masterVuL = state.masterVuL,
                                    masterVuR = state.masterVuR,
                                    masterPeakL = state.masterPeakL,
                                    masterPeakR = state.masterPeakR,
                                    masterClipping = state.masterClipping,
                                    masterCueMonitoring = state.masterCueMonitoring,
                                    onGainChange = viewModel::setGain,
                                    onEqHighChange = viewModel::setEqHigh,
                                    onEqMidChange = viewModel::setEqMid,
                                    onEqLowChange = viewModel::setEqLow,
                                    onFilterChange = viewModel::setFilter,
                                    onVolumeChange = viewModel::setVolume,
                                    onTogglePfl = viewModel::toggleCueMonitoring,
                                    onToggleMasterPfl = viewModel::toggleMasterCueMonitoring,
                                    onCrossfaderChange = viewModel::setCrossfader,
                                    onMasterGainChange = viewModel::setMasterGain,
                                )
                                else -> DeckPanel(
                                    deck = state.deckB,
                                    showBeatmatchGuide = state.beatmatchGuideEnabled,
                                    activeSamplerFlash = state.activeSamplerFlash,
                                    samplerLabels = state.samplerLabels,
                                    customSamplerSlots = state.customSamplerSlots,
                                    onOpenLoadCrate = { viewModel.openLibraryForDeck(DeckId.B) },
                                    onEjectTrack = { viewModel.ejectTrack(DeckId.B) },
                                    onTogglePlay = { viewModel.togglePlay(DeckId.B) },
                                    onTriggerCue = { viewModel.triggerCue(DeckId.B) },
                                    onSync = { viewModel.syncDeck(DeckId.B) },
                                    onToggleVinyl = { viewModel.toggleVinylMode(DeckId.B) },
                                    onSeek = { viewModel.seekNormalized(DeckId.B, it) },
                                    onJogTouchStart = { viewModel.onJogTouchStart(DeckId.B) },
                                    onJogDragDelta = { viewModel.onJogDragDelta(DeckId.B, it) },
                                    onJogTouchEnd = { viewModel.onJogTouchEnd(DeckId.B) },
                                    onPitchChange = { viewModel.setPitch(DeckId.B, it) },
                                    onPadModeChange = { viewModel.setPadMode(DeckId.B, it) },
                                    onHotCueTap = { viewModel.triggerHotCue(DeckId.B, it) },
                                    onHotCueLongPress = { viewModel.clearHotCue(DeckId.B, it) },
                                    onLoopTap = { viewModel.toggleAutoLoop(DeckId.B, it) },
                                    onBeatRollPress = { viewModel.startBeatRoll(DeckId.B, it) },
                                    onBeatRollRelease = { viewModel.stopBeatRoll(DeckId.B) },
                                    onSlicePress = { viewModel.startSlice(DeckId.B, it) },
                                    onSliceRelease = { viewModel.stopSlice(DeckId.B) },
                                    onStemTap = { viewModel.toggleStem(DeckId.B, it) },
                                    onBeatJumpTap = { viewModel.beatJump(DeckId.B, it) },
                                    onFxTap = { viewModel.setDeckFx(DeckId.B, it) },
                                    onFxDepthChange = { viewModel.setDeckFxDepth(DeckId.B, it) },
                                    onSamplerTap = { viewModel.triggerSamplerPad(it) },
                                    onSamplerLongPress = onPickSamplerFile,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Overlay sheets (Crate Library, Hercules MIDI Hub, Settings)
        when (state.overlay) {
            ActiveOverlay.LIBRARY -> LibraryOverlay(
                state = state,
                onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
                onSearchChange = viewModel::setSearchQuery,
                onImportAudio = onPickAudioFile,
                onLoadDeck = { deckId, track ->
                    viewModel.loadTrack(deckId, track)
                    viewModel.setOverlay(ActiveOverlay.NONE)
                },
                onDeleteTrack = viewModel::removeLocalTrack,
                onTogglePlayRecording = viewModel::togglePlayRecording,
                onShareRecording = viewModel::shareRecording,
                onDeleteRecording = viewModel::deleteRecording,
            )
            ActiveOverlay.MIDI_HUB -> ControllerMidiOverlay(
                state = state,
                onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
                onRescan = viewModel::rescanMidi,
                onConnect = viewModel::connectMidiDevice,
                onDisconnect = viewModel::disconnectMidi,
                onToggleShiftLatch = viewModel::toggleShiftLatch,
                onSyncLeds = viewModel::syncAllControllerLeds,
                onJogSensitivityChange = viewModel::setJogSensitivity,
                onStartLearn = viewModel::startMidiLearn,
                onCancelLearn = viewModel::cancelMidiLearn,
                onResetMappings = viewModel::resetMidiMappings,
            )
            ActiveOverlay.SETTINGS -> SettingsOverlay(
                state = state,
                onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
                onCurveChange = viewModel::setCrossfaderCurve,
                onPitchRangeChange = viewModel::setPitchRange,
                onBufferPresetChange = viewModel::setAudioBufferPreset,
                onHeadphoneModeChange = viewModel::setHeadphoneOutputMode,
                onHeadphoneGainChange = viewModel::setHeadphoneGain,
                onHeadphoneMixChange = viewModel::setHeadphoneMix,
                onJogSensitivityChange = viewModel::setJogSensitivity,
                onInvertMidiJogChange = viewModel::setInvertMidiJog,
                onLimiterChange = viewModel::setLimiterEnabled,
                onBeatmatchGuideChange = viewModel::setBeatmatchGuideEnabled,
                onResetSamplers = { (0 until 4).forEach { viewModel.resetSamplerSlot(it) } },
            )
            ActiveOverlay.NONE -> Unit
        }
    }
}

@Composable
private fun ConsoleTopBar(
    state: DjUiState,
    onToggleRecord: () -> Unit,
    onTriggerAutomix: () -> Unit,
    onOpenMidiHub: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val connected = state.midiState.connectedDevice != null
    val keyMatched = CamelotHelper.isHarmonicMatch(state.deckA.track?.musicalKey, state.deckB.track?.musicalKey)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceStrip)
            .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.GraphicEq,
            contentDescription = null,
            tint = DeckACyan,
            modifier = Modifier.size(20.dp),
        )
        Column(verticalArrangement = Arrangement.Center) {
            Text(
                text = "ABHIJEET",
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                letterSpacing = 1.2.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                softWrap = false,
                color = InkPrimary,
            )
            Text(
                text = "INPULSE DECK",
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 8.sp,
                letterSpacing = 0.8.sp,
                lineHeight = 9.sp,
                maxLines = 1,
                softWrap = false,
                color = DeckACyan,
            )
        }

        val bpmDelta = kotlin.math.abs(state.deckA.effectiveBpm - state.deckB.effectiveBpm)
        val bothLoaded = state.deckA.track != null && state.deckB.track != null
        val locked = bothLoaded && bpmDelta < 0.25f

        Spacer(Modifier.weight(1f))

        if (state.isShiftActive) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(LedGoldDim)
                    .border(1.dp, LedGold, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "SHIFT",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = LedGold,
                )
            }
        }

        if (bothLoaded) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (locked) LedGreenDim else SurfaceControl)
                    .border(1.dp, if (locked) LedGreen else BorderSubtle, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 5.dp),
            ) {
                Text(
                    text = if (locked) "LOCKED" else String.format(java.util.Locale.US, "Δ%.1f", bpmDelta),
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = if (locked) LedGreen else InkSecondary,
                )
            }
            if (keyMatched) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(LedGreenDim)
                        .border(1.dp, LedGreen, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "KEY OK",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = LedGreen,
                    )
                }
            }
        }

        // VirtualDJ Automix Smart Transition Button
        Surface(
            onClick = onTriggerAutomix,
            shape = RoundedCornerShape(8.dp),
            color = if (state.isAutomixing) LedGoldDim else SurfaceControl,
            modifier = Modifier
                .border(1.dp, if (state.isAutomixing) LedGold else BorderHairline, RoundedCornerShape(8.dp))
                .testTag("automix_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Start Automix transition",
                    tint = if (state.isAutomixing) LedGold else InkSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (state.isAutomixing) "MIXING" else "AUTO",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = if (state.isAutomixing) LedGold else InkPrimary,
                )
            }
        }

        // VirtualDJ Live WAV Mix Recorder Button
        Surface(
            onClick = onToggleRecord,
            shape = RoundedCornerShape(8.dp),
            color = if (state.isRecording) LedRedDim else SurfaceControl,
            modifier = Modifier
                .border(1.dp, if (state.isRecording) LedRed else BorderHairline, RoundedCornerShape(8.dp))
                .testTag("record_mix_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.FiberManualRecord,
                    contentDescription = if (state.isRecording) "Stop recording mix" else "Record master mix",
                    tint = if (state.isRecording) LedRed else InkMuted,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (state.isRecording) formatTime(state.recordingMs) else "REC",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = if (state.isRecording) LedRed else InkPrimary,
                )
            }
        }

        // USB MIDI Status Pill — opens Hercules Inpulse 200 Mk2 Hub
        Surface(
            onClick = onOpenMidiHub,
            shape = RoundedCornerShape(8.dp),
            color = if (connected) LedGreenDim else SurfaceControl,
            modifier = Modifier
                .border(1.dp, if (connected) LedGreen else BorderHairline, RoundedCornerShape(8.dp))
                .testTag("midi_hub_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (connected) LedGreen else InkMuted),
                )
                Icon(
                    imageVector = Icons.Filled.Usb,
                    contentDescription = "Hercules MIDI controller settings",
                    tint = if (connected) LedGreen else InkSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = state.midiState.connectedDevice?.name?.take(18) ?: "MIDI · Mk2",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = if (connected) LedGreen else InkPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Crate Library Button
        Surface(
            onClick = onOpenLibrary,
            shape = RoundedCornerShape(8.dp),
            color = DeckACyanDim,
            modifier = Modifier
                .border(1.dp, DeckACyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                .testTag("crate_library_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.LibraryMusic,
                    contentDescription = "Open track crate",
                    tint = DeckACyan,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "CRATE (${state.tracks.size})",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = DeckACyan,
                )
            }
        }

        // Settings Icon Button (48dp touch target preserved)
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("settings_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = "Audio and controller settings",
                tint = InkSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
