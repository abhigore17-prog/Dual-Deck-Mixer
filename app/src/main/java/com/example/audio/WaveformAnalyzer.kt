package com.example.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

object WaveformAnalyzer {

    /**
     * Generates a 3-band color-coded waveform summary (bass/mid/high energy + overall peak)
     * from stereo interleaved 16-bit PCM.
     */
    fun analyze(stereoPcm: ShortArray, totalFrames: Int, bins: Int = 720): WaveformData {
        if (totalFrames <= 0 || stereoPcm.isEmpty() || bins <= 0) return WaveformData.EMPTY

        val actualBins = bins.coerceAtMost(totalFrames)
        val peaks = FloatArray(actualBins)
        val lows = FloatArray(actualBins)
        val mids = FloatArray(actualBins)
        val highs = FloatArray(actualBins)

        val framesPerBin = max(1, totalFrames / actualBins)

        // Lightweight one-pole crossover trackers for spectral coloring
        var lpState = 0f
        var prevSample = 0f
        val lpAlpha = 0.045f // ~300 Hz at 44.1kHz

        for (b in 0 until actualBins) {
            val startFrame = ((b.toLong() * totalFrames) / actualBins).toInt()
            val endFrame = (startFrame + framesPerBin).coerceAtMost(totalFrames)
            val step = max(1, (endFrame - startFrame) / 120)

            var maxAbs = 0f
            var lowSumSq = 0f
            var midSumSq = 0f
            var highSumSq = 0f
            var count = 0

            var f = startFrame
            while (f < endFrame) {
                val idx = f * 2
                if (idx + 1 >= stereoPcm.size) break
                val mono = (stereoPcm[idx] + stereoPcm[idx + 1]) * (0.5f / 32768f)
                val absVal = abs(mono)
                if (absVal > maxAbs) maxAbs = absVal

                // Low-pass proxy for bass energy
                lpState += lpAlpha * (mono - lpState)
                val hp = mono - prevSample // differentiator proxy for high frequencies
                prevSample = mono
                val mp = mono - lpState - hp * 0.45f

                lowSumSq += lpState * lpState
                midSumSq += mp * mp
                highSumSq += hp * hp
                count++
                f += step
            }

            if (count > 0) {
                peaks[b] = maxAbs.coerceIn(0f, 1f)
                lows[b] = sqrt(lowSumSq / count).coerceIn(0f, 1f)
                mids[b] = sqrt(midSumSq / count).coerceIn(0f, 1f)
                highs[b] = sqrt(highSumSq / count).coerceIn(0f, 1f)
            }
        }

        // Normalize overall peak so even quiet recordings look crisp
        val maxPeak = peaks.maxOrNull()?.takeIf { it > 0.02f } ?: 1f
        val maxBand = maxOf(
            lows.maxOrNull() ?: 0f,
            mids.maxOrNull() ?: 0f,
            highs.maxOrNull() ?: 0f,
        ).takeIf { it > 0.01f } ?: 1f

        for (i in 0 until actualBins) {
            peaks[i] = (peaks[i] / maxPeak).coerceIn(0f, 1f)
            lows[i] = (lows[i] / maxBand).coerceIn(0f, 1f)
            mids[i] = (mids[i] / maxBand).coerceIn(0f, 1f)
            highs[i] = (highs[i] / maxBand).coerceIn(0f, 1f)
        }

        return WaveformData(peaks, lows, mids, highs)
    }

    /**
     * Estimates BPM for imported tracks using bass-onset energy autocorrelation (90..165 BPM range).
     */
    fun estimateBpm(stereoPcm: ShortArray, totalFrames: Int, sampleRate: Int): Float {
        if (totalFrames < sampleRate * 4) return 124f

        val hopFrames = 512
        val maxAnalyzeFrames = minOf(totalFrames, sampleRate * 45)
        val envLen = maxAnalyzeFrames / hopFrames
        if (envLen < 32) return 124f

        val envelope = FloatArray(envLen)
        var lp = 0f
        var prevE = 0f

        for (i in 0 until envLen) {
            val start = i * hopFrames
            var sumSq = 0f
            var f = start
            val end = minOf(start + hopFrames, stereoPcm.size / 2)
            while (f < end) {
                val s = (stereoPcm[f * 2] + stereoPcm[f * 2 + 1]) * (0.5f / 32768f)
                lp += 0.05f * (s - lp)
                sumSq += lp * lp
                f += 4
            }
            val energy = sqrt(sumSq / max(1, (end - start) / 4))
            val onset = (energy - prevE).coerceAtLeast(0f)
            envelope[i] = onset
            prevE = energy
        }

        val envRate = sampleRate.toFloat() / hopFrames
        var bestBpm = 124f
        var bestScore = -1f

        for (bpmInt in 90..165) {
            val lag = (envRate * 60f / bpmInt).toInt()
            if (lag <= 0 || lag >= envLen / 2) continue
            var score = 0f
            var j = 0
            while (j + lag < envLen) {
                score += envelope[j] * envelope[j + lag]
                j++
            }
            if (score > bestScore) {
                bestScore = score
                bestBpm = bpmInt.toFloat()
            }
        }

        return bestBpm
    }
}
