package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AudioBufferPreset
import com.example.audio.CrossfaderCurve
import com.example.audio.HeadphoneOutputMode
import com.example.audio.PitchRange
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DeckACyan
import com.example.ui.theme.DeckACyanDim
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkOnAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LedGold
import com.example.ui.theme.LedGreen
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDeck
import com.example.ui.theme.SurfaceStrip
import com.example.ui.theme.VoidBase
import com.example.viewmodel.DjUiState
import java.util.Locale

@Composable
fun SettingsOverlay(
    state: DjUiState,
    onDismiss: () -> Unit,
    onCurveChange: (CrossfaderCurve) -> Unit,
    onPitchRangeChange: (PitchRange) -> Unit,
    onBufferPresetChange: (AudioBufferPreset) -> Unit,
    onHeadphoneModeChange: (HeadphoneOutputMode) -> Unit,
    onHeadphoneGainChange: (Float) -> Unit,
    onHeadphoneMixChange: (Float) -> Unit,
    onJogSensitivityChange: (Float) -> Unit,
    onInvertMidiJogChange: (Boolean) -> Unit,
    onLimiterChange: (Boolean) -> Unit,
    onBeatmatchGuideChange: (Boolean) -> Unit,
    onResetSamplers: () -> Unit = {},
) {
    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(onClick = onDismiss)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .heightIn(max = 600.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceDeck)
                .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
                .clickable(enabled = false) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "AUDIO & CONTROLLER SETTINGS",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = InkPrimary,
                )
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_settings_button")) {
                    Icon(Icons.Filled.Close, contentDescription = "Close settings", tint = InkSecondary)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Headphone Pre-Cue Output Routing (Master / Split L/R / USB 4-Ch)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(VoidBase)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "HEADPHONE OUTPUT ROUTING",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = InkSecondary,
                        )
                        Text(
                            text = "ACTIVE: ${state.activeHeadphoneMode.shortLabel}",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (state.activeHeadphoneMode == HeadphoneOutputMode.STEREO_MASTER) InkMuted else LedGreen,
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HeadphoneOutputMode.entries.forEach { mode ->
                            val active = state.headphoneOutputMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) DeckACyanDim else SurfaceStrip)
                                    .border(1.dp, if (active) DeckACyan else BorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { onHeadphoneModeChange(mode) }
                                    .testTag("hp_mode_${mode.name.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = mode.label,
                                    fontFamily = SpaceGroteskFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (active) DeckACyan else InkPrimary,
                                )
                            }
                        }
                    }

                    val usbInfo = if (state.usbAudioOutputs.isEmpty()) {
                        "No USB audio interface detected. Use Split L/R with a DJ Y-splitter cable on your tablet jack, or connect the Inpulse 200 Mk2 via USB-C OTG."
                    } else {
                        val first = state.usbAudioOutputs.first()
                        val chText = if (first.supportsQuad) "${first.maxChannels}ch (4-Ch ready)" else "${first.maxChannels}ch (Android stereo mode)"
                        "USB Audio: ${first.name} · $chText"
                    }
                    Text(
                        text = usbInfo,
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 11.sp,
                        color = if (state.usbAudioOutputs.any { it.supportsQuad }) LedGreen else InkMuted,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("CUE VOL", fontFamily = JetBrainsMonoFamily, fontSize = 9.sp, color = InkMuted)
                                Text(
                                    "${(state.headphoneGain * 100).toInt()}%",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LedGold,
                                )
                            }
                            Slider(
                                value = state.headphoneGain,
                                onValueChange = onHeadphoneGainChange,
                                colors = SliderDefaults.colors(
                                    thumbColor = LedGold,
                                    activeTrackColor = LedGold,
                                    inactiveTrackColor = BorderHairline,
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("hp_gain_slider"),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("CUE / MSTR", fontFamily = JetBrainsMonoFamily, fontSize = 9.sp, color = InkMuted)
                                Text(
                                    "${(state.headphoneMix * 100).toInt()}%",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DeckACyan,
                                )
                            }
                            Slider(
                                value = state.headphoneMix,
                                onValueChange = onHeadphoneMixChange,
                                colors = SliderDefaults.colors(
                                    thumbColor = DeckACyan,
                                    activeTrackColor = DeckACyan,
                                    inactiveTrackColor = BorderHairline,
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("hp_mix_slider"),
                            )
                        }
                    }
                }

                // Audio Buffer Size / Latency
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("AUDIO BUFFER / LATENCY", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkSecondary)
                        Text(
                            text = if (state.actualBufferFrames > 0) {
                                "${state.estimatedLatencyMs} ms · ${state.actualBufferFrames} frames"
                            } else state.bufferPreset.approxLatencyLabel,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = LedGreen,
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AudioBufferPreset.entries.forEach { preset ->
                            val active = state.bufferPreset == preset
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) DeckACyanDim else SurfaceStrip)
                                    .border(1.dp, if (active) DeckACyan else BorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { onBufferPresetChange(preset) }
                                    .testTag("buffer_preset_${preset.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = preset.label,
                                    fontFamily = SpaceGroteskFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (active) DeckACyan else InkPrimary,
                                )
                                Text(
                                    text = preset.approxLatencyLabel,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.sp,
                                    color = if (active) DeckACyan else InkMuted,
                                )
                            }
                        }
                    }
                }

                // Jog Wheel Sensitivity Slider
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(VoidBase)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Jog Wheel Sensitivity",
                            fontFamily = SpaceGroteskFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = InkPrimary,
                        )
                        Text(
                            text = String.format(Locale.US, "%.1fx", state.jogSensitivity),
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = DeckACyan,
                        )
                    }
                    Text(
                        text = "Applies to both the touchscreen platters and Hercules Inpulse 200 Mk2 jog wheels",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 11.sp,
                        color = InkSecondary,
                    )
                    Slider(
                        value = state.jogSensitivity,
                        onValueChange = onJogSensitivityChange,
                        valueRange = 0.4f..2.5f,
                        colors = SliderDefaults.colors(
                            thumbColor = DeckACyan,
                            activeTrackColor = DeckACyan,
                            inactiveTrackColor = BorderHairline,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("settings_jog_sensitivity_slider"),
                    )
                }

                // Crossfader Curve
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("CROSSFADER CURVE", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkSecondary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CrossfaderCurve.entries.forEach { curve ->
                            val active = state.crossfaderCurve == curve
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) DeckACyanDim else SurfaceStrip)
                                    .border(1.dp, if (active) DeckACyan else BorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { onCurveChange(curve) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = curve.label,
                                    fontFamily = SpaceGroteskFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = if (active) DeckACyan else InkPrimary,
                                )
                            }
                        }
                    }
                }

                // Pitch / Tempo Range
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("TEMPO FADER RANGE", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkSecondary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PitchRange.entries.forEach { range ->
                            val active = state.deckA.pitchRange == range
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) DeckACyanDim else SurfaceStrip)
                                    .border(1.dp, if (active) DeckACyan else BorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { onPitchRangeChange(range) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = range.label,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (active) DeckACyan else InkPrimary,
                                )
                            }
                        }
                    }
                }

                // Switches
                SettingToggleRow(
                    title = "Invert MIDI Jog Direction",
                    subtitle = "Flips clockwise/counter-clockwise scratch polarity for alternate USB controllers",
                    checked = state.invertMidiJog,
                    onCheckedChange = onInvertMidiJogChange,
                )

                SettingToggleRow(
                    title = "Beatmatch Guide Arrows",
                    subtitle = "Shows tempo & jog nudge arrows matching the Hercules Inpulse 200 Mk2 LEDs",
                    checked = state.beatmatchGuideEnabled,
                    onCheckedChange = onBeatmatchGuideChange,
                )

                SettingToggleRow(
                    title = "Master Soft Limiter",
                    subtitle = "Prevents harsh digital clipping when both decks play at full level",
                    checked = state.limiterEnabled,
                    onCheckedChange = onLimiterChange,
                )

                if (state.customSamplerSlots.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(VoidBase)
                            .border(1.dp, LedGold.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onResetSamplers)
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag("reset_custom_samplers_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reset Custom Sampler Pads",
                                fontFamily = SpaceGroteskFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = LedGold,
                            )
                            Text(
                                text = "Restore built-in Horn, Riser, Drop, and Clap FX (${state.customSamplerSlots.size} custom loaded)",
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 11.sp,
                                color = InkSecondary,
                            )
                        }
                        Text(
                            text = "RESET",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = LedGold,
                        )
                    }
                }

                // Brand Edition Footer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "ABHIJEET · INPULSE DECK",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.2.sp,
                        color = DeckACyan,
                    )
                    Text(
                        text = "Hercules DJControl Inpulse 200 Mk2 · Redmi Pad SE Edition",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        color = InkMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(VoidBase)
            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontFamily = SpaceGroteskFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = InkPrimary)
            Text(subtitle, fontFamily = SpaceGroteskFamily, fontSize = 11.sp, color = InkSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = InkOnAccent,
                checkedTrackColor = LedGreen,
                uncheckedThumbColor = InkSecondary,
                uncheckedTrackColor = SurfaceControl,
            ),
        )
    }
}
