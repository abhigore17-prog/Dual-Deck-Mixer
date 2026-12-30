package com.example.audio

enum class DeckId { A, B }

enum class CrossfaderCurve(val label: String) {
    SMOOTH("Smooth"),
    BLEND("Blend"),
    CUT("Cut / Scratch"),
}

enum class PitchRange(val percent: Float, val label: String) {
    RANGE_8(0.08f, "±8%"),
    RANGE_16(0.16f, "±16%"),
    RANGE_50(0.50f, "±50%"),
}

enum class HeadphoneOutputMode(val label: String, val shortLabel: String) {
    STEREO_MASTER("Master Only", "MSTR"),
    SPLIT_MONO("Split L/R Cable", "SPLIT"),
    USB_QUAD("USB 4-Channel", "4-CH"),
}

enum class PadMode(val label: String) {
    HOT_CUE("CUE"),
    AUTO_LOOP("LOOP"),
    BEAT_ROLL("ROLL"),
    SLICER("SLICE"),
    STEMS("STEM"),
    BEAT_JUMP("JUMP"),
    SAMPLER("SMP"),
}

enum class DeckFxType(val label: String) {
    NONE("OFF"),
    ECHO("ECHO"),
    FLANGE("FLNG"),
    GATE("GATE"),
    CRUSH("CRSH"),
}

enum class GuideDirection {
    NONE,
    DOWN_OR_LEFT,
    UP_OR_RIGHT,
    LOCKED,
}

data class HotCue(
    val slot: Int, // 0..3
    val samplePosition: Int,
    val label: String = "CUE ${slot + 1}",
)

data class WaveformData(
    val peaks: FloatArray,
    val lowEnergy: FloatArray,
    val midEnergy: FloatArray,
    val highEnergy: FloatArray,
) {
    val size: Int get() = peaks.size

    companion object {
        val EMPTY = WaveformData(FloatArray(0), FloatArray(0), FloatArray(0), FloatArray(0))
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WaveformData) return false
        return peaks.contentEquals(other.peaks)
    }

    override fun hashCode(): Int = peaks.contentHashCode()
}

data class DjTrack(
    val id: String,
    val title: String,
    val artist: String,
    val bpm: Float,
    val musicalKey: String,
    val durationMs: Long,
    val isBuiltIn: Boolean,
    val uriString: String? = null,
    val genre: String = "",
    val builtInPresetIndex: Int = 0,
    val firstBeatOffsetMs: Long = 0L,
)

class LoadedTrackAudio(
    val track: DjTrack,
    val sampleRate: Int,
    val stereoInterleaved: ShortArray, // L, R, L, R ...
    val totalFrames: Int,
    val waveform: WaveformData,
) {
    val durationMs: Long
        get() = if (sampleRate > 0) (totalFrames * 1000L) / sampleRate else track.durationMs
}

data class DeckState(
    val id: DeckId,
    val track: DjTrack? = null,
    val waveform: WaveformData = WaveformData.EMPTY,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val isSynced: Boolean = false,
    val isVinylMode: Boolean = true,
    val isCueMonitoring: Boolean = false,
    val positionFrames: Int = 0,
    val totalFrames: Int = 0,
    val sampleRate: Int = 44100,
    val baseBpm: Float = 120f,
    val effectiveBpm: Float = 120f,
    val pitchNormalized: Float = 0f, // -1f..1f within current PitchRange
    val pitchRange: PitchRange = PitchRange.RANGE_8,
    val volume: Float = 0.85f,       // 0..1
    val gain: Float = 0.5f,          // 0..1 (0.5 = 0dB)
    val eqHigh: Float = 0.5f,        // 0..1 (0.5 = 0dB)
    val eqMid: Float = 0.5f,         // 0..1 (0.5 = 0dB)
    val eqLow: Float = 0.5f,         // 0..1 (0.5 = 0dB)
    val filter: Float = 0.5f,        // 0..1 (0.0=LPF, 0.5=flat, 1.0=HPF)
    val cuePointFrame: Int = 0,
    val hotCues: Map<Int, HotCue> = emptyMap(),
    val loopActive: Boolean = false,
    val loopStartFrame: Int = 0,
    val loopEndFrame: Int = 0,
    val loopBeats: Float? = null,
    val vuLevel: Float = 0f,         // 0..1
    val vuPeak: Float = 0f,          // 0..1
    val padMode: PadMode = PadMode.HOT_CUE,
    val tempoGuide: GuideDirection = GuideDirection.NONE,
    val beatAlignGuide: GuideDirection = GuideDirection.NONE,
    val isScratching: Boolean = false,
    // VirtualDJ-style Live Stems Isolator
    val stemVocalOn: Boolean = true,
    val stemInstrOn: Boolean = true,
    val stemBassOn: Boolean = true,
    val stemDrumsOn: Boolean = true,
    // VirtualDJ-style Deck FX Rack
    val fxType: DeckFxType = DeckFxType.NONE,
    val fxDepth: Float = 0.5f,
    // Beat Roll & Slicer live state
    val activeRollBeats: Float? = null,
    val slicerCurrentBeat: Int = 0, // 0..3 highlighted slice in 4-beat bar
    val slicerHeldSlice: Int? = null,
) {
    val progress: Float
        get() = if (totalFrames > 0) (positionFrames.toFloat() / totalFrames).coerceIn(0f, 1f) else 0f

    val elapsedMs: Long
        get() = if (sampleRate > 0) (positionFrames * 1000L) / sampleRate else 0L

    val durationMs: Long
        get() = if (sampleRate > 0) (totalFrames * 1000L) / sampleRate else (track?.durationMs ?: 0L)

    val remainingMs: Long
        get() = (durationMs - elapsedMs).coerceAtLeast(0L)

    val pitchPercentDisplay: Float
        get() = pitchNormalized * pitchRange.percent * 100f

    val hasAnyStemMuted: Boolean
        get() = !stemVocalOn || !stemInstrOn || !stemBassOn || !stemDrumsOn

    val platterAngleDegrees: Float
        get() {
            // 33.33 RPM = 1.8 seconds per revolution
            val seconds = if (sampleRate > 0) positionFrames.toDouble() / sampleRate else 0.0
            return ((seconds / 1.8) * 360.0 % 360.0).toFloat()
        }
}

/**
 * Camelot Wheel harmonic mixing matcher (e.g., 8A matches 8A, 7A, 9A, 8B).
 */
object CamelotHelper {
    private val pattern = Regex("^([1-9]|1[0-2])([ABab])$")

    fun isHarmonicMatch(keyA: String?, keyB: String?): Boolean {
        if (keyA.isNullOrBlank() || keyB.isNullOrBlank()) return false
        val mA = pattern.matchEntire(keyA.trim()) ?: return false
        val mB = pattern.matchEntire(keyB.trim()) ?: return false
        val numA = mA.groupValues[1].toInt()
        val letA = mA.groupValues[2].uppercase()
        val numB = mB.groupValues[1].toInt()
        val letB = mB.groupValues[2].uppercase()
        if (numA == numB) return true // Same key or relative A<->B
        val diff = kotlin.math.abs(numA - numB)
        val adjacent = diff == 1 || diff == 11 // Circular wheel 12 <-> 1
        return adjacent && letA == letB
    }
}
