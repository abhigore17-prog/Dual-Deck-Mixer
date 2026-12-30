package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.min

/**
 * Decodes local audio files selected via zero-permission Storage Access Framework
 * (OpenDocument) into stereo 16-bit 44.1kHz PCM using MediaExtractor + MediaCodec.
 */
object LocalAudioDecoder {

    // Safety cap: 5 minutes stereo @ 44.1kHz (~52MB ShortArray max in tablet RAM)
    private const val MAX_DECODE_SECONDS = 300

    suspend fun inspectTrack(context: Context, uri: Uri): DjTrack = withContext(Dispatchers.IO) {
        var displayName = "Imported Track"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                displayName = c.getString(0)?.substringBeforeLast('.') ?: displayName
            }
        }

        val retriever = MediaMetadataRetriever()
        var title = displayName
        var artist = "Local File"
        var durationMs = 0L
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let {
                title = it
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let {
                artist = it
            }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            // Fallback to displayName
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }

        DjTrack(
            id = "local_${UUID.nameUUIDFromBytes(uri.toString().toByteArray())}",
            title = title,
            artist = artist,
            bpm = 124f,
            musicalKey = "—",
            durationMs = durationMs,
            isBuiltIn = false,
            uriString = uri.toString(),
            genre = "Imported",
        )
    }

    suspend fun decodeTrack(context: Context, track: DjTrack): Result<LoadedTrackAudio> = withContext(Dispatchers.IO) {
        if (track.isBuiltIn) {
            return@withContext Result.success(BuiltInDemoTracks.render(track))
        }
        val uriStr = track.uriString ?: return@withContext Result.failure(IllegalArgumentException("Missing audio URI"))
        val uri = Uri.parse(uriStr)

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                return@withContext Result.failure(IllegalStateException("No audio stream found in file"))
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val rawOut = ByteArrayOutputStream(1024 * 256)
            val maxRawBytes = srcRate * srcChannels * 2 * MAX_DECODE_SECONDS

            var inputDone = false
            var outputDone = false

            while (!outputDone && rawOut.size() < maxRawBytes) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val chunk = ByteArray(bufferInfo.size)
                        outBuf.get(chunk)
                        rawOut.write(chunk)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                }
            }

            val bytes = rawOut.toByteArray()
            val srcShorts = ShortArray(bytes.size / 2)
            java.nio.ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(srcShorts)
            val srcFrames = srcShorts.size / srcChannels

            val targetRate = BuiltInDemoTracks.SAMPLE_RATE
            val stereoPcm = resampleToStereo44k(srcShorts, srcFrames, srcChannels, srcRate, targetRate)
            val totalFrames = stereoPcm.size / 2

            val waveform = WaveformAnalyzer.analyze(stereoPcm, totalFrames, bins = 720)
            val detectedBpm = WaveformAnalyzer.estimateBpm(stereoPcm, totalFrames, targetRate)
            val updatedTrack = track.copy(
                bpm = detectedBpm,
                durationMs = (totalFrames * 1000L) / targetRate,
            )

            Result.success(LoadedTrackAudio(updatedTrack, targetRate, stereoPcm, totalFrames, waveform))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun resampleToStereo44k(
        src: ShortArray,
        srcFrames: Int,
        srcChannels: Int,
        srcRate: Int,
        dstRate: Int,
    ): ShortArray {
        if (srcFrames <= 0) return ShortArray(0)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val dstFrames = (srcFrames / ratio).toInt().coerceAtLeast(1)
        val out = ShortArray(dstFrames * 2)

        for (i in 0 until dstFrames) {
            val pos = i * ratio
            val idx0 = min(pos.toInt(), srcFrames - 1)
            val idx1 = min(idx0 + 1, srcFrames - 1)
            val frac = (pos - idx0).toFloat()

            val l0 = src[idx0 * srcChannels].toFloat()
            val l1 = src[idx1 * srcChannels].toFloat()
            val r0 = if (srcChannels >= 2) src[idx0 * srcChannels + 1].toFloat() else l0
            val r1 = if (srcChannels >= 2) src[idx1 * srcChannels + 1].toFloat() else l1

            out[i * 2] = (l0 + (l1 - l0) * frac).toInt().coerceIn(-32768, 32767).toShort()
            out[i * 2 + 1] = (r0 + (r1 - r0) * frac).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }
}
