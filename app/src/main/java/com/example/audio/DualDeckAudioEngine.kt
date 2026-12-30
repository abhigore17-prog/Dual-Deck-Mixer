package com.example.audio

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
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
    val actualBufferFrames: Int = 0,
    val estimatedLatencyMs: Int = 0,
    val activeHeadphoneMode: HeadphoneOutputMode = HeadphoneOutputMode.STEREO_MASTER,
    val usbQuadActive: Boolean = false,
    val deckASliceBeat: Int = 0,
    val deckBSliceBeat: Int = 0,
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
    @Volatile var cueMonitoring: Boolean = false
    // Slip-mode Beat Roll & Slicer state
    @Volatile var rollActive: Boolean = false
    @Volatile var rollStartFrame: Int = 0
    @Volatile var rollEndFrame: Int = 0
    @Volatile var rollSlipPosition: Double = 0.0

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
        rollActive = false
        rollSlipPosition = 0.0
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
        rollActive = false
        rollSlipPosition = 0.0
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
    @Volatile var pcm: ShortArray,
    @Volatile var pos: Int = 0,
    @Volatile var active: Boolean = false,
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
    @Volatile var bufferPreset: AudioBufferPreset = AudioBufferPreset.LOW
    @Volatile var headphoneOutputMode: HeadphoneOutputMode = HeadphoneOutputMode.STEREO_MASTER
    @Volatile var activeHeadphoneMode: HeadphoneOutputMode = HeadphoneOutputMode.STEREO_MASTER
    @Volatile var masterCueMonitoring: Boolean = false
    @Volatile var headphoneGain: Float = 0.85f
    @Volatile var headphoneMix: Float = 0.2f
    @Volatile private var preferredUsbDevice: AudioDeviceInfo? = null
    @Volatile private var actualBufferFrames: Int = 0
    @Volatile private var estimatedLatencyMs: Int = 0
    @Volatile private var usbQuadActive: Boolean = false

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

    fun start(
        preset: AudioBufferPreset = bufferPreset,
        outputMode: HeadphoneOutputMode = headphoneOutputMode,
        usbDevice: AudioDeviceInfo? = preferredUsbDevice,
    ): HeadphoneOutputMode {
        if (running) return activeHeadphoneMode
        bufferPreset = preset
        headphoneOutputMode = outputMode
        preferredUsbDevice = usbDevice

        var resolvedMode = outputMode
        var track: AudioTrack? = null

        if (outputMode == HeadphoneOutputMode.USB_QUAD) {
            track = tryBuildAudioTrack(
                channelMask = AudioFormat.CHANNEL_OUT_QUAD,
                channels = 4,
                preset = preset,
                preferredDevice = usbDevice,
            )
            if (track != null) {
                usbQuadActive = true
                resolvedMode = HeadphoneOutputMode.USB_QUAD
            } else {
                // Gracefully fall back to Split L/R mono if the OS/device rejects 4-ch output
                usbQuadActive = false
                resolvedMode = HeadphoneOutputMode.SPLIT_MONO
            }
        } else {
            usbQuadActive = false
        }

        if (track == null) {
            track = tryBuildAudioTrack(
                channelMask = AudioFormat.CHANNEL_OUT_STEREO,
                channels = 2,
                preset = preset,
                preferredDevice = if (outputMode == HeadphoneOutputMode.STEREO_MASTER) null else usbDevice,
            )
        }

        if (track == null) return activeHeadphoneMode

        activeHeadphoneMode = resolvedMode
        audioTrack = track
        running = true
        track.play()

        audioThread = Thread(::renderLoop, "InpulseDeckAudioThread").apply {
            isDaemon = true
            start()
        }
        return resolvedMode
    }

    private fun tryBuildAudioTrack(
        channelMask: Int,
        channels: Int,
        preset: AudioBufferPreset,
        preferredDevice: AudioDeviceInfo?,
    ): AudioTrack? {
        return try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                channelMask,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) return null
            val safeMin = minBuf.coerceAtLeast(1024 * channels * 2)
            val bufBytes = safeMin * preset.multiplier
            val bytesPerFrame = channels * 2 // 16-bit PCM

            val builder = AudioTrack.Builder()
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
                        .setChannelMask(channelMask)
                        .build(),
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                (preset == AudioBufferPreset.ULTRA_LOW || preset == AudioBufferPreset.LOW)
            ) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }

            val built = builder.build()
            if (built.state != AudioTrack.STATE_INITIALIZED) {
                built.release()
                return null
            }
            if (preferredDevice != null) {
                built.setPreferredDevice(preferredDevice)
            }
            actualBufferFrames = bufBytes / bytesPerFrame
            estimatedLatencyMs = ((actualBufferFrames * 1000f) / sampleRate).toInt().coerceAtLeast(5)
            built
        } catch (_: Exception) {
            null
        }
    }

    fun restartWithBufferPreset(preset: AudioBufferPreset) {
        if (bufferPreset == preset && running) return
        stopAudioOnly()
        start(preset, headphoneOutputMode, preferredUsbDevice)
    }

    fun restartWithHeadphoneMode(
        mode: HeadphoneOutputMode,
        usbDevice: AudioDeviceInfo?,
    ): HeadphoneOutputMode {
        stopAudioOnly()
        return start(bufferPreset, mode, usbDevice)
    }

    private fun stopAudioOnly() {
        running = false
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

    fun stop() {
        recorder.stop()
        stopAudioOnly()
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

    fun startBeatRoll(deckId: DeckId, beats: Float) {
        val ch = deck(deckId)
        val loaded = ch.audio ?: return
        val framesPerBeat = (sampleRate * 60.0) / ch.baseBpm.coerceAtLeast(60f)
        val rollLen = (framesPerBeat * beats).toInt().coerceAtLeast(512)
        val start = ch.position.toInt().coerceIn(0, (loaded.totalFrames - 512).coerceAtLeast(0))
        val end = (start + rollLen).coerceAtMost(loaded.totalFrames)
        if (!ch.rollActive) {
            ch.rollSlipPosition = ch.position
        }
        ch.rollStartFrame = start
        ch.rollEndFrame = end
        ch.rollActive = true
    }

    fun stopBeatRoll(deckId: DeckId) {
        val ch = deck(deckId)
        if (!ch.rollActive) return
        val loaded = ch.audio
        ch.rollActive = false
        if (loaded != null) {
            var slip = ch.rollSlipPosition
            if (loaded.track.isBuiltIn && loaded.totalFrames > 0) {
                slip = ((slip % loaded.totalFrames) + loaded.totalFrames) % loaded.totalFrames
            } else {
                slip = slip.coerceIn(0.0, (loaded.totalFrames - 1).coerceAtLeast(0).toDouble())
            }
            ch.position = slip
        }
    }

    fun startSlice(deckId: DeckId, sliceIndex: Int) {
        val ch = deck(deckId)
        val loaded = ch.audio ?: return
        val idx = sliceIndex.coerceIn(0, 3)
        val framesPerBeat = (sampleRate * 60.0) / ch.baseBpm.coerceAtLeast(60f)
        val barLen = framesPerBeat * 4.0
        val currentRef = if (ch.rollActive) ch.rollSlipPosition else ch.position
        val barStart = kotlin.math.floor(currentRef / barLen) * barLen
        val sliceStart = (barStart + idx * framesPerBeat).toInt()
            .coerceIn(0, (loaded.totalFrames - 512).coerceAtLeast(0))
        val sliceEnd = (sliceStart + framesPerBeat.toInt()).coerceAtMost(loaded.totalFrames)
        if (!ch.rollActive) {
            ch.rollSlipPosition = ch.position
        }
        ch.position = sliceStart.toDouble()
        ch.rollStartFrame = sliceStart
        ch.rollEndFrame = sliceEnd
        ch.rollActive = true
    }

    fun stopSlice(deckId: DeckId) = stopBeatRoll(deckId)

    fun triggerSampler(padIndex: Int) {
        if (padIndex !in samplerVoices.indices) return
        val voice = samplerVoices[padIndex]
        voice.pos = 0
        voice.active = true
    }

    fun setCustomSamplerPcm(padIndex: Int, pcm: ShortArray) {
        if (padIndex !in samplerVoices.indices || pcm.size < 2) return
        val voice = samplerVoices[padIndex]
        voice.active = false
        voice.pos = 0
        voice.pcm = pcm
    }

    fun resetSamplerSlot(padIndex: Int) {
        if (padIndex !in samplerVoices.indices) return
        val voice = samplerVoices[padIndex]
        voice.active = false
        voice.pos = 0
        voice.pcm = BuiltInDemoTracks.renderSamplerPad(padIndex)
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
        val blockFrames = bufferPreset.blockFrames
        val mode = activeHeadphoneMode
        val isQuad = mode == HeadphoneOutputMode.USB_QUAD && usbQuadActive
        val masterRecordBuf = ShortArray(blockFrames * 2) // Always true stereo master for WAV recorder
        val outBuf = if (isQuad) ShortArray(blockFrames * 4) else ShortArray(blockFrames * 2)
        val tmpStemA = FloatArray(2)
        val tmpStemB = FloatArray(2)
        val tmpFxA = FloatArray(2)
        val tmpFxB = FloatArray(2)

        while (running) {
            val (cfA, cfB) = computeCrossfaderGains(crossfader, crossfaderCurve)
            val mGain = masterGain
            val hpGain = headphoneGain
            val hpMix = headphoneMix
            val cueA = deckA.cueMonitoring
            val cueB = deckB.cueMonitoring
            val cueMaster = masterCueMonitoring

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

                val mShortL = (sL * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                val mShortR = (sR * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                masterRecordBuf[i * 2] = mShortL
                masterRecordBuf[i * 2 + 1] = mShortR

                // Pre-fader headphone PFL cue bus (works even when channel fader or crossfader is closed!)
                var cueL = 0f
                var cueR = 0f
                if (cueA) {
                    cueL += tmpFxA[0]
                    cueR += tmpFxA[1]
                }
                if (cueB) {
                    cueL += tmpFxB[0]
                    cueR += tmpFxB[1]
                }
                val hasDeckCue = cueA || cueB
                val hpL: Float
                val hpR: Float
                if (cueMaster && !hasDeckCue) {
                    hpL = sL * hpGain
                    hpR = sR * hpGain
                } else if (cueMaster && hasDeckCue) {
                    hpL = (cueL * (1f - hpMix * 0.6f) + sL * (0.4f + hpMix * 0.6f)) * hpGain
                    hpR = (cueR * (1f - hpMix * 0.6f) + sR * (0.4f + hpMix * 0.6f)) * hpGain
                } else if (hasDeckCue) {
                    hpL = (cueL * (1f - hpMix) + sL * hpMix) * hpGain
                    hpR = (cueR * (1f - hpMix) + sR * hpMix) * hpGain
                } else {
                    hpL = 0f
                    hpR = 0f
                }

                val safeHpL = if (limiterEnabled) DeckChannelStripDsp.softLimit(hpL) else hpL
                val safeHpR = if (limiterEnabled) DeckChannelStripDsp.softLimit(hpR) else hpR

                when {
                    isQuad -> {
                        // Ch 1-2: Master Stereo | Ch 3-4: Headphone Cue Stereo
                        val base = i * 4
                        outBuf[base] = mShortL
                        outBuf[base + 1] = mShortR
                        outBuf[base + 2] = (safeHpL * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                        outBuf[base + 3] = (safeHpR * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    }
                    mode == HeadphoneOutputMode.SPLIT_MONO -> {
                        // Left Ear/Speaker = Master Mono | Right Ear/Headphones = Cue/PFL Mono
                        val mMono = ((sL + sR) * 0.5f * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                        val cMono = ((safeHpL + safeHpR) * 0.5f * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                        outBuf[i * 2] = mMono
                        outBuf[i * 2 + 1] = cMono
                    }
                    else -> {
                        outBuf[i * 2] = mShortL
                        outBuf[i * 2 + 1] = mShortR
                    }
                }
            }

            // Stream true stereo master mix to WAV file (never split-mono or headphone cue!)
            if (recorder.isRecording) {
                recorder.writeBlock(masterRecordBuf, masterRecordBuf.size)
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

        // Advance silent slip playhead while Beat Roll / Slicer is held
        if (d.rollActive) {
            d.rollSlipPosition += step
            if (loaded.track.isBuiltIn && d.rollSlipPosition >= total) {
                d.rollSlipPosition -= total
            } else if (!loaded.track.isBuiltIn && d.rollSlipPosition >= total) {
                d.rollSlipPosition = (total - 1).toDouble()
            }
        }

        if (d.rollActive && d.rollEndFrame > d.rollStartFrame + 64) {
            if (nextPos >= d.rollEndFrame) {
                nextPos = d.rollStartFrame + (nextPos - d.rollEndFrame) % (d.rollEndFrame - d.rollStartFrame)
            } else if (nextPos < d.rollStartFrame) {
                nextPos = d.rollStartFrame.toDouble()
            }
        } else if (d.loopActive && d.loopEndFrame > d.loopStartFrame + 64) {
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
            actualBufferFrames = actualBufferFrames,
            estimatedLatencyMs = estimatedLatencyMs,
            activeHeadphoneMode = activeHeadphoneMode,
            usbQuadActive = usbQuadActive,
            deckASliceBeat = computeCurrentSliceBeat(deckA),
            deckBSliceBeat = computeCurrentSliceBeat(deckB),
        )
    }

    private fun computeCurrentSliceBeat(d: DeckChannelState): Int {
        if (d.audio == null) return 0
        val fpb = (sampleRate * 60.0) / d.baseBpm.coerceAtLeast(60f)
        val pos = if (d.rollActive) d.rollSlipPosition else d.position
        return (kotlin.math.floor(pos / fpb).toInt() % 4 + 4) % 4
    }
}
