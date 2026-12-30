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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.CrossfaderCurve
import com.example.audio.PitchRange
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DeckACyan
import com.example.ui.theme.DeckACyanDim
import com.example.ui.theme.InkOnAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LedGreen
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDeck
import com.example.ui.theme.SurfaceStrip
import com.example.ui.theme.VoidBase
import com.example.viewmodel.DjUiState

@Composable
fun SettingsOverlay(
    state: DjUiState,
    onDismiss: () -> Unit,
    onCurveChange: (CrossfaderCurve) -> Unit,
    onPitchRangeChange: (PitchRange) -> Unit,
    onLimiterChange: (Boolean) -> Unit,
    onBeatmatchGuideChange: (Boolean) -> Unit,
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
                .widthIn(max = 540.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceDeck)
                .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
                .clickable(enabled = false) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "AUDIO & CONSOLE SETTINGS",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = InkPrimary,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close settings", tint = InkSecondary)
                }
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
