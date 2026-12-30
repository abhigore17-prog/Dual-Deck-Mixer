package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class EngineTelemetry(
    val deckAPosFrames: Int = 0,
    val deckBPosFrames: Int = 0,
    val deckAPlaying: Boolean = false,
    val deckBPlaying: Boolean = false,
    val deckAVu: Float = 0f,
    val deckAVuPeak: Float = 0f,
    val deckBVu: Float = 0f,
    val deckBVuPeak: Float = 0f,
    val masterVuL: Float = 0f,
    val masterVuR: Float = 0f,
    val masterPeakL: Float = 0f,
    val masterPeakR: Float = 0f,
    val masterClipping: Boolean = false,
    val deckATempoGuide: GuideDirection = GuideDirection.NONE,
    val deckBTempoGuide: GuideDirection = GuideDirection.NONE,
    val deckABeatGuide: GuideDirection = GuideDirection.NONE,
    val deckBBeatGuide: GuideDirection = GuideDirection.NONE,
    val isRecording: Boolean = false,
    val recordingMs: Long = 0L,
)

class DeckChannelState(val id: DeckId, sampleRate: Int = 44100) {
    @Volatile var audio: LoadedTrackAudio? = null
    @Volatile var isPlaying: Boolean = false
    @Volatile var position: Double = 0.0
    @Volatile var baseBpm: Float = 124f
    @Volatile var pitchNormalized: Float = 0f
    @Volatile var pitchRange: PitchRange = PitchRange.RANGE_8
    @Volatile var volume: Float = 0.85f
    @Volatile var gain: Float = 0.5f
    @Volatile var eqHigh: Float = 0.5f
    @Volatile var eqMid: Float = 0.5f
    @Volatile var eqLow: Float = 0.5f
    @Volatile var filter: Float = 0.5f
    @Volatile var cueFrame: Int = 0
    @Volatile var loopActive: Boolean = false
    @Volatile var loopStartFrame: Int = 0
    @Volatile var loopEndFrame: Int = 0
    @Volatile var isScratching: Boolean = false
    @Volatile var scratchRate: Double = 0.0
    @Volatile var nudgeDelta: Double = 0.0
    @Volatile var vuLevel: Float = 0f
    @Volatile var vuPeak: Float = 0f
    @Volatile var stemVocalOn: Boolean = true
    @Volatile var stemInstrOn: Boolean = true
    @Volatile var stemBassOn: Boolean = true
    @Volatile var stemDrumsOn: Boolean = true
    @Volatile var fxType: DeckFxType = DeckFxType.NONE
    @Volatile var fxDepth: Float = 0.5f

    val dsp = DeckChannelStripDsp(sampleRate.toFloat())
    val stemIsolator = DeckStemIsolator(sampleRate.toFloat())
    val audioFx = DeckAudioFx(sampleRate.toFloat())

    val playbackRate: Double
        get() = (1.0 + pitchNormalized * pitchRange.percent).coerceIn(0.4, 2.0)

    val effectiveBpm: Float
        get() = (baseBpm * playbackRate).toFloat()

    fun resetForTrack(loaded: LoadedTrackAudio) {
        audio = loaded
        isPlaying = false
        position = 0.0
        baseBpm = loaded.track.bpm.coerceAtLeast(60f)
        cueFrame = 0
        loopActive = false
        loopStartFrame = 0
        loopEndFrame = 0
        scratchRate = 0.0
        nudgeDelta = 0.0
        dsp.reset()
        stemIsolator.reset()
        audioFx.reset()
    }

    fun clearTrack() {
        isPlaying = false
        audio = null
        position = 0.0
        cueFrame = 0
        loopActive = false
        loopStartFrame = 0
        loopEndFrame = 0
        scratchRate = 0.0
        nudgeDelta = 0.0
        vuLevel = 0f
        vuPeak = 0f
        dsp.reset()
        stemIsolator.reset()
        audioFx.reset()
    }
}

private class SamplerVoice(
    val pcm: ShortArray,
    var pos: Int = 0,
    var active: Boolean = false,
)

/**
 * Low-latency real-time dual-deck stereo audio mixing engine backed by Android AudioTrack.
 */
class DualDeckAudioEngine(
    private val sampleRate: Int = BuiltInDemoTracks.SAMPLE_RATE,
) {
    val deckA = DeckChannelState(DeckId.A, sampleRate)
    val deckB = DeckChannelState(DeckId.B, sampleRate)
    val recorder = MasterWavRecorder(sampleRate = sampleRate)

    @Volatile var crossfader: Float = 0.5f // 0=A, 0.5=Center, 1=B
    @Volatile var crossfaderCurve: CrossfaderCurve = CrossfaderCurve.SMOOTH
    @Volatile var masterGain: Float = 0.85f
    @Volatile var limiterEnabled: Boolean = true
    @Volatile var lowLatencyMode: Boolean = true

    @Volatile private var masterVuL = 0f
    @Volatile private var masterVuR = 0f
    @Volatile private var masterPeakL = 0f
    @Volatile private var masterPeakR = 0f
    @Volatile private var masterClipHold = 0

    private val samplerVoices = Array(4) { idx ->
        SamplerVoice(BuiltInDemoTracks.renderSamplerPad(idx))
    }

    @Volatile private var running = false
    private var audioThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    fun deck(id: DeckId): DeckChannelState = if (id == DeckId.A) deckA else deckB

    fun start() {
        if (running) return
        running = true

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(2048)

        val bufBytes = if (lowLatencyMode) minBuf * 2 else minBuf * 4

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setBufferSizeInBytes(bufBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        track.play()

        audioThread = Thread(::renderLoop, "InpulseDeckAudioThread").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        recorder.stop()
        try {
            audioThread?.join(500L)
        } catch (_: InterruptedException) {}
        audioThread = null
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null
    }

    fun beatJump(deckId: DeckId, beats: Float) {
        val ch = deck(deckId)
        val loaded = ch.audio ?: return
        val framesPerBeat = (sampleRate * 60.0) / ch.baseBpm.coerceAtLeast(60f)
        val delta = beats * framesPerBeat
        var next = ch.position + delta
        if (loaded.track.isBuiltIn) {
            next = ((next % loaded.totalFrames) + loaded.totalFrames) % loaded.totalFrames
        } else {
            next = next.coerceIn(0.0, (loaded.totalFrames - 1).coerceAtLeast(0).toDouble())
        }
        ch.position = next
    }

    fun triggerSampler(padIndex: Int) {
        if (padIndex !in samplerVoices.indices) return
        val voice = samplerVoices[padIndex]
        voice.pos = 0
        voice.active = true
    }

    fun syncDeckToOpposite(targetId: DeckId) {
        val target = deck(targetId)
        val source = deck(if (targetId == DeckId.A) DeckId.B else DeckId.A)
        if (source.audio == null || target.audio == null) return

        // Match BPM via pitch fader
        val desiredRate = source.effectiveBpm / target.baseBpm.coerceAtLeast(60f)
        val normalized = ((desiredRate - 1.0) / target.pitchRange.percent).toFloat().coerceIn(-1f, 1f)
        target.pitchNormalized = normalized

        // Gently phase-align beat position
        val srcFramesPerBeat = (sampleRate * 60.0) / source.effectiveBpm.coerceAtLeast(60f)
        val tgtFramesPerBeat = (sampleRate * 60.0) / target.effectiveBpm.coerceAtLeast(60f)
        val srcBeatFrac = (source.position % srcFramesPerBeat) / srcFramesPerBeat
        val tgtBeatIdx = kotlin.math.floor(target.position / tgtFramesPerBeat)
        val alignedPos = (tgtBeatIdx + srcBeatFrac) * tgtFramesPerBeat
        val maxF = (target.audio?.totalFrames ?: 1) - 1
        target.position = alignedPos.coerceIn(0.0, maxF.toDouble())
    }

    private fun renderLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val blockFrames = 512
        val outBuf = ShortArray(blockFrames * 2)
        val tmpStemA = FloatArray(2)
        val tmpStemB = FloatArray(2)
        val tmpFxA = FloatArray(2)
        val tmpFxB = FloatArray(2)

        while (running) {
            val (cfA, cfB) = computeCrossfaderGains(crossfader, crossfaderCurve)
            val mGain = masterGain

            deckA.dsp.updateParameters(deckA.gain, deckA.eqLow, deckA.eqMid, deckA.eqHigh, deckA.filter)
            deckB.dsp.updateParameters(deckB.gain, deckB.eqLow, deckB.eqMid, deckB.eqHigh, deckB.filter)

            var sumSqA = 0f
            var sumSqB = 0f
            var sumSqML = 0f
            var sumSqMR = 0f
            var clipped = false

            for (i in 0 until blockFrames) {
                val (aL, aR) = nextDeckSample(deckA)
                val (bL, bR) = nextDeckSample(deckB)

                // 1. Live 4-stem isolator (Vocal / Instr / Bass / Drums)
                deckA.stemIsolator.process(
                    aL, aR,
                    deckA.stemVocalOn, deckA.stemInstrOn, deckA.stemBassOn, deckA.stemDrumsOn,
                    tmpStemA,
                )
                deckB.stemIsolator.process(
                    bL, bR,
                    deckB.stemVocalOn, deckB.stemInstrOn, deckB.stemBassOn, deckB.stemDrumsOn,
                    tmpStemB,
                )

                // 2. Per-deck 3-band EQ, Trim & Sweep Filter
                val eqAL = deckA.dsp.processLeft(tmpStemA[0])
                val eqAR = deckA.dsp.processRight(tmpStemA[1])
                val eqBL = deckB.dsp.processLeft(tmpStemB[0])
                val eqBR = deckB.dsp.processRight(tmpStemB[1])

                // 3. Per-deck stereo FX Rack (Echo / Flanger / Gate / Bitcrush)
                deckA.audioFx.process(eqAL, eqAR, deckA.fxType, deckA.fxDepth, deckA.effectiveBpm, tmpFxA)
                deckB.audioFx.process(eqBL, eqBR, deckB.fxType, deckB.fxDepth, deckB.effectiveBpm, tmpFxB)

                val pAL = tmpFxA[0] * deckA.volume
                val pAR = tmpFxA[1] * deckA.volume
                val pBL = tmpFxB[0] * deckB.volume
                val pBR = tmpFxB[1] * deckB.volume

                val monoA = (pAL + pAR) * 0.5f
                val monoB = (pBL + pBR) * 0.5f
                sumSqA += monoA * monoA
                sumSqB += monoB * monoB

                var sL = pAL * cfA + pBL * cfB
                var sR = pAR * cfA + pBR * cfB

                // Mix one-shot FX sampler pads directly onto master bus
                for (v in samplerVoices) {
                    if (v.active) {
                        val idx = v.pos * 2
                        if (idx + 1 < v.pcm.size) {
                            sL += v.pcm[idx] * (0.75f / 32768f)
                            sR += v.pcm[idx + 1] * (0.75f / 32768f)
                            v.pos++
                        } else {
                            v.active = false
                        }
                    }
                }

                sL *= mGain
                sR *= mGain

                if (abs(sL) > 0.98f || abs(sR) > 0.98f) clipped = true

                if (limiterEnabled) {
                    sL = DeckChannelStripDsp.softLimit(sL)
                    sR = DeckChannelStripDsp.softLimit(sR)
                }

                sumSqML += sL * sL
                sumSqMR += sR * sR

                outBuf[i * 2] = (sL * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                outBuf[i * 2 + 1] = (sR * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            }

            // Stream master mix to WAV file when REC is active
            if (recorder.isRecording) {
                recorder.writeBlock(outBuf, outBuf.size)
            }

            // Smooth RMS & peak-hold VU tracking
            val rmsA = (sqrt(sumSqA / blockFrames) * 1.45f).coerceIn(0f, 1f)
            val rmsB = (sqrt(sumSqB / blockFrames) * 1.45f).coerceIn(0f, 1f)
            deckA.vuLevel = rmsA.coerceAtLeast(deckA.vuLevel * 0.80f)
            deckA.vuPeak = rmsA.coerceAtLeast((deckA.vuPeak - 0.018f).coerceAtLeast(0f))
            deckB.vuLevel = rmsB.coerceAtLeast(deckB.vuLevel * 0.80f)
            deckB.vuPeak = rmsB.coerceAtLeast((deckB.vuPeak - 0.018f).coerceAtLeast(0f))

            val rmsML = (sqrt(sumSqML / blockFrames) * 1.45f).coerceIn(0f, 1f)
            val rmsMR = (sqrt(sumSqMR / blockFrames) * 1.45f).coerceIn(0f, 1f)
            masterVuL = rmsML.coerceAtLeast(masterVuL * 0.82f)
            masterVuR = rmsMR.coerceAtLeast(masterVuR * 0.82f)
            masterPeakL = rmsML.coerceAtLeast((masterPeakL - 0.018f).coerceAtLeast(0f))
            masterPeakR = rmsMR.coerceAtLeast((masterPeakR - 0.018f).coerceAtLeast(0f))
            if (clipped) masterClipHold = 18 else if (masterClipHold > 0) masterClipHold--

            try {
                audioTrack?.write(outBuf, 0, outBuf.size, AudioTrack.WRITE_BLOCKING)
            } catch (_: Exception) {
                break
            }
        }
    }

    private fun nextDeckSample(d: DeckChannelState): Pair<Float, Float> {
        val loaded = d.audio ?: return 0f to 0f
        val pcm = loaded.stereoInterleaved
        val total = loaded.totalFrames
        if (total <= 2) return 0f to 0f

        val active = d.isPlaying || d.isScratching
        if (!active) return 0f to 0f

        val pos = d.position
        val i0 = pos.toInt().coerceIn(0, total - 1)
        val i1 = (i0 + 1).coerceIn(0, total - 1)
        val frac = (pos - i0).toFloat()

        val l = (pcm[i0 * 2] + (pcm[i1 * 2] - pcm[i0 * 2]) * frac) / 32768f
        val r = (pcm[i0 * 2 + 1] + (pcm[i1 * 2 + 1] - pcm[i0 * 2 + 1]) * frac) / 32768f

        val step = if (d.isScratching) {
            d.scratchRate
        } else {
            val nd = d.nudgeDelta
            if (abs(nd) > 0.0005) d.nudgeDelta = nd * 0.999 else d.nudgeDelta = 0.0
            d.playbackRate + nd
        }

        var nextPos = pos + step

        if (d.loopActive && d.loopEndFrame > d.loopStartFrame + 64) {
            if (nextPos >= d.loopEndFrame) {
                nextPos = d.loopStartFrame + (nextPos - d.loopEndFrame)
            } else if (nextPos < d.loopStartFrame) {
                nextPos = d.loopStartFrame.toDouble()
            }
        } else if (nextPos >= total) {
            // Built-in demo stems loop seamlessly so the mix never dies unexpectedly
            if (loaded.track.isBuiltIn) {
                nextPos -= total
            } else {
                nextPos = 0.0
                d.isPlaying = false
            }
        } else if (nextPos < 0.0) {
            nextPos = if (loaded.track.isBuiltIn) total + nextPos else 0.0
        }

        d.position = nextPos
        return l to r
    }

    private fun computeCrossfaderGains(pos: Float, curve: CrossfaderCurve): Pair<Float, Float> {
        val x = pos.coerceIn(0f, 1f)
        return when (curve) {
            CrossfaderCurve.SMOOTH -> {
                // Equal-power cosine curve
                val angle = x * (PI / 2.0)
                cos(angle).toFloat() to sin(angle).toFloat()
            }
            CrossfaderCurve.BLEND -> {
                (1f - x) to x
            }
            CrossfaderCurve.CUT -> {
                // Sharp scratch/turntablism curve
                val a = if (x > 0.88f) (1f - x) / 0.12f else 1f
                val b = if (x < 0.12f) x / 0.12f else 1f
                a.coerceIn(0f, 1f) to b.coerceIn(0f, 1f)
            }
        }
    }

    fun snapshotTelemetry(): EngineTelemetry {
        val bpmA = deckA.effectiveBpm
        val bpmB = deckB.effectiveBpm
        val bpmDiff = bpmA - bpmB

        val tempoGuideA = when {
            deckA.audio == null || deckB.audio == null -> GuideDirection.NONE
            abs(bpmDiff) < 0.25f -> GuideDirection.LOCKED
            bpmDiff < 0f -> GuideDirection.UP_OR_RIGHT   // speed up A
            else -> GuideDirection.DOWN_OR_LEFT          // slow down A
        }
        val tempoGuideB = when {
            deckA.audio == null || deckB.audio == null -> GuideDirection.NONE
            abs(bpmDiff) < 0.25f -> GuideDirection.LOCKED
            bpmDiff > 0f -> GuideDirection.UP_OR_RIGHT   // speed up B
            else -> GuideDirection.DOWN_OR_LEFT          // slow down B
        }

        // Beat phase comparison for jog wheel Beatmatch Guide arrows
        var beatGuideA = GuideDirection.NONE
        var beatGuideB = GuideDirection.NONE
        if (deckA.isPlaying && deckB.isPlaying && abs(bpmDiff) < 3.0f) {
            val fpbA = (sampleRate * 60.0) / bpmA.coerceAtLeast(60f)
            val fpbB = (sampleRate * 60.0) / bpmB.coerceAtLeast(60f)
            val phaseA = (deckA.position % fpbA) / fpbA
            val phaseB = (deckB.position % fpbB) / fpbB
            var delta = phaseA - phaseB
            if (delta > 0.5) delta -= 1.0
            if (delta < -0.5) delta += 1.0
            beatGuideA = when {
                abs(delta) < 0.06 -> GuideDirection.LOCKED
                delta < 0 -> GuideDirection.UP_OR_RIGHT
                else -> GuideDirection.DOWN_OR_LEFT
            }
            beatGuideB = when {
                abs(delta) < 0.06 -> GuideDirection.LOCKED
                delta > 0 -> GuideDirection.UP_OR_RIGHT
                else -> GuideDirection.DOWN_OR_LEFT
            }
        }

        return EngineTelemetry(
            deckAPosFrames = deckA.position.toInt(),
            deckBPosFrames = deckB.position.toInt(),
            deckAPlaying = deckA.isPlaying,
            deckBPlaying = deckB.isPlaying,
            deckAVu = deckA.vuLevel,
            deckAVuPeak = deckA.vuPeak,
            deckBVu = deckB.vuLevel,
            deckBVuPeak = deckB.vuPeak,
            masterVuL = masterVuL,
            masterVuR = masterVuR,
            masterPeakL = masterPeakL,
            masterPeakR = masterPeakR,
            masterClipping = masterClipHold > 0,
            deckATempoGuide = tempoGuideA,
            deckBTempoGuide = tempoGuideB,
            deckABeatGuide = beatGuideA,
            deckBBeatGuide = beatGuideB,
            isRecording = recorder.isRecording,
            recordingMs = recorder.recordedMs,
        )
    }
}
