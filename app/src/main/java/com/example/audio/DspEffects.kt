package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Stereo biquad filter used for DJ 3-band EQ (kill/boost) and bipolar sweep filter.
 */
class StereoBiquad {
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f

    private var x1L = 0f
    private var x2L = 0f
    private var y1L = 0f
    private var y2L = 0f

    private var x1R = 0f
    private var x2R = 0f
    private var y1R = 0f
    private var y2R = 0f

    private var bypass = true

    fun reset() {
        x1L = 0f; x2L = 0f; y1L = 0f; y2L = 0f
        x1R = 0f; x2R = 0f; y1R = 0f; y2R = 0f
    }

    fun setBypass() {
        bypass = true
    }

    fun setLowShelf(sampleRate: Float, freq: Float, gainDb: Float, slope: Float = 0.9f) {
        if (kotlin.math.abs(gainDb) < 0.1f) { bypass = true; return }
        bypass = false
        val a = 10.0.pow(gainDb / 40.0).toFloat()
        val w0 = (2.0 * PI * freq / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = (sinW0 / 2f) * sqrt((a + 1f / a) * (1f / slope - 1f) + 2f).coerceAtLeast(0.001f)
        val twoSqrtAAlpha = 2f * sqrt(a) * alpha

        val invA0 = 1f / ((a + 1f) + (a - 1f) * cosW0 + twoSqrtAAlpha)
        b0 = (a * ((a + 1f) - (a - 1f) * cosW0 + twoSqrtAAlpha)) * invA0
        b1 = (2f * a * ((a - 1f) - (a + 1f) * cosW0)) * invA0
        b2 = (a * ((a + 1f) - (a - 1f) * cosW0 - twoSqrtAAlpha)) * invA0
        a1 = (-2f * ((a - 1f) + (a + 1f) * cosW0)) * invA0
        a2 = ((a + 1f) + (a - 1f) * cosW0 - twoSqrtAAlpha) * invA0
    }

    fun setPeaking(sampleRate: Float, freq: Float, gainDb: Float, q: Float = 0.9f) {
        if (kotlin.math.abs(gainDb) < 0.1f) { bypass = true; return }
        bypass = false
        val a = 10.0.pow(gainDb / 40.0).toFloat()
        val w0 = (2.0 * PI * freq / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2f * q)

        val invA0 = 1f / (1f + alpha / a)
        b0 = (1f + alpha * a) * invA0
        b1 = (-2f * cosW0) * invA0
        b2 = (1f - alpha * a) * invA0
        a1 = (-2f * cosW0) * invA0
        a2 = (1f - alpha / a) * invA0
    }

    fun setHighShelf(sampleRate: Float, freq: Float, gainDb: Float, slope: Float = 0.9f) {
        if (kotlin.math.abs(gainDb) < 0.1f) { bypass = true; return }
        bypass = false
        val a = 10.0.pow(gainDb / 40.0).toFloat()
        val w0 = (2.0 * PI * freq / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = (sinW0 / 2f) * sqrt((a + 1f / a) * (1f / slope - 1f) + 2f).coerceAtLeast(0.001f)
        val twoSqrtAAlpha = 2f * sqrt(a) * alpha

        val invA0 = 1f / ((a + 1f) - (a - 1f) * cosW0 + twoSqrtAAlpha)
        b0 = (a * ((a + 1f) + (a - 1f) * cosW0 + twoSqrtAAlpha)) * invA0
        b1 = (-2f * a * ((a - 1f) + (a + 1f) * cosW0)) * invA0
        b2 = (a * ((a + 1f) + (a - 1f) * cosW0 - twoSqrtAAlpha)) * invA0
        a1 = (2f * ((a - 1f) - (a + 1f) * cosW0)) * invA0
        a2 = ((a + 1f) - (a - 1f) * cosW0 - twoSqrtAAlpha) * invA0
    }

    fun setLowPass(sampleRate: Float, freq: Float, q: Float = 1.15f) {
        bypass = false
        val f = freq.coerceIn(60f, sampleRate * 0.45f)
        val w0 = (2.0 * PI * f / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2f * q)

        val invA0 = 1f / (1f + alpha)
        b0 = ((1f - cosW0) * 0.5f) * invA0
        b1 = (1f - cosW0) * invA0
        b2 = b0
        a1 = (-2f * cosW0) * invA0
        a2 = (1f - alpha) * invA0
    }

    fun setHighPass(sampleRate: Float, freq: Float, q: Float = 1.15f) {
        bypass = false
        val f = freq.coerceIn(25f, sampleRate * 0.42f)
        val w0 = (2.0 * PI * f / sampleRate).toFloat()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2f * q)

        val invA0 = 1f / (1f + alpha)
        b0 = ((1f + cosW0) * 0.5f) * invA0
        b1 = (-(1f + cosW0)) * invA0
        b2 = b0
        a1 = (-2f * cosW0) * invA0
        a2 = (1f - alpha) * invA0
    }

    fun processLeft(x: Float): Float {
        if (bypass) return x
        val y = b0 * x + b1 * x1L + b2 * x2L - a1 * y1L - a2 * y2L
        x2L = x1L; x1L = x
        y2L = y1L; y1L = if (y.isFinite()) y else 0f
        return y1L
    }

    fun processRight(x: Float): Float {
        if (bypass) return x
        val y = b0 * x + b1 * x1R + b2 * x2R - a1 * y1R - a2 * y2R
        x2R = x1R; x1R = x
        y2R = y1R; y1R = if (y.isFinite()) y else 0f
        return y1R
    }
}

/**
 * Per-deck DJ channel strip DSP:
 * Gain/Trim -> 3-Band EQ (Low 250Hz, Mid 1.2kHz, High 4.5kHz) -> Bipolar Sweep Filter (LPF/HPF)
 */
class DeckChannelStripDsp(private val sampleRate: Float = 44100f) {
    private val lowEq = StereoBiquad()
    private val midEq = StereoBiquad()
    private val highEq = StereoBiquad()
    private val sweepFilter = StereoBiquad()

    private var lastLow = -1f
    private var lastMid = -1f
    private var lastHigh = -1f
    private var lastFilter = -1f

    private var lowKillGain = 1f
    private var midKillGain = 1f
    private var highKillGain = 1f
    private var trimGain = 1f

    fun reset() {
        lowEq.reset()
        midEq.reset()
        highEq.reset()
        sweepFilter.reset()
    }

    fun updateParameters(gain: Float, eqLow: Float, eqMid: Float, eqHigh: Float, filter: Float) {
        // Trim gain: 0.0 -> -18dB, 0.5 -> 0dB, 1.0 -> +9dB
        val gainDb = if (gain < 0.5f) (gain - 0.5f) * 36f else (gain - 0.5f) * 18f
        trimGain = 10.0.pow(gainDb / 20.0).toFloat()

        if (kotlin.math.abs(eqLow - lastLow) > 0.004f) {
            lastLow = eqLow
            val db = knobToEqDb(eqLow)
            lowKillGain = if (eqLow < 0.03f) 0.15f else 1f
            lowEq.setLowShelf(sampleRate, 240f, db)
        }
        if (kotlin.math.abs(eqMid - lastMid) > 0.004f) {
            lastMid = eqMid
            val db = knobToEqDb(eqMid)
            midKillGain = if (eqMid < 0.03f) 0.35f else 1f
            midEq.setPeaking(sampleRate, 1200f, db, 0.85f)
        }
        if (kotlin.math.abs(eqHigh - lastHigh) > 0.004f) {
            lastHigh = eqHigh
            val db = knobToEqDb(eqHigh)
            highKillGain = if (eqHigh < 0.03f) 0.45f else 1f
            highEq.setHighShelf(sampleRate, 4200f, db)
        }
        if (kotlin.math.abs(filter - lastFilter) > 0.004f) {
            lastFilter = filter
            when {
                filter < 0.46f -> {
                    // Exponential sweep from 16kHz down to 90Hz
                    val t = (filter / 0.46f).coerceIn(0f, 1f)
                    val freq = 90f * (16000f / 90f).toDouble().pow(t.toDouble()).toFloat()
                    sweepFilter.setLowPass(sampleRate, freq, 1.35f)
                }
                filter > 0.54f -> {
                    // Exponential sweep from 40Hz up to 7.5kHz
                    val t = ((filter - 0.54f) / 0.46f).coerceIn(0f, 1f)
                    val freq = 40f * (7500f / 40f).toDouble().pow(t.toDouble()).toFloat()
                    sweepFilter.setHighPass(sampleRate, freq, 1.35f)
                }
                else -> sweepFilter.setBypass()
            }
        }
    }

    private fun knobToEqDb(v: Float): Float {
        return when {
            v <= 0.02f -> -28f
            v < 0.5f -> -26f * (1f - v / 0.5f)
            else -> 10f * ((v - 0.5f) / 0.5f)
        }
    }

    fun processLeft(sample: Float): Float {
        var s = sample * trimGain
        s = lowEq.processLeft(s)
        s = midEq.processLeft(s)
        s = highEq.processLeft(s)
        s = sweepFilter.processLeft(s)
        return s * lowKillGain * midKillGain * highKillGain
    }

    fun processRight(sample: Float): Float {
        var s = sample * trimGain
        s = lowEq.processRight(s)
        s = midEq.processRight(s)
        s = highEq.processRight(s)
        s = sweepFilter.processRight(s)
        return s * lowKillGain * midKillGain * highKillGain
    }

    companion object {
        fun softLimit(sample: Float): Float {
            return if (sample > -0.8f && sample < 0.8f) {
                sample
            } else {
                tanh(sample.toDouble()).toFloat()
            }
        }
    }
}
