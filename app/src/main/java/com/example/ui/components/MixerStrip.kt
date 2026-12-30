package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DeckId
import com.example.audio.DeckState
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DeckACyan
import com.example.ui.theme.DeckACyanDim
import com.example.ui.theme.DeckBAmber
import com.example.ui.theme.DeckBAmberDim
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LedGold
import com.example.ui.theme.LedGoldDim
import com.example.ui.theme.LedRed
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDeck
import com.example.ui.theme.SurfaceStrip
import com.example.ui.theme.VoidBase

@Composable
fun MixerStrip(
    deckA: DeckState,
    deckB: DeckState,
    crossfader: Float,
    masterGain: Float,
    masterVuL: Float,
    masterVuR: Float,
    masterPeakL: Float,
    masterPeakR: Float,
    masterClipping: Boolean,
    masterCueMonitoring: Boolean = false,
    onGainChange: (DeckId, Float) -> Unit,
    onEqHighChange: (DeckId, Float) -> Unit,
    onEqMidChange: (DeckId, Float) -> Unit,
    onEqLowChange: (DeckId, Float) -> Unit,
    onFilterChange: (DeckId, Float) -> Unit,
    onVolumeChange: (DeckId, Float) -> Unit,
    onTogglePfl: (DeckId) -> Unit,
    onToggleMasterPfl: () -> Unit = {},
    onCrossfaderChange: (Float) -> Unit,
    onMasterGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceStrip)
            .border(1.dp, BorderHairline, RoundedCornerShape(12.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 1. Compact Master Strip + Dedicated A / MSTR / B Headphone Cue Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceDeck)
                .border(1.dp, if (masterClipping) LedRed else BorderSubtle, RoundedCornerShape(8.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PflCueButton(
                label = "A",
                contentDescription = "Headphone cue Deck A",
                active = deckA.isCueMonitoring,
                accent = DeckACyan,
                dim = DeckACyanDim,
                testTagName = "pfl_deck_a_button",
                onClick = { onTogglePfl(DeckId.A) },
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                RotaryKnob(
                    label = "MSTR",
                    value = masterGain,
                    accentColor = if (masterClipping) LedRed else InkPrimary,
                    onValueChange = onMasterGainChange,
                    resetValue = 0.85f,
                    isBipolar = false,
                    knobSize = 46.dp,
                )
                PflCueButton(
                    label = "M",
                    contentDescription = "Monitor Master mix in headphones",
                    active = masterCueMonitoring,
                    accent = LedGold,
                    dim = LedGoldDim,
                    testTagName = "pfl_master_button",
                    onClick = onToggleMasterPfl,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    VuMeter(level = masterVuL, peak = masterPeakL, segments = 8)
                    VuMeter(level = masterVuR, peak = masterPeakR, segments = 8)
                }
            }

            PflCueButton(
                label = "B",
                contentDescription = "Headphone cue Deck B",
                active = deckB.isCueMonitoring,
                accent = DeckBAmber,
                dim = DeckBAmberDim,
                testTagName = "pfl_deck_b_button",
                onClick = { onTogglePfl(DeckId.B) },
            )
        }

        // 2. Dual 2-Column EQ / Gain / Filter Matrix (3 crisp rows = 148dp total height)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ChannelKnobGrid(
                deck = deckA,
                accent = DeckACyan,
                onGainChange = { onGainChange(DeckId.A, it) },
                onHighChange = { onEqHighChange(DeckId.A, it) },
                onMidChange = { onEqMidChange(DeckId.A, it) },
                onLowChange = { onEqLowChange(DeckId.A, it) },
                onFilterChange = { onFilterChange(DeckId.A, it) },
                modifier = Modifier.weight(1f),
            )
            ChannelKnobGrid(
                deck = deckB,
                accent = DeckBAmber,
                onGainChange = { onGainChange(DeckId.B, it) },
                onHighChange = { onEqHighChange(DeckId.B, it) },
                onMidChange = { onEqMidChange(DeckId.B, it) },
                onLowChange = { onEqLowChange(DeckId.B, it) },
                onFilterChange = { onFilterChange(DeckId.B, it) },
                modifier = Modifier.weight(1f),
            )
        }

        // 3. Dual Channel Faders + Live Deck VU Meters (generous remaining vertical space!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(VoidBase)
                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VerticalFader(
                value = deckA.volume,
                accentColor = DeckACyan,
                description = "Deck A volume fader",
                resetValue = 0.85f,
                onValueChange = { onVolumeChange(DeckId.A, it) },
                modifier = Modifier.fillMaxHeight(),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp),
            ) {
                VuMeter(level = deckA.vuLevel, peak = deckA.vuPeak, segments = 12)
                VuMeter(level = deckB.vuLevel, peak = deckB.vuPeak, segments = 12)
            }
            VerticalFader(
                value = deckB.volume,
                accentColor = DeckBAmber,
                description = "Deck B volume fader",
                resetValue = 0.85f,
                onValueChange = { onVolumeChange(DeckId.B, it) },
                modifier = Modifier.fillMaxHeight(),
            )
        }

        // 4. Crossfader Bar with one-tap A / 50·50 / B snap buttons
        val pctB = (crossfader * 100f).toInt().coerceIn(0, 100)
        val pctA = 100 - pctB
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceDeck)
                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (crossfader <= 0.05f) DeckACyanDim else SurfaceControl)
                        .border(1.dp, if (crossfader <= 0.05f) DeckACyan else BorderSubtle, RoundedCornerShape(4.dp))
                        .clickable { onCrossfaderChange(0f) }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("A $pctA", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = DeckACyan)
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (kotlin.math.abs(crossfader - 0.5f) < 0.04f) SurfaceControl else VoidBase)
                        .clickable { onCrossfaderChange(0.5f) }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("X-FADE", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold, fontSize = 8.sp, color = InkMuted)
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (crossfader >= 0.95f) DeckBAmberDim else SurfaceControl)
                        .border(1.dp, if (crossfader >= 0.95f) DeckBAmber else BorderSubtle, RoundedCornerShape(4.dp))
                        .clickable { onCrossfaderChange(1f) }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$pctB B", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = DeckBAmber)
                }
            }
            Crossfader(
                value = crossfader,
                onValueChange = onCrossfaderChange,
                modifier = Modifier.height(44.dp).testTag("mixer_crossfader"),
            )
        }
    }
}

@Composable
private fun ChannelKnobGrid(
    deck: DeckState,
    accent: Color,
    onGainChange: (Float) -> Unit,
    onHighChange: (Float) -> Unit,
    onMidChange: (Float) -> Unit,
    onLowChange: (Float) -> Unit,
    onFilterChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceDeck)
            .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            RotaryKnob("GAIN", deck.gain, accent, onGainChange, knobSize = 48.dp)
            RotaryKnob("HIGH", deck.eqHigh, accent, onHighChange, showKillState = true, knobSize = 48.dp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            RotaryKnob("MID", deck.eqMid, accent, onMidChange, showKillState = true, knobSize = 48.dp)
            RotaryKnob("LOW", deck.eqLow, accent, onLowChange, showKillState = true, knobSize = 48.dp)
        }
        RotaryKnob("FLTR", deck.filter, LedGold, onFilterChange, knobSize = 48.dp)
    }
}

@Composable
private fun PflCueButton(
    label: String,
    contentDescription: String,
    active: Boolean,
    accent: Color,
    dim: Color,
    testTagName: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) dim else SurfaceControl)
            .border(1.dp, if (active) accent else BorderHairline, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 10.dp)
            .testTag(testTagName),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Headphones,
                contentDescription = contentDescription,
                tint = if (active) accent else InkMuted,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                maxLines = 1,
                softWrap = false,
                color = if (active) accent else InkPrimary,
            )
        }
    }
}
