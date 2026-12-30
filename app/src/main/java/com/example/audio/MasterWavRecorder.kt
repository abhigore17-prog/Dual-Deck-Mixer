package com.example.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Streams real master stereo 16-bit 44.1kHz PCM output straight to a valid .wav file
 * (VirtualDJ-style live mix recorder) with zero runtime storage permissions.
 */
class MasterWavRecorder(
    private val sampleRate: Int = BuiltInDemoTracks.SAMPLE_RATE,
    private val channels: Int = 2,
) {
    @Volatile var isRecording: Boolean = false
        private set
    @Volatile var recordedFrames: Long = 0L
        private set

    private var raf: RandomAccessFile? = null
    var lastFile: File? = null
        private set

    private val byteBuf = ByteBuffer.allocate(1024 * 8).order(ByteOrder.LITTLE_ENDIAN)

    val recordedMs: Long
        get() = (recordedFrames * 1000L) / sampleRate

    @Synchronized
    fun start(outputDir: File): File {
        stop()
        if (!outputDir.exists()) outputDir.mkdirs()
        val file = File(outputDir, "inpulse_mix_${System.currentTimeMillis()}.wav")
        val handle = RandomAccessFile(file, "rw")
        // Write 44-byte placeholder WAV header
        handle.write(ByteArray(44))
        raf = handle
        lastFile = file
        recordedFrames = 0L
        isRecording = true
        return file
    }

    @Synchronized
    fun writeBlock(stereoInterleaved: ShortArray, countShorts: Int) {
        if (!isRecording) return
        val handle = raf ?: return
        try {
            val bytesNeeded = countShorts * 2
            val buf = if (bytesNeeded <= byteBuf.capacity()) byteBuf else {
                ByteBuffer.allocate(bytesNeeded).order(ByteOrder.LITTLE_ENDIAN)
            }
            buf.clear()
            for (i in 0 until countShorts) {
                buf.putShort(stereoInterleaved[i])
            }
            handle.write(buf.array(), 0, bytesNeeded)
            recordedFrames += countShorts / channels
        } catch (_: Exception) {
            // Stop cleanly on disk error
            stop()
        }
    }

    @Synchronized
    fun stop(): File? {
        if (!isRecording && raf == null) return lastFile
        isRecording = false
        val handle = raf
        raf = null
        val file = lastFile
        if (handle != null && file != null) {
            try {
                val dataBytes = (recordedFrames * channels * 2L).coerceAtLeast(0L)
                val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                header.put("RIFF".toByteArray(Charsets.US_ASCII))
                header.putInt((36L + dataBytes).toInt())
                header.put("WAVE".toByteArray(Charsets.US_ASCII))
                header.put("fmt ".toByteArray(Charsets.US_ASCII))
                header.putInt(16) // PCM chunk size
                header.putShort(1) // AudioFormat = PCM
                header.putShort(channels.toShort())
                header.putInt(sampleRate)
                header.putInt(sampleRate * channels * 2)
                header.putShort((channels * 2).toShort())
                header.putShort(16) // bits per sample
                header.put("data".toByteArray(Charsets.US_ASCII))
                header.putInt(dataBytes.toInt())
                handle.seek(0L)
                handle.write(header.array())
                handle.close()
            } catch (_: Exception) {}
        }
        return file
    }
}
