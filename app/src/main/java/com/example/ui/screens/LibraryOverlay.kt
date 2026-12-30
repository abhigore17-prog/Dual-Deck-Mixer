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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.CamelotHelper
import com.example.audio.DeckId
import com.example.audio.DjTrack
import com.example.ui.components.formatTime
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
import com.example.ui.theme.LedGreen
import com.example.ui.theme.LedGreenDim
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.SurfaceControl
import com.example.ui.theme.SurfaceDeck
import com.example.ui.theme.SurfaceStrip
import com.example.ui.theme.VoidBase
import com.example.viewmodel.DjUiState
import java.util.Locale

@Composable
fun LibraryOverlay(
    state: DjUiState,
    onDismiss: () -> Unit,
    onSearchChange: (String) -> Unit,
    onImportAudio: () -> Unit,
    onLoadDeck: (DeckId, DjTrack) -> Unit,
    onDeleteTrack: (DjTrack) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val filtered = remember(state.tracks, state.searchQuery) {
        val q = state.searchQuery.trim().lowercase()
        if (q.isEmpty()) state.tracks
        else state.tracks.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.genre.lowercase().contains(q) ||
                it.musicalKey.lowercase().contains(q)
        }
    }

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
                .widthIn(max = 880.dp)
                .heightIn(max = 620.dp)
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
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = DeckACyan, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val targetDeck = state.targetLoadDeck
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "TRACK CRATE",
                            fontFamily = SpaceGroteskFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = InkPrimary,
                        )
                        if (targetDeck != null) {
                            val badgeColor = if (targetDeck == DeckId.A) DeckACyan else DeckBAmber
                            val badgeDim = if (targetDeck == DeckId.A) DeckACyanDim else DeckBAmberDim
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(badgeDim)
                                    .border(1.dp, badgeColor, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "LOADING DECK ${targetDeck.name}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = badgeColor,
                                )
                            }
                        }
                    }
                    Text(
                        text = if (targetDeck != null) {
                            "Tap any track to load straight into Deck ${targetDeck.name}, or pick A / B."
                        } else {
                            "Built-in studio loops + local MP3/WAV/M4A/FLAC from your Redmi Pad SE"
                        },
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 12.sp,
                        color = InkSecondary,
                    )
                }
                Button(
                    onClick = onImportAudio,
                    colors = ButtonDefaults.buttonColors(containerColor = DeckACyan, contentColor = InkOnAccent),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(48.dp).testTag("import_audio_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("IMPORT AUDIO", fontFamily = SpaceGroteskFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_library_button")) {
                    Icon(Icons.Filled.Close, contentDescription = "Close library", tint = InkSecondary)
                }
            }

            // Search bar
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search title, artist, genre, or key (e.g. 8A)…", color = InkMuted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = InkMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DeckACyan,
                    unfocusedBorderColor = BorderHairline,
                    focusedContainerColor = VoidBase,
                    unfocusedContainerColor = VoidBase,
                    focusedTextColor = InkPrimary,
                    unfocusedTextColor = InkPrimary,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("crate_search_input"),
            )

            // Column headers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("TRACK / ARTIST", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkMuted, modifier = Modifier.weight(1f))
                Text("BPM", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkMuted, modifier = Modifier.width(54.dp))
                Text("KEY", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkMuted, modifier = Modifier.width(38.dp))
                Text("TIME", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkMuted, modifier = Modifier.width(46.dp))
                Text("LOAD", fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkMuted, modifier = Modifier.width(126.dp))
            }

            // Track List
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "No tracks match \"${state.searchQuery}\". Try importing audio files.",
                                color = InkSecondary,
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                items(filtered, key = { it.id }) { track ->
                    val onA = state.deckA.track?.id == track.id
                    val onB = state.deckB.track?.id == track.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceStrip)
                            .border(
                                1.dp,
                                when {
                                    onA -> DeckACyan.copy(alpha = 0.6f)
                                    onB -> DeckBAmber.copy(alpha = 0.6f)
                                    else -> BorderSubtle
                                },
                                RoundedCornerShape(8.dp),
                            )
                            .clickable {
                                val tgt = state.targetLoadDeck
                                if (tgt != null) onLoadDeck(tgt, track)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = track.title,
                                    fontFamily = SpaceGroteskFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (track.isBuiltIn) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(SurfaceControl)
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text("LOOP", fontFamily = JetBrainsMonoFamily, fontSize = 8.sp, color = InkSecondary)
                                    }
                                }
                                val oppKey = when (state.targetLoadDeck) {
                                    DeckId.A -> state.deckB.track?.musicalKey
                                    DeckId.B -> state.deckA.track?.musicalKey
                                    null -> state.deckA.track?.musicalKey ?: state.deckB.track?.musicalKey
                                }
                                if (CamelotHelper.isHarmonicMatch(track.musicalKey, oppKey)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(LedGreenDim)
                                            .border(1.dp, LedGreen, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text("KEY MATCH", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 8.sp, color = LedGreen)
                                    }
                                }
                            }
                            Text(
                                text = "${track.artist}${if (track.genre.isNotBlank()) " · ${track.genre}" else ""}",
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 11.sp,
                                color = InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Text(
                            text = String.format(Locale.US, "%.1f", track.bpm),
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = InkPrimary,
                            modifier = Modifier.width(54.dp),
                        )
                        Text(
                            text = track.musicalKey,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = DeckACyan,
                            modifier = Modifier.width(38.dp),
                        )
                        Text(
                            text = formatTime(track.durationMs),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = InkSecondary,
                            modifier = Modifier.width(46.dp),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = { onLoadDeck(DeckId.A, track) },
                                shape = RoundedCornerShape(6.dp),
                                color = DeckACyanDim,
                                modifier = Modifier
                                    .width(58.dp)
                                    .height(48.dp)
                                    .border(1.dp, DeckACyan, RoundedCornerShape(6.dp)),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("LOAD A", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = DeckACyan)
                                }
                            }
                            Surface(
                                onClick = { onLoadDeck(DeckId.B, track) },
                                shape = RoundedCornerShape(6.dp),
                                color = DeckBAmberDim,
                                modifier = Modifier
                                    .width(58.dp)
                                    .height(48.dp)
                                    .border(1.dp, DeckBAmber, RoundedCornerShape(6.dp)),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("LOAD B", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = DeckBAmber)
                                }
                            }
                            if (!track.isBuiltIn) {
                                IconButton(onClick = { onDeleteTrack(track) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove track", tint = InkMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
