package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.BuiltInDemoTracks
import com.example.audio.CrossfaderCurve
import com.example.audio.DeckFxType
import com.example.audio.DeckId
import com.example.audio.DeckState
import com.example.audio.DualDeckAudioEngine
import com.example.audio.HotCue
import com.example.audio.LocalAudioDecoder
import com.example.audio.PadMode
import com.example.audio.PitchRange
import com.example.audio.DjTrack
import java.io.File
import kotlinx.coroutines.Job
import com.example.data.AppDatabase
import com.example.data.MidiBindingEntity
import com.example.data.SavedTrackEntity
import com.example.midi.DjAction
import com.example.midi.HerculesInpulse200Mk2Preset
import com.example.midi.InpulseMidiManager
import com.example.midi.MidiBinding
import com.example.midi.MidiConnectionState
import com.example.midi.MidiLogEvent
import com.example.midi.MidiMessageType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class ActiveOverlay {
    NONE,
    LIBRARY,
    MIDI_HUB,
    SETTINGS,
}

data class DjUiState(
    val deckA: DeckState = DeckState(id = DeckId.A),
    val deckB: DeckState = DeckState(id = DeckId.B),
    val crossfader: Float = 0.5f,
    val crossfaderCurve: CrossfaderCurve = CrossfaderCurve.SMOOTH,
    val masterGain: Float = 0.85f,
    val masterVuL: Float = 0f,
    val masterVuR: Float = 0f,
    val masterPeakL: Float = 0f,
    val masterPeakR: Float = 0f,
    val masterClipping: Boolean = false,
    val limiterEnabled: Boolean = true,
    val beatmatchGuideEnabled: Boolean = true,
    val lowLatencyAudio: Boolean = true,
    val tracks: List<DjTrack> = BuiltInDemoTracks.catalog,
    val selectedTrackId: String = BuiltInDemoTracks.catalog.first().id,
    val searchQuery: String = "",
    val midiState: MidiConnectionState = MidiConnectionState(),
    val midiBindings: List<MidiBinding> = HerculesInpulse200Mk2Preset.defaultBindings,
    val learningAction: DjAction? = null,
    val midiLog: List<MidiLogEvent> = emptyList(),
    val overlay: ActiveOverlay = ActiveOverlay.NONE,
    val targetLoadDeck: DeckId? = null,
    val activeSamplerFlash: Int? = null,
    val isRecording: Boolean = false,
    val recordingMs: Long = 0L,
    val lastRecordingPath: String? = null,
    val isAutomixing: Boolean = false,
    val statusBanner: String? = null,
)

class DjViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val engine = DualDeckAudioEngine()
    private val midiManager = InpulseMidiManager(application) { type, ch, d1, d2 ->
        handleIncomingMidi(type, ch, d1, d2)
    }

    private val _uiState = MutableStateFlow(DjUiState())
    val uiState: StateFlow<DjUiState> = _uiState.asStateFlow()

    private val bindingMap = mutableMapOf<String, MidiBinding>()
    private var lastSyncedPlayA = false
    private var lastSyncedPlayB = false
    private var automixJob: Job? = null

    init {
        rebuildBindingMap(HerculesInpulse200Mk2Preset.defaultBindings)
        engine.start()
        midiManager.start()

        // Pre-load Deck A and Deck B with two beat-compatible club tracks so the DJ can play instantly
        loadTrack(DeckId.A, BuiltInDemoTracks.catalog[0])
        loadTrack(DeckId.B, BuiltInDemoTracks.catalog[1])

        // Observe MIDI device connection state
        viewModelScope.launch {
            midiManager.state.collect { conn ->
                _uiState.update { it.copy(midiState = conn) }
            }
        }

        // Observe persisted custom MIDI bindings
        viewModelScope.launch {
            db.midiBindingDao().observeAll().collect { rows ->
                val defaults = HerculesInpulse200Mk2Preset.defaultBindings.associateBy { it.action }.toMutableMap()
                for (r in rows) {
                    val action = runCatching { DjAction.valueOf(r.actionName) }.getOrNull() ?: continue
                    val type = runCatching { MidiMessageType.valueOf(r.messageType) }.getOrNull() ?: continue
                    defaults[action] = MidiBinding(action, type, r.channel, r.data1)
                }
                val merged = defaults.values.toList()
                rebuildBindingMap(merged)
                _uiState.update { it.copy(midiBindings = merged) }
            }
        }

        // Observe saved local tracks from Room
        viewModelScope.launch {
            db.savedTrackDao().observeAll().collect { saved ->
                val localTracks = saved.map { s ->
                    DjTrack(
                        id = s.id,
                        title = s.title,
                        artist = s.artist,
                        bpm = s.bpm,
                        musicalKey = s.musicalKey,
                        durationMs = s.durationMs,
                        isBuiltIn = false,
                        uriString = s.uriString,
                        genre = "Imported",
                    )
                }
                _uiState.update { it.copy(tracks = BuiltInDemoTracks.catalog + localTracks) }
            }
        }

        // Smooth ~40Hz UI telemetry loop (positions, VU meters, spinning jog wheel angles, Beatmatch Guide)
        viewModelScope.launch {
            while (isActive) {
                val t = engine.snapshotTelemetry()
                _uiState.update { st ->
                    st.copy(
                        deckA = st.deckA.copy(
                            positionFrames = t.deckAPosFrames,
                            isPlaying = t.deckAPlaying,
                            vuLevel = t.deckAVu,
                            vuPeak = t.deckAVuPeak,
                            tempoGuide = t.deckATempoGuide,
                            beatAlignGuide = t.deckABeatGuide,
                        ),
                        deckB = st.deckB.copy(
                            positionFrames = t.deckBPosFrames,
                            isPlaying = t.deckBPlaying,
                            vuLevel = t.deckBVu,
                            vuPeak = t.deckBVuPeak,
                            tempoGuide = t.deckBTempoGuide,
                            beatAlignGuide = t.deckBBeatGuide,
                        ),
                        masterVuL = t.masterVuL,
                        masterVuR = t.masterVuR,
                        masterPeakL = t.masterPeakL,
                        masterPeakR = t.masterPeakR,
                        masterClipping = t.masterClipping,
                        isRecording = t.isRecording,
                        recordingMs = t.recordingMs,
                    )
                }
                // Push LED feedback to Hercules Inpulse 200 Mk2 when play state changes
                if (t.deckAPlaying != lastSyncedPlayA) {
                    lastSyncedPlayA = t.deckAPlaying
                    sendLedForAction(DjAction.DECK_A_PLAY, t.deckAPlaying)
                }
                if (t.deckBPlaying != lastSyncedPlayB) {
                    lastSyncedPlayB = t.deckBPlaying
                    sendLedForAction(DjAction.DECK_B_PLAY, t.deckBPlaying)
                }
                delay(24L)
            }
        }
    }

    override fun onCleared() {
        midiManager.stop()
        engine.stop()
        super.onCleared()
    }

    private fun rebuildBindingMap(bindings: List<MidiBinding>) {
        synchronized(bindingMap) {
            bindingMap.clear()
            for (b in bindings) {
                bindingMap[b.key] = b
            }
        }
    }

    private fun sendLedForAction(action: DjAction, lit: Boolean) {
        val b = _uiState.value.midiBindings.firstOrNull { it.action == action } ?: return
        midiManager.sendLedFeedback(b, lit)
    }

    // --- Overlays & UI Navigation ---
    fun setOverlay(overlay: ActiveOverlay) {
        _uiState.update {
            it.copy(
                overlay = overlay,
                targetLoadDeck = if (overlay != ActiveOverlay.LIBRARY) null else it.targetLoadDeck,
                learningAction = if (overlay != ActiveOverlay.MIDI_HUB) null else it.learningAction,
            )
        }
    }

    fun openLibraryForDeck(deckId: DeckId?) {
        _uiState.update { it.copy(overlay = ActiveOverlay.LIBRARY, targetLoadDeck = deckId) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectTrack(trackId: String) {
        _uiState.update { it.copy(selectedTrackId = trackId) }
    }

    // --- Track Loading & SAF Import ---
    fun importLocalTrack(uri: Uri) {
        val ctx = getApplication<Application>()
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
            // Some providers don't support persistable grants
        }
        viewModelScope.launch {
            val inspected = LocalAudioDecoder.inspectTrack(ctx, uri)
            db.savedTrackDao().upsert(
                SavedTrackEntity(
                    id = inspected.id,
                    title = inspected.title,
                    artist = inspected.artist,
                    bpm = inspected.bpm,
                    musicalKey = inspected.musicalKey,
                    durationMs = inspected.durationMs,
                    uriString = inspected.uriString.orEmpty(),
                ),
            )
            _uiState.update {
                it.copy(
                    selectedTrackId = inspected.id,
                    statusBanner = "Added \"${inspected.title}\" to crate",
                )
            }
        }
    }

    fun removeLocalTrack(track: DjTrack) {
        if (track.isBuiltIn) return
        viewModelScope.launch {
            db.savedTrackDao().deleteById(track.id)
        }
    }

    fun loadTrack(deckId: DeckId, track: DjTrack) {
        val ctx = getApplication<Application>()
        updateDeck(deckId) { it.copy(isLoading = true, loadError = null, track = track) }
        viewModelScope.launch {
            val result = LocalAudioDecoder.decodeTrack(ctx, track)
            result.onSuccess { loaded ->
                engine.deck(deckId).resetForTrack(loaded)
                if (!track.isBuiltIn && loaded.track.bpm != track.bpm) {
                    db.savedTrackDao().upsert(
                        SavedTrackEntity(
                            id = loaded.track.id,
                            title = loaded.track.title,
                            artist = loaded.track.artist,
                            bpm = loaded.track.bpm,
                            musicalKey = loaded.track.musicalKey,
                            durationMs = loaded.durationMs,
                            uriString = loaded.track.uriString.orEmpty(),
                        ),
                    )
                }
                updateDeck(deckId) {
                    it.copy(
                        track = loaded.track,
                        waveform = loaded.waveform,
                        isLoading = false,
                        isPlaying = false,
                        isSynced = false,
                        positionFrames = 0,
                        totalFrames = loaded.totalFrames,
                        sampleRate = loaded.sampleRate,
                        baseBpm = loaded.track.bpm,
                        effectiveBpm = loaded.track.bpm * engine.deck(deckId).playbackRate.toFloat(),
                        cuePointFrame = 0,
                        hotCues = emptyMap(),
                        loopActive = false,
                        loopBeats = null,
                    )
                }
            }.onFailure { err ->
                updateDeck(deckId) {
                    it.copy(isLoading = false, loadError = err.message ?: "Decode failed")
                }
                _uiState.update { it.copy(statusBanner = "Could not load ${track.title}") }
            }
        }
    }

    fun ejectTrack(deckId: DeckId) {
        engine.deck(deckId).clearTrack()
        updateDeck(deckId) {
            it.copy(
                track = null,
                waveform = com.example.audio.WaveformData.EMPTY,
                isPlaying = false,
                isLoading = false,
                loadError = null,
                isSynced = false,
                positionFrames = 0,
                totalFrames = 0,
                cuePointFrame = 0,
                hotCues = emptyMap(),
                loopActive = false,
                loopBeats = null,
                vuLevel = 0f,
                vuPeak = 0f,
            )
        }
        sendLedForAction(if (deckId == DeckId.A) DjAction.DECK_A_PLAY else DjAction.DECK_B_PLAY, false)
    }

    // --- Transport Controls ---
    fun togglePlay(deckId: DeckId) {
        val ch = engine.deck(deckId)
        if (ch.audio == null) return
        val next = !ch.isPlaying
        ch.isPlaying = next
        updateDeck(deckId) { it.copy(isPlaying = next) }
    }

    fun triggerCue(deckId: DeckId) {
        val ch = engine.deck(deckId)
        if (ch.audio == null) return
        if (ch.isPlaying) {
            ch.isPlaying = false
            ch.position = ch.cueFrame.toDouble()
            updateDeck(deckId) { it.copy(isPlaying = false, positionFrames = ch.cueFrame) }
        } else {
            ch.cueFrame = ch.position.toInt()
            updateDeck(deckId) { it.copy(cuePointFrame = ch.cueFrame) }
        }
        sendLedForAction(if (deckId == DeckId.A) DjAction.DECK_A_CUE else DjAction.DECK_B_CUE, true)
    }

    fun syncDeck(deckId: DeckId) {
        engine.syncDeckToOpposite(deckId)
        val ch = engine.deck(deckId)
        updateDeck(deckId) {
            it.copy(
                isSynced = true,
                pitchNormalized = ch.pitchNormalized,
                effectiveBpm = ch.effectiveBpm,
                positionFrames = ch.position.toInt(),
            )
        }
        sendLedForAction(if (deckId == DeckId.A) DjAction.DECK_A_SYNC else DjAction.DECK_B_SYNC, true)
    }

    fun toggleVinylMode(deckId: DeckId) {
        updateDeck(deckId) { it.copy(isVinylMode = !it.isVinylMode) }
    }

    fun toggleCueMonitoring(deckId: DeckId) {
        updateDeck(deckId) { it.copy(isCueMonitoring = !it.isCueMonitoring) }
        val isOn = deckState(deckId).isCueMonitoring
        sendLedForAction(if (deckId == DeckId.A) DjAction.DECK_A_PFL else DjAction.DECK_B_PFL, isOn)
    }

    // --- Jog Wheel Touch & Relative MIDI ---
    fun seekNormalized(deckId: DeckId, progress: Float) {
        val ch = engine.deck(deckId)
        val total = ch.audio?.totalFrames ?: return
        val target = (progress.coerceIn(0f, 1f) * total).toInt().coerceIn(0, (total - 1).coerceAtLeast(0))
        ch.position = target.toDouble()
        updateDeck(deckId) { it.copy(positionFrames = target) }
    }

    fun onJogTouchStart(deckId: DeckId) {
        val ch = engine.deck(deckId)
        if (deckState(deckId).isVinylMode) {
            ch.isScratching = true
            ch.scratchRate = 0.0
            updateDeck(deckId) { it.copy(isScratching = true) }
        }
    }

    fun onJogDragDelta(deckId: DeckId, angularDeltaRad: Float) {
        val ch = engine.deck(deckId)
        if (deckState(deckId).isVinylMode) {
            // Convert angle drag directly to scratch speed & sample jump
            val framesPerRev = ch.audio?.sampleRate?.times(1.8) ?: 79380.0
            val deltaFrames = (angularDeltaRad / (2.0 * Math.PI)) * framesPerRev
            val maxF = ((ch.audio?.totalFrames ?: 1) - 1).coerceAtLeast(0)
            ch.position = (ch.position + deltaFrames).coerceIn(0.0, maxF.toDouble())
            ch.scratchRate = (deltaFrames / 64.0).coerceIn(-6.0, 6.0)
        } else {
            // Pitch bend / tempo nudge
            ch.nudgeDelta = (angularDeltaRad * 0.45).coerceIn(-0.18, 0.18)
        }
    }

    fun onJogTouchEnd(deckId: DeckId) {
        val ch = engine.deck(deckId)
        ch.isScratching = false
        ch.scratchRate = 0.0
        updateDeck(deckId) { it.copy(isScratching = false) }
    }

    // --- Faders, EQs, Filter, Gain ---
    fun setPitch(deckId: DeckId, normalized: Float) {
        val v = normalized.coerceIn(-1f, 1f)
        val ch = engine.deck(deckId)
        ch.pitchNormalized = v
        updateDeck(deckId) { it.copy(pitchNormalized = v, effectiveBpm = ch.effectiveBpm, isSynced = false) }
    }

    fun setPitchRange(range: PitchRange) {
        engine.deckA.pitchRange = range
        engine.deckB.pitchRange = range
        _uiState.update { st ->
            st.copy(
                deckA = st.deckA.copy(pitchRange = range, effectiveBpm = engine.deckA.effectiveBpm),
                deckB = st.deckB.copy(pitchRange = range, effectiveBpm = engine.deckB.effectiveBpm),
            )
        }
    }

    fun setVolume(deckId: DeckId, value: Float) {
        val v = value.coerceIn(0f, 1f)
        engine.deck(deckId).volume = v
        updateDeck(deckId) { it.copy(volume = v) }
    }

    fun setGain(deckId: DeckId, value: Float) {
        val v = value.coerceIn(0f, 1f)
        engine.deck(deckId).gain = v
        updateDeck(deckId) { it.copy(gain = v) }
    }

    fun setEqHigh(deckId: DeckId, value: Float) {
        val v = value.coerceIn(0f, 1f)
        engine.deck(deckId).eqHigh = v
        updateDeck(deckId) { it.copy(eqHigh = v) }
    }

    fun setEqMid(deckId: DeckId, value: Float) {
        val v = value.coerceIn(0f, 1f)
        engine.deck(deckId).eqMid = v
        updateDeck(deckId) { it.copy(eqMid = v) }
    }

    fun setEqLow(deckId: DeckId, value: Float) {
        val v = value.coerceIn(0f, 1f)
        engine.deck(deckId).eqLow = v
        updateDeck(deckId) { it.copy(eqLow = v) }
    }

    fun setFilter(deckId: DeckId, value: Float) {
        val v = value.coerceIn(0f, 1f)
        engine.deck(deckId).filter = v
        updateDeck(deckId) { it.copy(filter = v) }
    }

    fun setCrossfader(value: Float) {
        val v = value.coerceIn(0f, 1f)
        engine.crossfader = v
        _uiState.update { it.copy(crossfader = v) }
    }

    fun setCrossfaderCurve(curve: CrossfaderCurve) {
        engine.crossfaderCurve = curve
        _uiState.update { it.copy(crossfaderCurve = curve) }
    }

    fun setMasterGain(value: Float) {
        val v = value.coerceIn(0f, 1f)
        engine.masterGain = v
        _uiState.update { it.copy(masterGain = v) }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        engine.limiterEnabled = enabled
        _uiState.update { it.copy(limiterEnabled = enabled) }
    }

    fun setBeatmatchGuideEnabled(enabled: Boolean) {
        _uiState.update { it.copy(beatmatchGuideEnabled = enabled) }
    }

    fun setLowLatencyAudio(enabled: Boolean) {
        engine.lowLatencyMode = enabled
        _uiState.update { it.copy(lowLatencyAudio = enabled) }
    }

    // --- Performance Pads (Hot Cue / Auto Loop / Sampler FX) ---
    fun setPadMode(deckId: DeckId, mode: PadMode) {
        updateDeck(deckId) { it.copy(padMode = mode) }
    }

    fun triggerHotCue(deckId: DeckId, slot: Int) {
        val ch = engine.deck(deckId)
        val existing = deckState(deckId).hotCues[slot]
        if (existing != null) {
            ch.position = existing.samplePosition.toDouble()
            updateDeck(deckId) { it.copy(positionFrames = existing.samplePosition) }
        } else {
            val pos = ch.position.toInt()
            val newMap = deckState(deckId).hotCues + (slot to HotCue(slot, pos))
            updateDeck(deckId) { it.copy(hotCues = newMap) }
        }
    }

    fun clearHotCue(deckId: DeckId, slot: Int) {
        val newMap = deckState(deckId).hotCues - slot
        updateDeck(deckId) { it.copy(hotCues = newMap) }
    }

    fun toggleAutoLoop(deckId: DeckId, beats: Float) {
        val ch = engine.deck(deckId)
        val audio = ch.audio ?: return
        val current = deckState(deckId)
        if (current.loopActive && current.loopBeats == beats) {
            ch.loopActive = false
            updateDeck(deckId) { it.copy(loopActive = false, loopBeats = null) }
            return
        }
        val framesPerBeat = (audio.sampleRate * 60.0) / ch.baseBpm.coerceAtLeast(60f)
        val loopLen = (framesPerBeat * beats).toInt().coerceAtLeast(1024)
        val start = ch.position.toInt().coerceIn(0, (audio.totalFrames - 1024).coerceAtLeast(0))
        val end = (start + loopLen).coerceAtMost(audio.totalFrames)
        ch.loopStartFrame = start
        ch.loopEndFrame = end
        ch.loopActive = true
        updateDeck(deckId) {
            it.copy(loopActive = true, loopStartFrame = start, loopEndFrame = end, loopBeats = beats)
        }
    }

    fun exitLoop(deckId: DeckId) {
        engine.deck(deckId).loopActive = false
        updateDeck(deckId) { it.copy(loopActive = false, loopBeats = null) }
    }

    fun triggerSamplerPad(padIndex: Int) {
        engine.triggerSampler(padIndex)
        _uiState.update { it.copy(activeSamplerFlash = padIndex) }
        viewModelScope.launch {
            delay(180L)
            _uiState.update { if (it.activeSamplerFlash == padIndex) it.copy(activeSamplerFlash = null) else it }
        }
    }

    // --- VirtualDJ Live Stems Isolator (0=Vocal, 1=Instr, 2=Bass, 3=Drums) ---
    fun toggleStem(deckId: DeckId, slot: Int) {
        val ch = engine.deck(deckId)
        updateDeck(deckId) { d ->
            when (slot) {
                0 -> d.copy(stemVocalOn = !d.stemVocalOn).also { ch.stemVocalOn = it.stemVocalOn }
                1 -> d.copy(stemInstrOn = !d.stemInstrOn).also { ch.stemInstrOn = it.stemInstrOn }
                2 -> d.copy(stemBassOn = !d.stemBassOn).also { ch.stemBassOn = it.stemBassOn }
                else -> d.copy(stemDrumsOn = !d.stemDrumsOn).also { ch.stemDrumsOn = it.stemDrumsOn }
            }
        }
    }

    // --- VirtualDJ Beat Jump (-4, -1, +1, +4 beats) ---
    fun beatJump(deckId: DeckId, beats: Float) {
        engine.beatJump(deckId, beats)
        updateDeck(deckId) { it.copy(positionFrames = engine.deck(deckId).position.toInt()) }
    }

    // --- VirtualDJ Deck FX Rack (Echo / Flanger / Gate / Bitcrush) ---
    fun setDeckFx(deckId: DeckId, fxType: DeckFxType) {
        val next = if (deckState(deckId).fxType == fxType) DeckFxType.NONE else fxType
        engine.deck(deckId).fxType = next
        updateDeck(deckId) { it.copy(fxType = next) }
    }

    fun setDeckFxDepth(deckId: DeckId, depth: Float) {
        val v = depth.coerceIn(0f, 1f)
        engine.deck(deckId).fxDepth = v
        updateDeck(deckId) { it.copy(fxDepth = v) }
    }

    // --- VirtualDJ Automix Smart Crossfade Transition ---
    fun triggerAutomixTransition() {
        if (automixJob?.isActive == true) {
            automixJob?.cancel()
            automixJob = null
            _uiState.update { it.copy(isAutomixing = false, statusBanner = "Automix cancelled") }
            return
        }
        val startCf = _uiState.value.crossfader
        val targetIsB = startCf <= 0.5f
        val targetDeck = if (targetIsB) DeckId.B else DeckId.A
        val endCf = if (targetIsB) 1f else 0f

        if (engine.deck(targetDeck).audio == null) {
            _uiState.update { it.copy(statusBanner = "Load a track into Deck ${targetDeck.name} for Automix") }
            return
        }

        // Sync target deck BPM & beat phase, then start it seamlessly
        syncDeck(targetDeck)
        if (!engine.deck(targetDeck).isPlaying) {
            togglePlay(targetDeck)
        }

        automixJob = viewModelScope.launch {
            _uiState.update { it.copy(isAutomixing = true, statusBanner = "Automix → Deck ${targetDeck.name}") }
            val steps = 80
            val durationMs = 6000L
            for (i in 1..steps) {
                val frac = i.toFloat() / steps
                // Smooth ease-in-out S-curve
                val eased = frac * frac * (3f - 2f * frac)
                setCrossfader(startCf + (endCf - startCf) * eased)
                delay(durationMs / steps)
            }
            _uiState.update { it.copy(isAutomixing = false, statusBanner = "Transition complete on Deck ${targetDeck.name}") }
        }
    }

    // --- VirtualDJ Live WAV Mix Recorder ---
    fun toggleRecording() {
        if (engine.recorder.isRecording) {
            val saved = engine.recorder.stop()
            val kb = (saved?.length() ?: 0L) / 1024L
            _uiState.update {
                it.copy(
                    isRecording = false,
                    recordingMs = 0L,
                    lastRecordingPath = saved?.absolutePath,
                    statusBanner = if (saved != null) "Saved mix WAV (${kb} KB): ${saved.name}" else "Recording stopped",
                )
            }
        } else {
            val dir = File(getApplication<Application>().cacheDir, "recordings")
            engine.recorder.start(dir)
            _uiState.update {
                it.copy(isRecording = true, recordingMs = 0L, statusBanner = "Recording live master mix to WAV…")
            }
        }
    }

    // --- MIDI Hardware Management & Live MIDI Learn ---
    fun rescanMidi() = midiManager.scanAndAutoConnect()
    fun connectMidiDevice(deviceId: Int) = midiManager.connectDevice(deviceId)
    fun disconnectMidi() = midiManager.disconnect()

    fun startMidiLearn(action: DjAction) {
        _uiState.update {
            it.copy(learningAction = if (it.learningAction == action) null else action)
        }
    }

    fun cancelMidiLearn() {
        _uiState.update { it.copy(learningAction = null) }
    }

    fun resetMidiMappings() {
        viewModelScope.launch {
            db.midiBindingDao().clearAll()
            val defaults = HerculesInpulse200Mk2Preset.defaultBindings
            rebuildBindingMap(defaults)
            _uiState.update {
                it.copy(
                    midiBindings = defaults,
                    learningAction = null,
                    statusBanner = "Restored Hercules Inpulse 200 Mk2 default map",
                )
            }
        }
    }

    private fun handleIncomingMidi(type: MidiMessageType, channel: Int, data1: Int, data2: Int) {
        val statusByte = type.statusNibble or (channel and 0x0F)
        val statusHex = "0x${statusByte.toString(16).uppercase().padStart(2, '0')}"

        // If user is currently learning a control, capture this message and persist to Room
        val learnTarget = _uiState.value.learningAction
        if (learnTarget != null && !(type == MidiMessageType.NOTE_ON && data2 == 0)) {
            val newBinding = MidiBinding(learnTarget, type, channel, data1)
            viewModelScope.launch {
                db.midiBindingDao().upsert(
                    MidiBindingEntity(
                        actionName = learnTarget.name,
                        messageType = type.name,
                        channel = channel,
                        data1 = data1,
                    ),
                )
            }
            val event = MidiLogEvent(
                timestampMs = System.currentTimeMillis(),
                statusHex = statusHex,
                channel = channel + 1,
                type = type,
                data1 = data1,
                data2 = data2,
                matchedAction = "MAPPED → ${learnTarget.displayName}",
            )
            _uiState.update { st ->
                st.copy(
                    learningAction = null,
                    midiLog = (listOf(event) + st.midiLog).take(16),
                    statusBanner = "Mapped ${learnTarget.displayName} → ${newBinding.displayAddress}",
                )
            }
            return
        }

        val lookupKey = "${type.name}_${channel}_$data1"
        val binding = synchronized(bindingMap) { bindingMap[lookupKey] }

        val event = MidiLogEvent(
            timestampMs = System.currentTimeMillis(),
            statusHex = statusHex,
            channel = channel + 1,
            type = type,
            data1 = data1,
            data2 = data2,
            matchedAction = binding?.action?.displayName,
        )
        _uiState.update { st -> st.copy(midiLog = (listOf(event) + st.midiLog).take(16)) }

        if (binding == null) return
        dispatchMidiAction(binding.action, type, data2)
    }

    private fun dispatchMidiAction(action: DjAction, type: MidiMessageType, data2: Int) {
        val norm = data2 / 127f
        val isButtonPress = type == MidiMessageType.NOTE_ON && data2 > 0
        // Relative MIDI jog encoding (Hercules: 1..63 clockwise, 65..127 counter-clockwise)
        val relDelta = when {
            data2 in 1..63 -> data2.toFloat() * 0.08f
            data2 in 65..127 -> -(128 - data2).toFloat() * 0.08f
            else -> 0f
        }

        when (action) {
            DjAction.DECK_A_PLAY -> if (isButtonPress) togglePlay(DeckId.A)
            DjAction.DECK_A_CUE -> if (isButtonPress) triggerCue(DeckId.A)
            DjAction.DECK_A_SYNC -> if (isButtonPress) syncDeck(DeckId.A)
            DjAction.DECK_A_VINYL -> if (isButtonPress) toggleVinylMode(DeckId.A)
            DjAction.DECK_A_PFL -> if (isButtonPress) toggleCueMonitoring(DeckId.A)
            DjAction.DECK_A_JOG -> if (abs(relDelta) > 0f) {
                onJogDragDelta(DeckId.A, relDelta)
            }
            DjAction.DECK_A_PITCH -> setPitch(DeckId.A, (1f - norm) * 2f - 1f)
            DjAction.DECK_A_VOLUME -> setVolume(DeckId.A, norm)
            DjAction.DECK_A_GAIN -> setGain(DeckId.A, norm)
            DjAction.DECK_A_EQ_HIGH -> setEqHigh(DeckId.A, norm)
            DjAction.DECK_A_EQ_MID -> setEqMid(DeckId.A, norm)
            DjAction.DECK_A_EQ_LOW -> setEqLow(DeckId.A, norm)
            DjAction.DECK_A_FILTER -> setFilter(DeckId.A, norm)
            DjAction.DECK_A_HOT_CUE_1 -> if (isButtonPress) triggerHotCue(DeckId.A, 0)
            DjAction.DECK_A_HOT_CUE_2 -> if (isButtonPress) triggerHotCue(DeckId.A, 1)
            DjAction.DECK_A_HOT_CUE_3 -> if (isButtonPress) triggerHotCue(DeckId.A, 2)
            DjAction.DECK_A_HOT_CUE_4 -> if (isButtonPress) triggerHotCue(DeckId.A, 3)
            DjAction.DECK_A_LOOP_TOGGLE -> if (isButtonPress) toggleAutoLoop(DeckId.A, 4f)

            DjAction.DECK_B_PLAY -> if (isButtonPress) togglePlay(DeckId.B)
            DjAction.DECK_B_CUE -> if (isButtonPress) triggerCue(DeckId.B)
            DjAction.DECK_B_SYNC -> if (isButtonPress) syncDeck(DeckId.B)
            DjAction.DECK_B_VINYL -> if (isButtonPress) toggleVinylMode(DeckId.B)
            DjAction.DECK_B_PFL -> if (isButtonPress) toggleCueMonitoring(DeckId.B)
            DjAction.DECK_B_JOG -> if (abs(relDelta) > 0f) {
                onJogDragDelta(DeckId.B, relDelta)
            }
            DjAction.DECK_B_PITCH -> setPitch(DeckId.B, (1f - norm) * 2f - 1f)
            DjAction.DECK_B_VOLUME -> setVolume(DeckId.B, norm)
            DjAction.DECK_B_GAIN -> setGain(DeckId.B, norm)
            DjAction.DECK_B_EQ_HIGH -> setEqHigh(DeckId.B, norm)
            DjAction.DECK_B_EQ_MID -> setEqMid(DeckId.B, norm)
            DjAction.DECK_B_EQ_LOW -> setEqLow(DeckId.B, norm)
            DjAction.DECK_B_FILTER -> setFilter(DeckId.B, norm)
            DjAction.DECK_B_HOT_CUE_1 -> if (isButtonPress) triggerHotCue(DeckId.B, 0)
            DjAction.DECK_B_HOT_CUE_2 -> if (isButtonPress) triggerHotCue(DeckId.B, 1)
            DjAction.DECK_B_HOT_CUE_3 -> if (isButtonPress) triggerHotCue(DeckId.B, 2)
            DjAction.DECK_B_HOT_CUE_4 -> if (isButtonPress) triggerHotCue(DeckId.B, 3)
            DjAction.DECK_B_LOOP_TOGGLE -> if (isButtonPress) toggleAutoLoop(DeckId.B, 4f)

            DjAction.CROSSFADER -> setCrossfader(norm)
            DjAction.MASTER_VOLUME -> setMasterGain(norm)
            DjAction.BROWSE_KNOB -> {
                val list = _uiState.value.tracks
                if (list.isNotEmpty() && abs(relDelta) > 0f) {
                    val idx = list.indexOfFirst { it.id == _uiState.value.selectedTrackId }.coerceAtLeast(0)
                    val step = if (relDelta > 0) 1 else -1
                    val next = (idx + step).coerceIn(0, list.lastIndex)
                    selectTrack(list[next].id)
                }
            }
            DjAction.LOAD_DECK_A -> if (isButtonPress) {
                _uiState.value.tracks.firstOrNull { it.id == _uiState.value.selectedTrackId }?.let {
                    loadTrack(DeckId.A, it)
                }
            }
            DjAction.LOAD_DECK_B -> if (isButtonPress) {
                _uiState.value.tracks.firstOrNull { it.id == _uiState.value.selectedTrackId }?.let {
                    loadTrack(DeckId.B, it)
                }
            }
        }
    }

    private fun deckState(id: DeckId): DeckState =
        if (id == DeckId.A) _uiState.value.deckA else _uiState.value.deckB

    private fun updateDeck(id: DeckId, transform: (DeckState) -> DeckState) {
        _uiState.update { st ->
            if (id == DeckId.A) st.copy(deckA = transform(st.deckA))
            else st.copy(deckB = transform(st.deckB))
        }
    }
}
