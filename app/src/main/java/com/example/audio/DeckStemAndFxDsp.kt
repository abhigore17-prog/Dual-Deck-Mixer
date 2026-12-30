package com.example.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Real-time VirtualDJ-style 4-stem isolator using stereo Mid/Side + frequency crossovers:
 * - Bass: low-passed sub & bass (< 210 Hz)
 * - Drums: high transients (> 3.2 kHz) + transient punch from low-end
 * - Vocal: center-panned mid band (210 Hz .. 3.2 kHz)
 * - Instr: stereo-side mid band + upper harmonic bed
 * Zero extra allocations in the audio thread!
 */
class DeckStemIsolator(sampleRate: Float = 44100f) {
    private val lowAlpha = (1f - kotlin.math.exp(-2.0 * PI * 210.0 / sampleRate)).toFloat()
    private val midAlpha = (1f - kotlin.math.exp(-2.0 * PI * 3200.0 / sampleRate)).toFloat()

    private var lpL = 0f
    private var lpR = 0f
    private var mpL = 0f
    private var mpR = 0f

    // Fast transient follower to separate kick hits from sustained sub bass
    private var fastEnv = 0f
    private var slowEnv = 0f

    fun reset() {
        lpL = 0f; lpR = 0f
        mpL = 0f; mpR = 0f
        fastEnv = 0f; slowEnv = 0f
    }

    fun process(
        inL: Float,
        inR: Float,
        vocalOn: Boolean,
        instrOn: Boolean,
        bassOn: Boolean,
        drumsOn: Boolean,
        outPair: FloatArray,
    ) {
        if (vocalOn && instrOn && bassOn && drumsOn) {
            outPair[0] = inL
            outPair[1] = inR
            return
        }

        // Low band (bass / kick)
        lpL += lowAlpha * (inL - lpL)
        lpR += lowAlpha * (inR - lpR)

        // Mid+Low split at 3.2kHz
        mpL += midAlpha * (inL - mpL)
        mpR += midAlpha * (inR - mpR)

        val midBandL = mpL - lpL
        val midBandR = mpR - lpR
        val highBandL = inL - mpL
        val highBandR = inR - mpR

        // Transient detector for kick vs bassline separation
        val absLow = kotlin.math.abs((lpL + lpR) * 0.5f)
        fastEnv += if (absLow > fastEnv) 0.08f * (absLow - fastEnv) else 0.002f * (absLow - fastEnv)
        slowEnv += 0.0007f * (absLow - slowEnv)
        val drumKickWeight = ((fastEnv - slowEnv) * 4.5f).coerceIn(0f, 1f)

        val lowDrumL = lpL * drumKickWeight
        val lowDrumR = lpR * drumKickWeight
        val lowBassL = lpL * (1f - drumKickWeight)
        val lowBassR = lpR * (1f - drumKickWeight)

        // Mid / Side split for Vocal (center) vs Instruments (stereo width)
        val midCenter = (midBandL + midBandR) * 0.5f
        val midSide = (midBandL - midBandR) * 0.5f

        val gVoc = if (vocalOn) 1f else 0f
        val gIns = if (instrOn) 1f else 0f
        val gBas = if (bassOn) 1f else 0f
        val gDrm = if (drumsOn) 1f else 0f

        outPair[0] = midCenter * gVoc + midSide * gIns + lowBassL * gBas + (lowDrumL + highBandL) * gDrm
        outPair[1] = midCenter * gVoc - midSide * gIns + lowBassR * gBas + (lowDrumR + highBandR) * gDrm
    }
}

/**
 * Real-time per-deck stereo DJ FX rack:
 * - ECHO: BPM-synced stereo dotted/half-beat feedback delay
 * - FLANGE: LFO-modulated short comb filter sweep
 * - GATE: BPM-synced rhythmic trance/stutter gate
 * - CRUSH: Bitcrush & warm drive saturation
 */
class DeckAudioFx(private val sampleRate: Float = 44100f) {
    private val maxDelayFrames = (sampleRate * 1.2f).toInt()
    private val delayL = FloatArray(maxDelayFrames)
    private val delayR = FloatArray(maxDelayFrames)
    private var writeIdx = 0

    private var lfoPhase = 0.0
    private var gatePhase = 0.0
    private var crushCounter = 0
    private var holdL = 0f
    private var holdR = 0f

    fun reset() {
        delayL.fill(0f)
        delayR.fill(0f)
        writeIdx = 0
        lfoPhase = 0.0
        gatePhase = 0.0
        crushCounter = 0
        holdL = 0f
        holdR = 0f
    }

    fun process(
        inL: Float,
        inR: Float,
        fxType: DeckFxType,
        depth: Float,
        bpm: Float,
        outPair: FloatArray,
    ) {
        val d = depth.coerceIn(0f, 1f)
        if (fxType == DeckFxType.NONE || d < 0.02f) {
            // Keep delay line softly updated so switching to ECHO feels immediate
            delayL[writeIdx] = 0f
            delayR[writeIdx] = 0f
            writeIdx = (writeIdx + 1) % maxDelayFrames
            outPair[0] = inL
            outPair[1] = inR
            return
        }

        val safeBpm = bpm.coerceIn(60f, 190f)
        when (fxType) {
            DeckFxType.ECHO -> {
                // 3/4 beat echo delay
                val delaySamples = ((sampleRate * 60f / safeBpm) * 0.75f).toInt()
                    .coerceIn(1200, maxDelayFrames - 2)
                val readIdx = (writeIdx - delaySamples + maxDelayFrames) % maxDelayFrames
                val wetL = delayL[readIdx]
                val wetR = delayR[readIdx]
                val feedback = 0.25f + d * 0.50f
                delayL[writeIdx] = (inL + wetL * feedback).coerceIn(-1.2f, 1.2f)
                delayR[writeIdx] = (inR + wetR * feedback).coerceIn(-1.2f, 1.2f)
                writeIdx = (writeIdx + 1) % maxDelayFrames
                outPair[0] = inL + wetL * d * 0.78f
                outPair[1] = inR + wetR * d * 0.78f
            }

            DeckFxType.FLANGE -> {
                lfoPhase += (0.28 + d * 0.9) / sampleRate
                if (lfoPhase >= 1.0) lfoPhase -= 1.0
                val sweep = (0.5 + 0.5 * sin(2.0 * PI * lfoPhase)).toFloat()
                val modDelay = (35f + sweep * (140f + d * 240f)).toInt().coerceIn(10, 800)
                val readIdx = (writeIdx - modDelay + maxDelayFrames) % maxDelayFrames
                val wetL = delayL[readIdx]
                val wetR = delayR[readIdx]
                delayL[writeIdx] = (inL + wetL * 0.45f * d).coerceIn(-1.2f, 1.2f)
                delayR[writeIdx] = (inR + wetR * 0.45f * d).coerceIn(-1.2f, 1.2f)
                writeIdx = (writeIdx + 1) % maxDelayFrames
                outPair[0] = inL * (1f - d * 0.35f) + wetL * d * 0.8f
                outPair[1] = inR * (1f - d * 0.35f) + wetR * d * 0.8f
            }

            DeckFxType.GATE -> {
                // BPM-synced 1/16 note chopper gate
                val chopsPerSec = (safeBpm / 60.0) * 4.0
                gatePhase += chopsPerSec / sampleRate
                if (gatePhase >= 1.0) gatePhase -= 1.0
                val duty = 0.52 - d * 0.25
                val gateOpen = if (gatePhase < duty) 1f else (1f - d * 0.94f)
                outPair[0] = inL * gateOpen
                outPair[1] = inR * gateOpen
            }

            DeckFxType.CRUSH -> {
                val holdStep = 1 + (d * 10f).toInt()
                if (crushCounter % holdStep == 0) {
                    val steps = (32f - d * 24f).coerceAtLeast(4f)
                    holdL = kotlin.math.round(inL * steps) / steps
                    holdR = kotlin.math.round(inR * steps) / steps
                }
                crushCounter++
                val drive = 1f + d * 2.2f
                outPair[0] = tanh((holdL * drive).toDouble()).toFloat() * (1f - d * 0.15f)
                outPair[1] = tanh((holdR * drive).toDouble()).toFloat() * (1f - d * 0.15f)
            }

            DeckFxType.NONE -> {
                outPair[0] = inL
                outPair[1] = inR
            }
        }
    }
}
