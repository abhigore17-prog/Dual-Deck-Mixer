package com.example.audio

import android.content.Context
import android.content.SharedPreferences

/**
 * Selectable real-time AudioTrack buffer sizes balancing latency vs. CPU headroom.
 */
enum class AudioBufferPreset(
    val label: String,
    val multiplier: Int,
    val blockFrames: Int,
    val approxLatencyLabel: String,
) {
    ULTRA_LOW("Ultra Low", 1, 256, "~11 ms"),
    LOW("Low", 2, 512, "~23 ms"),
    BALANCED("Balanced", 3, 512, "~35 ms"),
    SAFE("Safe", 4, 1024, "~46 ms"),
}

/**
 * Lightweight local preference store for DJ console & hardware controller tuning.
 */
class ConsolePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var crossfaderCurve: CrossfaderCurve
        get() = runCatching {
            CrossfaderCurve.valueOf(prefs.getString(KEY_XF_CURVE, CrossfaderCurve.SMOOTH.name) ?: "")
        }.getOrDefault(CrossfaderCurve.SMOOTH)
        set(value) = prefs.edit().putString(KEY_XF_CURVE, value.name).apply()

    var pitchRange: PitchRange
        get() = runCatching {
            PitchRange.valueOf(prefs.getString(KEY_PITCH_RANGE, PitchRange.RANGE_8.name) ?: "")
        }.getOrDefault(PitchRange.RANGE_8)
        set(value) = prefs.edit().putString(KEY_PITCH_RANGE, value.name).apply()

    var bufferPreset: AudioBufferPreset
        get() = runCatching {
            AudioBufferPreset.valueOf(prefs.getString(KEY_BUFFER_PRESET, AudioBufferPreset.LOW.name) ?: "")
        }.getOrDefault(AudioBufferPreset.LOW)
        set(value) = prefs.edit().putString(KEY_BUFFER_PRESET, value.name).apply()

    var jogSensitivity: Float
        get() = prefs.getFloat(KEY_JOG_SENS, 1.0f).coerceIn(0.4f, 2.5f)
        set(value) = prefs.edit().putFloat(KEY_JOG_SENS, value.coerceIn(0.4f, 2.5f)).apply()

    var invertMidiJog: Boolean
        get() = prefs.getBoolean(KEY_INVERT_JOG, false)
        set(value) = prefs.edit().putBoolean(KEY_INVERT_JOG, value).apply()

    var limiterEnabled: Boolean
        get() = prefs.getBoolean(KEY_LIMITER, true)
        set(value) = prefs.edit().putBoolean(KEY_LIMITER, value).apply()

    var beatmatchGuideEnabled: Boolean
        get() = prefs.getBoolean(KEY_BEAT_GUIDE, true)
        set(value) = prefs.edit().putBoolean(KEY_BEAT_GUIDE, value).apply()

    var headphoneOutputMode: HeadphoneOutputMode
        get() = runCatching {
            HeadphoneOutputMode.valueOf(
                prefs.getString(KEY_HP_MODE, HeadphoneOutputMode.STEREO_MASTER.name) ?: "",
            )
        }.getOrDefault(HeadphoneOutputMode.STEREO_MASTER)
        set(value) = prefs.edit().putString(KEY_HP_MODE, value.name).apply()

    var headphoneGain: Float
        get() = prefs.getFloat(KEY_HP_GAIN, 0.85f).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat(KEY_HP_GAIN, value.coerceIn(0f, 1f)).apply()

    var headphoneMix: Float
        get() = prefs.getFloat(KEY_HP_MIX, 0.2f).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat(KEY_HP_MIX, value.coerceIn(0f, 1f)).apply()

    fun getSamplerSlotUri(slot: Int): String? =
        prefs.getString("${KEY_SAMPLER_URI_PREFIX}$slot", null)

    fun getSamplerSlotName(slot: Int): String? =
        prefs.getString("${KEY_SAMPLER_NAME_PREFIX}$slot", null)

    fun setSamplerSlot(slot: Int, uriString: String?, displayName: String?) {
        val editor = prefs.edit()
        if (uriString == null) {
            editor.remove("${KEY_SAMPLER_URI_PREFIX}$slot")
            editor.remove("${KEY_SAMPLER_NAME_PREFIX}$slot")
        } else {
            editor.putString("${KEY_SAMPLER_URI_PREFIX}$slot", uriString)
            editor.putString("${KEY_SAMPLER_NAME_PREFIX}$slot", displayName)
        }
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "inpulse_deck_prefs"
        private const val KEY_XF_CURVE = "crossfader_curve"
        private const val KEY_PITCH_RANGE = "pitch_range"
        private const val KEY_BUFFER_PRESET = "buffer_preset"
        private const val KEY_JOG_SENS = "jog_sensitivity"
        private const val KEY_INVERT_JOG = "invert_midi_jog"
        private const val KEY_LIMITER = "limiter_enabled"
        private const val KEY_BEAT_GUIDE = "beatmatch_guide_enabled"
        private const val KEY_HP_MODE = "headphone_output_mode"
        private const val KEY_HP_GAIN = "headphone_gain"
        private const val KEY_HP_MIX = "headphone_mix"
        private const val KEY_SAMPLER_URI_PREFIX = "sampler_uri_"
        private const val KEY_SAMPLER_NAME_PREFIX = "sampler_name_"
    }
}
