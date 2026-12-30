package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midi.DjAction
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DeckACyan
import com.example.ui.theme.DeckBAmber
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkOnAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LedGold
import com.example.ui.theme.LedGoldDim
import com.example.ui.theme.LedGreen
import com.example.ui.theme.LedGreenDim
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDeck
import com.example.ui.theme.SurfaceStrip
import com.example.ui.theme.VoidBase
import com.example.viewmodel.DjUiState

@Composable
fun ControllerMidiOverlay(
    state: DjUiState,
    onDismiss: () -> Unit,
    onRescan: () -> Unit,
    onConnect: (Int) -> Unit,
    onDisconnect: () -> Unit,
    onStartLearn: (DjAction) -> Unit,
    onCancelLearn: () -> Unit,
    onResetMappings: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val connected = state.midiState.connectedDevice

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
                .widthIn(max = 960.dp)
                .heightIn(max = 650.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceDeck)
                .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.Usb, contentDescription = null, tint = if (connected != null) LedGreen else DeckACyan)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "HERCULES INPULSE 200 MK2 · USB MIDI HUB",
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = InkPrimary,
                    )
                    Text(
                        text = state.midiState.statusMessage,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = if (connected != null) LedGreen else InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onRescan,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(48.dp).testTag("rescan_midi_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = DeckACyan)
                    Spacer(Modifier.width(4.dp))
                    Text("RESCAN", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = DeckACyan)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_midi_hub_button")) {
                    Icon(Icons.Filled.Close, contentDescription = "Close MIDI Hub", tint = InkSecondary)
                }
            }

            // Dual pane on tablet: Left = Device + Setup + Hex Monitor | Right = MIDI Learn Map
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Left Pane: Connected Hardware & Live MIDI Hex Monitor
                Column(
                    modifier = Modifier.weight(0.95f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Detected Devices Box
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceStrip)
                            .border(1.dp, if (connected != null) LedGreen.copy(alpha = 0.6f) else BorderSubtle, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "DETECTED USB MIDI CONTROLLERS",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = InkMuted,
                        )
                        if (state.midiState.devices.isEmpty()) {
                            Text(
                                text = "Plug your Hercules DJControl Inpulse 200 Mk2 into the Redmi Pad SE USB-C port with an OTG adapter. It is class-compliant — no extra driver needed.",
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 12.sp,
                                color = InkSecondary,
                                lineHeight = 17.sp,
                            )
                            Text(
                                text = "Tip: Hardware Master/Headphone dials work directly via the controller's built-in USB audio interface.",
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 11.sp,
                                color = InkMuted,
                                lineHeight = 15.sp,
                            )
                        } else {
                            state.midiState.devices.forEach { dev ->
                                val isActive = connected?.id == dev.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isActive) LedGreenDim else VoidBase)
                                        .border(1.dp, if (isActive) LedGreen else BorderHairline, RoundedCornerShape(8.dp))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(if (isActive) LedGreen else InkMuted),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = dev.name,
                                            fontFamily = SpaceGroteskFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = InkPrimary,
                                        )
                                        Text(
                                            text = "${dev.manufacturer} · In:${dev.inputPorts} Out:${dev.outputPorts}",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 10.sp,
                                            color = InkSecondary,
                                        )
                                    }
                                    if (isActive) {
                                        OutlinedButton(onClick = onDisconnect, modifier = Modifier.height(48.dp)) {
                                            Text("EJECT", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = LedGreen)
                                        }
                                    } else {
                                        Button(
                                            onClick = { onConnect(dev.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = DeckACyan, contentColor = InkOnAccent),
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Text("LINK", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Live MIDI Hex Monitor
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(VoidBase)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "LIVE MIDI SIGNAL MONITOR",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = InkMuted,
                        )
                        if (state.midiLog.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Move any knob, fader, or jog wheel\non your controller to inspect raw MIDI.",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = InkMuted,
                                )
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(state.midiLog) { ev ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "${ev.statusHex} CH${ev.channel} ${ev.type.label} 0x${ev.data1.toString(16).uppercase().padStart(2, '0')} = ${ev.data2}",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 10.sp,
                                            color = if (ev.matchedAction != null) LedGreen else InkSecondary,
                                        )
                                        Text(
                                            text = ev.matchedAction ?: "Unmapped",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 10.sp,
                                            color = if (ev.matchedAction != null) InkPrimary else InkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Right Pane: Interactive MIDI Learn Mapping Table
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceStrip)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "MIDI LEARN MAP (INPULSE 200 MK2)",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = InkPrimary,
                            )
                            Text(
                                text = if (state.learningAction != null) {
                                    "Press or move a control for: ${state.learningAction.displayName}"
                                } else {
                                    "Tap LEARN on any row, then press the hardware control."
                                },
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 11.sp,
                                color = if (state.learningAction != null) LedGold else InkSecondary,
                            )
                        }
                        Surface(
                            onClick = if (state.learningAction != null) onCancelLearn else onResetMappings,
                            shape = RoundedCornerShape(6.dp),
                            color = SurfaceControl,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(15.dp))
                                Text(
                                    text = if (state.learningAction != null) "CANCEL" else "RESET",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    color = InkPrimary,
                                )
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        items(state.midiBindings, key = { it.action.name }) { b ->
                            val learning = state.learningAction == b.action
                            val groupColor = when (b.action.group) {
                                "Deck A" -> DeckACyan
                                "Deck B" -> DeckBAmber
                                else -> InkSecondary
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (learning) LedGoldDim else VoidBase)
                                    .border(1.dp, if (learning) LedGold else BorderSubtle, RoundedCornerShape(7.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(24.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(groupColor),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = b.action.displayName,
                                        fontFamily = SpaceGroteskFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp,
                                        color = InkPrimary,
                                    )
                                    Text(
                                        text = if (learning) "Waiting for MIDI input…" else b.displayAddress,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        color = if (learning) LedGold else InkMuted,
                                    )
                                }
                                Surface(
                                    onClick = { onStartLearn(b.action) },
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (learning) LedGold else SurfaceControl,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (learning) "LISTENING" else "LEARN",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = if (learning) InkOnAccent else DeckACyan,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
