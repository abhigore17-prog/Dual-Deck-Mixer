package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioBufferPreset
import com.example.audio.BuiltInDemoTracks
import com.example.audio.ConsolePreferences
import com.example.audio.CrossfaderCurve
import com.example.audio.DeckFxType
import com.example.audio.DeckId
import com.example.audio.DeckState
import com.example.audio.DualDeckAudioEngine
import com.example.audio.HeadphoneOutputMode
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

enum class ActiveOverlay {
    NONE,
    LIBRARY,
    MIDI_HUB,
    SETTINGS,
}

data class UsbAudioOutputSummary(
    val id: Int,
    val name: String,
    val maxChannels: Int,
    val supportsQuad: Boolean,
)

data class RecordedMix(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
) {
    val approxDurationMs: Long
        get() = ((sizeBytes - 44L).coerceAtLeast(0L) * 1000L) / (44100L * 4L)
}

data class DjUiState(
    val deckA: DeckState = DeckState(id = DeckId.A),
    val deckB: DeckState = DeckState(id = DeckId.B),
    val crossfader: Float = 0.5f,
    val crossfaderCurve: CrossfaderCurve = CrossfaderCurve.SMOOTH,
    val masterGain: Float = 0.85f,
    val masterCueMonitoring: Boolean = false,
    val headphoneOutputMode: HeadphoneOutputMode = HeadphoneOutputMode.STEREO_MASTER,
    val activeHeadphoneMode: HeadphoneOutputMode = HeadphoneOutputMode.STEREO_MASTER,
    val headphoneGain: Float = 0.85f,
    val headphoneMix: Float = 0.2f,
    val usbQuadActive: Boolean = false,
    val usbAudioOutputs: List<UsbAudioOutputSummary> = emptyList(),
    val masterVuL: Float = 0f,
    val masterVuR: Float = 0f,
    val masterPeakL: Float = 0f,
    val masterPeakR: Float = 0f,
    val masterClipping: Boolean = false,
    val limiterEnabled: Boolean = true,
    val beatmatchGuideEnabled: Boolean = true,
    val bufferPreset: AudioBufferPreset = AudioBufferPreset.LOW,
    val actualBufferFrames: Int = 0,
    val estimatedLatencyMs: Int = 0,
    val jogSensitivity: Float = 1.0f,
    val invertMidiJog: Boolean = false,
    val isShiftHeld: Boolean = false,
    val isShiftLatched: Boolean = false,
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
    val samplerLabels: List<String> = DEFAULT_SAMPLER_LABELS,
    val customSamplerSlots: Set<Int> = emptySet(),
    val isRecording: Boolean = false,
    val recordingMs: Long = 0L,
    val lastRecordingPath: String? = null,
    val recordings: List<RecordedMix> = emptyList(),
    val playingRecordingPath: String? = null,
    val isAutomixing: Boolean = false,
    val statusBanner: String? = null,
) {
    val isShiftActive: Boolean get() = isShiftHeld || isShiftLatched

    companion object {
        val DEFAULT_SAMPLER_LABELS = listOf("HORN", "RISER", "DROP", "CLAP")
    }
}

class DjViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val prefs = ConsolePreferences(application)
    private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val engine = DualDeckAudioEngine()
    private val midiManager = InpulseMidiManager(application) { type, ch, d1, d2 ->
        handleIncomingMidi(type, ch, d1, d2)
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshUsbAudioOutputs()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshUsbAudioOutputs()
        }
    }

    private val _uiState = MutableStateFlow(
        DjUiState(
            deckA = DeckState(id = DeckId.A, pitchRange = prefs.pitchRange),
            deckB = DeckState(id = DeckId.B, pitchRange = prefs.pitchRange),
            crossfaderCurve = prefs.crossfaderCurve,
            headphoneOutputMode = prefs.headphoneOutputMode,
            activeHeadphoneMode = prefs.headphoneOutputMode,
            headphoneGain = prefs.headphoneGain,
            headphoneMix = prefs.headphoneMix,
            limiterEnabled = prefs.limiterEnabled,
            beatmatchGuideEnabled = prefs.beatmatchGuideEnabled,
            bufferPreset = prefs.bufferPreset,
            jogSensitivity = prefs.jogSensitivity,
            invertMidiJog = prefs.invertMidiJog,
        ),
    )
    val uiState: StateFlow<DjUiState> = _uiState.asStateFlow()

    private val bindingMap = mutableMapOf<String, MidiBinding>()
    private var lastSyncedPlayA = false
    private var lastSyncedPlayB = false
    private var lastConnectedDeviceId: Int? = null
    @Volatile private var shiftHeldA = false
    @Volatile private var shiftHeldB = false
    private var automixJob: Job? = null
    private var previewPlayer: MediaPlayer? = null

    init {
        engine.crossfaderCurve = prefs.crossfaderCurve
        engine.deckA.pitchRange = prefs.pitchRange
        engine.deckB.pitchRange = prefs.pitchRange
        engine.limiterEnabled = prefs.limiterEnabled
        engine.headphoneGain = prefs.headphoneGain
        engine.headphoneMix = prefs.headphoneMix

        rebuildBindingMap(HerculesInpulse200Mk2Preset.defaultBindings)
        audioManager?.registerAudioDeviceCallback(audioDeviceCallback, null)
        refreshUsbAudioOutputs()
        val initialUsb = findBestUsbAudioOutput()
        val activeHp = engine.start(prefs.bufferPreset, prefs.headphoneOutputMode, initialUsb)
        _uiState.update { it.copy(activeHeadphoneMode = activeHp, usbQuadActive = activeHp == HeadphoneOutputMode.USB_QUAD) }
        midiManager.start()

        // Pre-load Deck A and Deck B with two beat-compatible club tracks so the DJ can play instantly
        loadTrack(DeckId.A, BuiltInDemoTracks.catalog[0])
        loadTrack(DeckId.B, BuiltInDemoTracks.catalog[1])

        // Restore any custom sampler clips saved via SAF picker
        restoreSavedCustomSamplers()
        refreshRecordings()

        // Observe MIDI device connection state & push initial LED states on connect
        viewModelScope.launch {
            midiManager.state.collect { conn ->
                val newId = conn.connectedDevice?.id
                _uiState.update { it.copy(midiState = conn) }
                if (newId != null && newId != lastConnectedDeviceId) {
                    lastConnectedDeviceId = newId
                    delay(120L)
                    syncAllControllerLeds()
                } else if (newId == null) {
                    lastConnectedDeviceId = null
                    shiftHeldA = false
                    shiftHeldB = false
                    _uiState.update { it.copy(isShiftHeld = false) }
                }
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
                            slicerCurrentBeat = t.deckASliceBeat,
                        ),
                        deckB = st.deckB.copy(
                            positionFrames = t.deckBPosFrames,
                            isPlaying = t.deckBPlaying,
                            vuLevel = t.deckBVu,
                            vuPeak = t.deckBVuPeak,
                            tempoGuide = t.deckBTempoGuide,
                            beatAlignGuide = t.deckBBeatGuide,
                            slicerCurrentBeat = t.deckBSliceBeat,
                        ),
                        masterVuL = t.masterVuL,
                        masterVuR = t.masterVuR,
                        masterPeakL = t.masterPeakL,
                        masterPeakR = t.masterPeakR,
                        masterClipping = t.masterClipping,
                        isRecording = t.isRecording,
                        recordingMs = t.recordingMs,
                        actualBufferFrames = t.actualBufferFrames,
                        estimatedLatencyMs = t.estimatedLatencyMs,
                        activeHeadphoneMode = t.activeHeadphoneMode,
                        usbQuadActive = t.usbQuadActive,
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
        stopRecordingPreview()
        try { audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback) } catch (_: Exception) {}
        midiManager.stop()
        engine.stop()
        super.onCleared()
    }

    private fun refreshUsbAudioOutputs() {
        val mgr = audioManager ?: return
        val usb = mgr.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter {
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
            }
            .map { d ->
                val maxCh = d.channelCounts.maxOrNull() ?: 2
                UsbAudioOutputSummary(
                    id = d.id,
                    name = d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB Audio Interface",
                    maxChannels = maxCh,
                    supportsQuad = maxCh >= 4,
                )
            }
        _uiState.update { it.copy(usbAudioOutputs = usb) }
    }

    private fun findBestUsbAudioOutput(): AudioDeviceInfo? {
        val mgr = audioManager ?: return null
        val devices = mgr.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter {
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
            }
        return devices.firstOrNull { (it.channelCounts.maxOrNull() ?: 2) >= 4 }
            ?: devices.firstOrNull {
                val n = it.productName?.toString()?.lowercase().orEmpty()
                n.contains("hercules") || n.contains("inpulse") || n.contains("djcontrol")
            }
            ?: devices.firstOrNull()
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

    fun syncAllControllerLeds() {
        val st = _uiState.value
        val dA = st.deckA
        val dB = st.deckB
        sendLedForAction(DjAction.DECK_A_PLAY, dA.isPlaying)
        sendLedForAction(DjAction.DECK_A_CUE, !dA.isPlaying && dA.track != null)
        sendLedForAction(DjAction.DECK_A_SYNC, dA.isSynced)
        sendLedForAction(DjAction.DECK_A_VINYL, dA.isVinylMode)
        sendLedForAction(DjAction.DECK_A_PFL, dA.isCueMonitoring)
        sendLedForAction(DjAction.DECK_A_LOOP_TOGGLE, dA.loopActive)
        sendLedForAction(DjAction.DECK_A_SHIFT, st.isShiftActive)
        sendLedForAction(DjAction.DECK_A_HOT_CUE_1, dA.hotCues.containsKey(0))
        sendLedForAction(DjAction.DECK_A_HOT_CUE_2, dA.hotCues.containsKey(1))
        sendLedForAction(DjAction.DECK_A_HOT_CUE_3, dA.hotCues.containsKey(2))
        sendLedForAction(DjAction.DECK_A_HOT_CUE_4, dA.hotCues.containsKey(3))

        sendLedForAction(DjAction.DECK_B_PLAY, dB.isPlaying)
        sendLedForAction(DjAction.DECK_B_CUE, !dB.isPlaying && dB.track != null)
        sendLedForAction(DjAction.DECK_B_SYNC, dB.isSynced)
        sendLedForAction(DjAction.DECK_B_VINYL, dB.isVinylMode)
        sendLedForAction(DjAction.DECK_B_PFL, dB.isCueMonitoring)
        sendLedForAction(DjAction.DECK_B_LOOP_TOGGLE, dB.loopActive)
        sendLedForAction(DjAction.DECK_B_SHIFT, st.isShiftActive)
        sendLedForAction(DjAction.DECK_B_HOT_CUE_1, dB.hotCues.containsKey(0))
        sendLedForAction(DjAction.DECK_B_HOT_CUE_2, dB.hotCues.containsKey(1))
        sendLedForAction(DjAction.DECK_B_HOT_CUE_3, dB.hotCues.containsKey(2))
        sendLedForAction(DjAction.DECK_B_HOT_CUE_4, dB.hotCues.containsKey(3))
        sendLedForAction(DjAction.MASTER_PFL, st.masterCueMonitoring)

        if (st.midiState.connectedDevice != null) {
            _uiState.update { it.copy(statusBanner = "Synced LEDs to ${st.midiState.connectedDevice.name}") }
        }
    }

    fun toggleShiftLatch() {
        _uiState.update { it.copy(isShiftLatched = !it.isShiftLatched) }
        val active = _uiState.value.isShiftActive
        sendLedForAction(DjAction.DECK_A_SHIFT, active)
        sendLedForAction(DjAction.DECK_B_SHIFT, active)
    }

    // --- Overlays & UI Navigation ---
    fun setOverlay(overlay: ActiveOverlay) {
        if (overlay != ActiveOverlay.LIBRARY) {
            stopRecordingPreview()
        } else {
            refreshRecordings()
        }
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
        val next = !deckState(deckId).isCueMonitoring
        engine.deck(deckId).cueMonitoring = next
        updateDeck(deckId) { it.copy(isCueMonitoring = next) }
        sendLedForAction(if (deckId == DeckId.A) DjAction.DECK_A_PFL else DjAction.DECK_B_PFL, next)
        if (next && _uiState.value.activeHeadphoneMode == HeadphoneOutputMode.STEREO_MASTER) {
            _uiState.update {
                it.copy(statusBanner = "Deck ${deckId.name} Cue ON — pick Split L/R or USB 4-Ch in Settings for headphones")
            }
        }
    }

    fun toggleMasterCueMonitoring() {
        val next = !_uiState.value.masterCueMonitoring
        engine.masterCueMonitoring = next
        _uiState.update { it.copy(masterCueMonitoring = next) }
        sendLedForAction(DjAction.MASTER_PFL, next)
    }

    fun setHeadphoneGain(gain: Float) {
        val v = gain.coerceIn(0f, 1f)
        prefs.headphoneGain = v
        engine.headphoneGain = v
        _uiState.update { it.copy(headphoneGain = v) }
    }

    fun setHeadphoneMix(mix: Float) {
        val v = mix.coerceIn(0f, 1f)
        prefs.headphoneMix = v
        engine.headphoneMix = v
        _uiState.update { it.copy(headphoneMix = v) }
    }

    fun setHeadphoneOutputMode(mode: HeadphoneOutputMode) {
        prefs.headphoneOutputMode = mode
        refreshUsbAudioOutputs()
        val usbDevice = findBestUsbAudioOutput()
        _uiState.update { it.copy(headphoneOutputMode = mode) }
        viewModelScope.launch {
            val active = withContext(Dispatchers.IO) {
                engine.restartWithHeadphoneMode(mode, usbDevice)
            }
            val banner = when {
                mode == HeadphoneOutputMode.USB_QUAD && active == HeadphoneOutputMode.SPLIT_MONO ->
                    "USB 4-Ch unsupported on this tablet — switched to Split L/R cable mode"
                mode == HeadphoneOutputMode.USB_QUAD ->
                    "USB 4-Channel active: Ch 1-2 Master · Ch 3-4 Headphones"
                mode == HeadphoneOutputMode.SPLIT_MONO ->
                    "Split L/R active: Left = Master · Right = Headphone Cue"
                else -> "Output set to Stereo Master"
            }
            _uiState.update {
                it.copy(
                    activeHeadphoneMode = active,
                    usbQuadActive = active == HeadphoneOutputMode.USB_QUAD,
                    statusBanner = banner,
                )
            }
        }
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
        val scaledDelta = angularDeltaRad * _uiState.value.jogSensitivity
        if (deckState(deckId).isVinylMode) {
            // Convert angle drag directly to scratch speed & sample jump
            val framesPerRev = ch.audio?.sampleRate?.times(1.8) ?: 79380.0
            val deltaFrames = (scaledDelta / (2.0 * Math.PI)) * framesPerRev
            val maxF = ((ch.audio?.totalFrames ?: 1) - 1).coerceAtLeast(0)
            ch.position = (ch.position + deltaFrames).coerceIn(0.0, maxF.toDouble())
            ch.scratchRate = (deltaFrames / 64.0).coerceIn(-6.0, 6.0)
        } else {
            // Pitch bend / tempo nudge
            ch.nudgeDelta = (scaledDelta * 0.45).coerceIn(-0.18, 0.18)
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
        prefs.pitchRange = range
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
        prefs.crossfaderCurve = curve
        engine.crossfaderCurve = curve
        _uiState.update { it.copy(crossfaderCurve = curve) }
    }

    fun setMasterGain(value: Float) {
        val v = value.coerceIn(0f, 1f)
        engine.masterGain = v
        _uiState.update { it.copy(masterGain = v) }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        prefs.limiterEnabled = enabled
        engine.limiterEnabled = enabled
        _uiState.update { it.copy(limiterEnabled = enabled) }
    }

    fun setBeatmatchGuideEnabled(enabled: Boolean) {
        prefs.beatmatchGuideEnabled = enabled
        _uiState.update { it.copy(beatmatchGuideEnabled = enabled) }
    }

    fun setJogSensitivity(sensitivity: Float) {
        val clamped = sensitivity.coerceIn(0.4f, 2.5f)
        prefs.jogSensitivity = clamped
        _uiState.update { it.copy(jogSensitivity = clamped) }
    }

    fun setInvertMidiJog(invert: Boolean) {
        prefs.invertMidiJog = invert
        _uiState.update { it.copy(invertMidiJog = invert) }
    }

    fun setAudioBufferPreset(preset: AudioBufferPreset) {
        if (_uiState.value.bufferPreset == preset) return
        prefs.bufferPreset = preset
        _uiState.update {
            it.copy(
                bufferPreset = preset,
                statusBanner = "Audio buffer → ${preset.label} (${preset.approxLatencyLabel})",
            )
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                engine.restartWithBufferPreset(preset)
            }
        }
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

    // --- Slip-Mode Beat Roll (1/2, 1/4, 1/8, 1/16) ---
    fun startBeatRoll(deckId: DeckId, beats: Float) {
        engine.startBeatRoll(deckId, beats)
        updateDeck(deckId) { it.copy(activeRollBeats = beats) }
    }

    fun stopBeatRoll(deckId: DeckId) {
        engine.stopBeatRoll(deckId)
        updateDeck(deckId) {
            it.copy(
                activeRollBeats = null,
                slicerHeldSlice = null,
                positionFrames = engine.deck(deckId).position.toInt(),
            )
        }
    }

    // --- Live 4-Beat Slicer ---
    fun startSlice(deckId: DeckId, sliceIndex: Int) {
        engine.startSlice(deckId, sliceIndex)
        updateDeck(deckId) { it.copy(slicerHeldSlice = sliceIndex) }
    }

    fun stopSlice(deckId: DeckId) {
        engine.stopSlice(deckId)
        updateDeck(deckId) {
            it.copy(
                slicerHeldSlice = null,
                activeRollBeats = null,
                positionFrames = engine.deck(deckId).position.toInt(),
            )
        }
    }

    // --- Custom Sampler Clip Loading (SAF zero-permission audio/*, capped at 8s stereo PCM) ---
    private fun restoreSavedCustomSamplers() {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            for (slot in 0 until 4) {
                val uriStr = prefs.getSamplerSlotUri(slot) ?: continue
                val name = prefs.getSamplerSlotName(slot) ?: "CLIP ${slot + 1}"
                val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: continue
                val inspected = LocalAudioDecoder.inspectTrack(ctx, uri)
                LocalAudioDecoder.decodeTrack(ctx, inspected).onSuccess { loaded ->
                    val maxShorts = loaded.sampleRate * 8 * 2
                    val clipped = if (loaded.stereoInterleaved.size > maxShorts) {
                        loaded.stereoInterleaved.copyOf(maxShorts)
                    } else {
                        loaded.stereoInterleaved
                    }
                    engine.setCustomSamplerPcm(slot, clipped)
                    _uiState.update { st ->
                        val updatedLabels = st.samplerLabels.toMutableList().apply { this[slot] = name }
                        st.copy(
                            samplerLabels = updatedLabels,
                            customSamplerSlots = st.customSamplerSlots + slot,
                        )
                    }
                }
            }
        }
    }

    fun loadCustomSampler(slot: Int, uri: Uri) {
        if (slot !in 0..3) return
        val ctx = getApplication<Application>()
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {}
        viewModelScope.launch {
            _uiState.update { it.copy(statusBanner = "Loading custom sample into Pad ${slot + 1}…") }
            val result = withContext(Dispatchers.IO) {
                val inspected = LocalAudioDecoder.inspectTrack(ctx, uri)
                LocalAudioDecoder.decodeTrack(ctx, inspected).map { loaded ->
                    val maxShorts = loaded.sampleRate * 8 * 2 // cap to 8s one-shot clip
                    val clipped = if (loaded.stereoInterleaved.size > maxShorts) {
                        loaded.stereoInterleaved.copyOf(maxShorts)
                    } else {
                        loaded.stereoInterleaved
                    }
                    val shortName = inspected.title
                        .replace(Regex("[^A-Za-z0-9 ]"), "")
                        .trim()
                        .take(7)
                        .uppercase()
                        .ifBlank { "CLIP ${slot + 1}" }
                    Pair(shortName, clipped)
                }
            }
            result.onSuccess { (shortName, pcm) ->
                engine.setCustomSamplerPcm(slot, pcm)
                prefs.setSamplerSlot(slot, uri.toString(), shortName)
                _uiState.update { st ->
                    val updatedLabels = st.samplerLabels.toMutableList().apply { this[slot] = shortName }
                    st.copy(
                        samplerLabels = updatedLabels,
                        customSamplerSlots = st.customSamplerSlots + slot,
                        statusBanner = "Loaded \"$shortName\" into Sampler Pad ${slot + 1}",
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(statusBanner = "Could not load audio clip into Sampler Pad ${slot + 1}") }
            }
        }
    }

    fun resetSamplerSlot(slot: Int) {
        if (slot !in 0..3) return
        engine.resetSamplerSlot(slot)
        prefs.setSamplerSlot(slot, null, null)
        _uiState.update { st ->
            val updatedLabels = st.samplerLabels.toMutableList().apply {
                this[slot] = DjUiState.DEFAULT_SAMPLER_LABELS[slot]
            }
            st.copy(
                samplerLabels = updatedLabels,
                customSamplerSlots = st.customSamplerSlots - slot,
                statusBanner = "Restored built-in FX on Sampler Pad ${slot + 1}",
            )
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

    // --- VirtualDJ Live WAV Mix Recorder & Recorded Mixes Manager ---
    fun toggleRecording() {
        if (engine.recorder.isRecording) {
            val saved = engine.recorder.stop()
            val kb = (saved?.length() ?: 0L) / 1024L
            refreshRecordings()
            _uiState.update {
                it.copy(
                    isRecording = false,
                    recordingMs = 0L,
                    lastRecordingPath = saved?.absolutePath,
                    statusBanner = if (saved != null) "Saved mix WAV (${kb} KB) · Open Crate → MIXES to play or share" else "Recording stopped",
                )
            }
        } else {
            val dir = File(getApplication<Application>().filesDir, "recordings")
            engine.recorder.start(dir)
            _uiState.update {
                it.copy(isRecording = true, recordingMs = 0L, statusBanner = "Recording live master mix to WAV…")
            }
        }
    }

    fun refreshRecordings() {
        val ctx = getApplication<Application>()
        val dirs = listOf(
            File(ctx.filesDir, "recordings"),
            File(ctx.cacheDir, "recordings"),
        )
        val found = dirs
            .filter { it.exists() && it.isDirectory }
            .flatMap { it.listFiles()?.toList().orEmpty() }
            .filter { it.isFile && it.extension.equals("wav", ignoreCase = true) && it.length() > 44L }
            .sortedByDescending { it.lastModified() }
            .map {
                RecordedMix(
                    path = it.absolutePath,
                    name = it.name,
                    sizeBytes = it.length(),
                    lastModifiedMs = it.lastModified(),
                )
            }
        _uiState.update { it.copy(recordings = found) }
    }

    fun togglePlayRecording(mix: RecordedMix) {
        if (_uiState.value.playingRecordingPath == mix.path) {
            stopRecordingPreview()
            return
        }
        stopRecordingPreview()
        val file = File(mix.path)
        if (!file.exists()) {
            refreshRecordings()
            return
        }
        try {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopRecordingPreview()
                }
                prepare()
                start()
            }
            previewPlayer = player
            _uiState.update { it.copy(playingRecordingPath = mix.path) }
        } catch (_: Exception) {
            stopRecordingPreview()
            _uiState.update { it.copy(statusBanner = "Could not play ${mix.name}") }
        }
    }

    fun stopRecordingPreview() {
        try {
            previewPlayer?.stop()
        } catch (_: Exception) {}
        try {
            previewPlayer?.release()
        } catch (_: Exception) {}
        previewPlayer = null
        _uiState.update { it.copy(playingRecordingPath = null) }
    }

    fun deleteRecording(mix: RecordedMix) {
        if (_uiState.value.playingRecordingPath == mix.path) {
            stopRecordingPreview()
        }
        runCatching { File(mix.path).delete() }
        refreshRecordings()
        _uiState.update { it.copy(statusBanner = "Deleted ${mix.name}") }
    }

    fun shareRecording(mix: RecordedMix) {
        val ctx = getApplication<Application>()
        val file = File(mix.path)
        if (!file.exists()) {
            refreshRecordings()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/wav"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Abhijeet DJ Mix - ${mix.name}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Recorded DJ Mix").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(chooser)
        } catch (_: Exception) {
            _uiState.update { it.copy(statusBanner = "Could not share ${mix.name}") }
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

        val shiftActive = _uiState.value.isShiftActive

        // Always detect Base-layer hardware Shift press/release first
        val baseBinding = synchronized(bindingMap) {
            bindingMap[MidiBinding.lookupKey(type, channel, data1, shiftLayer = false)]
        }
        if (baseBinding?.action == DjAction.DECK_A_SHIFT || baseBinding?.action == DjAction.DECK_B_SHIFT) {
            val pressed = type == MidiMessageType.NOTE_ON && data2 > 0
            if (baseBinding.action == DjAction.DECK_A_SHIFT) shiftHeldA = pressed else shiftHeldB = pressed
            val anyHeld = shiftHeldA || shiftHeldB
            _uiState.update { st ->
                st.copy(
                    isShiftHeld = anyHeld,
                    midiLog = (listOf(
                        MidiLogEvent(
                            timestampMs = System.currentTimeMillis(),
                            statusHex = statusHex,
                            channel = channel + 1,
                            type = type,
                            data1 = data1,
                            data2 = data2,
                            matchedAction = if (pressed) "${baseBinding.action.displayName} ON" else "${baseBinding.action.displayName} OFF",
                            shiftActive = anyHeld || st.isShiftLatched,
                        ),
                    ) + st.midiLog).take(20),
                )
            }
            sendLedForAction(baseBinding.action, pressed || _uiState.value.isShiftLatched)
            return
        }

        // Prioritize Shift-layer binding when Shift is held or latched; fallback to Base layer
        val binding = synchronized(bindingMap) {
            if (shiftActive) {
                bindingMap[MidiBinding.lookupKey(type, channel, data1, shiftLayer = true)] ?: baseBinding
            } else {
                baseBinding
            }
        }

        val event = MidiLogEvent(
            timestampMs = System.currentTimeMillis(),
            statusHex = statusHex,
            channel = channel + 1,
            type = type,
            data1 = data1,
            data2 = data2,
            matchedAction = binding?.action?.displayName,
            shiftActive = shiftActive,
        )
        _uiState.update { st -> st.copy(midiLog = (listOf(event) + st.midiLog).take(20)) }

        if (binding == null) return
        dispatchMidiAction(binding.action, type, data2)
    }

    private fun cycleDeckFx(deckId: DeckId) {
        val order = DeckFxType.entries
        val currentIdx = order.indexOf(deckState(deckId).fxType).coerceAtLeast(0)
        val next = order[(currentIdx + 1) % order.size]
        engine.deck(deckId).fxType = next
        updateDeck(deckId) { it.copy(fxType = next) }
    }

    private fun resetPitchToZero(deckId: DeckId) {
        setPitch(deckId, 0f)
        sendLedForAction(if (deckId == DeckId.A) DjAction.DECK_A_SYNC else DjAction.DECK_B_SYNC, false)
    }

    private fun stutterRestartDeck(deckId: DeckId) {
        val ch = engine.deck(deckId)
        if (ch.audio == null) return
        ch.position = ch.cueFrame.toDouble()
        ch.isPlaying = true
        updateDeck(deckId) { it.copy(positionFrames = ch.cueFrame, isPlaying = true) }
    }

    private fun dispatchMidiAction(action: DjAction, type: MidiMessageType, data2: Int) {
        val norm = data2 / 127f
        val isButtonPress = type == MidiMessageType.NOTE_ON && data2 > 0
        val polarity = if (_uiState.value.invertMidiJog) -1f else 1f
        // Relative MIDI jog encoding (Hercules: 1..63 clockwise, 65..127 counter-clockwise)
        val relDelta = when {
            data2 in 1..63 -> data2.toFloat() * 0.08f * polarity
            data2 in 65..127 -> -(128 - data2).toFloat() * 0.08f * polarity
            else -> 0f
        }

        when (action) {
            DjAction.DECK_A_SHIFT, DjAction.DECK_B_SHIFT -> Unit
            DjAction.DECK_A_PLAY -> if (isButtonPress) togglePlay(DeckId.A)
            DjAction.DECK_A_CUE -> if (isButtonPress) triggerCue(DeckId.A)
            DjAction.DECK_A_SYNC -> if (isButtonPress) syncDeck(DeckId.A)
            DjAction.DECK_A_VINYL -> if (isButtonPress) {
                toggleVinylMode(DeckId.A)
                sendLedForAction(DjAction.DECK_A_VINYL, deckState(DeckId.A).isVinylMode)
            }
            DjAction.DECK_A_PFL -> if (isButtonPress) toggleCueMonitoring(DeckId.A)
            DjAction.DECK_A_JOG -> if (abs(relDelta) > 0f) onJogDragDelta(DeckId.A, relDelta)
            DjAction.DECK_A_PITCH -> setPitch(DeckId.A, (1f - norm) * 2f - 1f)
            DjAction.DECK_A_VOLUME -> setVolume(DeckId.A, norm)
            DjAction.DECK_A_GAIN -> setGain(DeckId.A, norm)
            DjAction.DECK_A_EQ_HIGH -> setEqHigh(DeckId.A, norm)
            DjAction.DECK_A_EQ_MID -> setEqMid(DeckId.A, norm)
            DjAction.DECK_A_EQ_LOW -> setEqLow(DeckId.A, norm)
            DjAction.DECK_A_FILTER -> setFilter(DeckId.A, norm)
            DjAction.DECK_A_HOT_CUE_1 -> if (isButtonPress) {
                triggerHotCue(DeckId.A, 0)
                sendLedForAction(DjAction.DECK_A_HOT_CUE_1, true)
            }
            DjAction.DECK_A_HOT_CUE_2 -> if (isButtonPress) {
                triggerHotCue(DeckId.A, 1)
                sendLedForAction(DjAction.DECK_A_HOT_CUE_2, true)
            }
            DjAction.DECK_A_HOT_CUE_3 -> if (isButtonPress) {
                triggerHotCue(DeckId.A, 2)
                sendLedForAction(DjAction.DECK_A_HOT_CUE_3, true)
            }
            DjAction.DECK_A_HOT_CUE_4 -> if (isButtonPress) {
                triggerHotCue(DeckId.A, 3)
                sendLedForAction(DjAction.DECK_A_HOT_CUE_4, true)
            }
            DjAction.DECK_A_LOOP_TOGGLE -> if (isButtonPress) {
                toggleAutoLoop(DeckId.A, 4f)
                sendLedForAction(DjAction.DECK_A_LOOP_TOGGLE, deckState(DeckId.A).loopActive)
            }
            DjAction.DECK_A_SHIFT_PLAY -> if (isButtonPress) stutterRestartDeck(DeckId.A)
            DjAction.DECK_A_SHIFT_CUE -> if (isButtonPress) seekNormalized(DeckId.A, 0f)
            DjAction.DECK_A_SHIFT_SYNC -> if (isButtonPress) resetPitchToZero(DeckId.A)
            DjAction.DECK_A_SHIFT_LOOP -> if (isButtonPress) {
                exitLoop(DeckId.A)
                sendLedForAction(DjAction.DECK_A_LOOP_TOGGLE, false)
            }
            DjAction.DECK_A_SHIFT_VINYL -> if (isButtonPress) cycleDeckFx(DeckId.A)
            DjAction.DECK_A_SHIFT_PAD_1 -> if (isButtonPress) toggleStem(DeckId.A, 0)
            DjAction.DECK_A_SHIFT_PAD_2 -> if (isButtonPress) toggleStem(DeckId.A, 1)
            DjAction.DECK_A_SHIFT_PAD_3 -> if (isButtonPress) toggleStem(DeckId.A, 2)
            DjAction.DECK_A_SHIFT_PAD_4 -> if (isButtonPress) toggleStem(DeckId.A, 3)
            DjAction.DECK_A_SHIFT_JOG -> if (abs(relDelta) > 0f) onJogDragDelta(DeckId.A, relDelta * 3.5f)

            DjAction.DECK_B_PLAY -> if (isButtonPress) togglePlay(DeckId.B)
            DjAction.DECK_B_CUE -> if (isButtonPress) triggerCue(DeckId.B)
            DjAction.DECK_B_SYNC -> if (isButtonPress) syncDeck(DeckId.B)
            DjAction.DECK_B_VINYL -> if (isButtonPress) {
                toggleVinylMode(DeckId.B)
                sendLedForAction(DjAction.DECK_B_VINYL, deckState(DeckId.B).isVinylMode)
            }
            DjAction.DECK_B_PFL -> if (isButtonPress) toggleCueMonitoring(DeckId.B)
            DjAction.DECK_B_JOG -> if (abs(relDelta) > 0f) onJogDragDelta(DeckId.B, relDelta)
            DjAction.DECK_B_PITCH -> setPitch(DeckId.B, (1f - norm) * 2f - 1f)
            DjAction.DECK_B_VOLUME -> setVolume(DeckId.B, norm)
            DjAction.DECK_B_GAIN -> setGain(DeckId.B, norm)
            DjAction.DECK_B_EQ_HIGH -> setEqHigh(DeckId.B, norm)
            DjAction.DECK_B_EQ_MID -> setEqMid(DeckId.B, norm)
            DjAction.DECK_B_EQ_LOW -> setEqLow(DeckId.B, norm)
            DjAction.DECK_B_FILTER -> setFilter(DeckId.B, norm)
            DjAction.DECK_B_HOT_CUE_1 -> if (isButtonPress) {
                triggerHotCue(DeckId.B, 0)
                sendLedForAction(DjAction.DECK_B_HOT_CUE_1, true)
            }
            DjAction.DECK_B_HOT_CUE_2 -> if (isButtonPress) {
                triggerHotCue(DeckId.B, 1)
                sendLedForAction(DjAction.DECK_B_HOT_CUE_2, true)
            }
            DjAction.DECK_B_HOT_CUE_3 -> if (isButtonPress) {
                triggerHotCue(DeckId.B, 2)
                sendLedForAction(DjAction.DECK_B_HOT_CUE_3, true)
            }
            DjAction.DECK_B_HOT_CUE_4 -> if (isButtonPress) {
                triggerHotCue(DeckId.B, 3)
                sendLedForAction(DjAction.DECK_B_HOT_CUE_4, true)
            }
            DjAction.DECK_B_LOOP_TOGGLE -> if (isButtonPress) {
                toggleAutoLoop(DeckId.B, 4f)
                sendLedForAction(DjAction.DECK_B_LOOP_TOGGLE, deckState(DeckId.B).loopActive)
            }
            DjAction.DECK_B_SHIFT_PLAY -> if (isButtonPress) stutterRestartDeck(DeckId.B)
            DjAction.DECK_B_SHIFT_CUE -> if (isButtonPress) seekNormalized(DeckId.B, 0f)
            DjAction.DECK_B_SHIFT_SYNC -> if (isButtonPress) resetPitchToZero(DeckId.B)
            DjAction.DECK_B_SHIFT_LOOP -> if (isButtonPress) {
                exitLoop(DeckId.B)
                sendLedForAction(DjAction.DECK_B_LOOP_TOGGLE, false)
            }
            DjAction.DECK_B_SHIFT_VINYL -> if (isButtonPress) cycleDeckFx(DeckId.B)
            DjAction.DECK_B_SHIFT_PAD_1 -> if (isButtonPress) toggleStem(DeckId.B, 0)
            DjAction.DECK_B_SHIFT_PAD_2 -> if (isButtonPress) toggleStem(DeckId.B, 1)
            DjAction.DECK_B_SHIFT_PAD_3 -> if (isButtonPress) toggleStem(DeckId.B, 2)
            DjAction.DECK_B_SHIFT_PAD_4 -> if (isButtonPress) toggleStem(DeckId.B, 3)
            DjAction.DECK_B_SHIFT_JOG -> if (abs(relDelta) > 0f) onJogDragDelta(DeckId.B, relDelta * 3.5f)

            DjAction.CROSSFADER -> setCrossfader(norm)
            DjAction.MASTER_VOLUME -> setMasterGain(norm)
            DjAction.MASTER_PFL -> if (isButtonPress) toggleMasterCueMonitoring()
            DjAction.HEADPHONE_VOLUME -> setHeadphoneGain(norm)
            DjAction.HEADPHONE_MIX -> setHeadphoneMix(norm)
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
            DjAction.SHIFT_AUTOMIX -> if (isButtonPress) triggerAutomixTransition()
            DjAction.SHIFT_RECORD_TOGGLE -> if (isButtonPress) toggleRecording()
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
