package com.speakup.app.data.audio

import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object WavHeaderHelper {
    const val HEADER_SIZE_BYTES = 44

    fun buildHeader(
        pcmDataLength: Long,
        sampleRate: Int = 16_000,
        channels: Int = 1,
        bitsPerSample: Int = 16
    ): ByteArray {
        val totalDataLen = pcmDataLength + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()

        return ByteBuffer.allocate(HEADER_SIZE_BYTES)
            .order(ByteOrder.LITTLE_ENDIAN)
            .apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(totalDataLen.toInt())
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM subchunk size
                putShort(1.toShort()) // AudioFormat = 1 (PCM)
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(byteRate)
                putShort(blockAlign)
                putShort(bitsPerSample.toShort())
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(pcmDataLength.toInt())
            }
            .array()
    }

    fun writeHeaderToFile(file: java.io.File, pcmDataLength: Long, sampleRate: Int = 16_000) {
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(buildHeader(pcmDataLength = pcmDataLength, sampleRate = sampleRate))
        }
    }

    fun calculateNormalizedRms(samples: ShortArray, readCount: Int): Float {
        if (readCount <= 0) return 0f
        var sumSquares = 0.0
        for (i in 0 until readCount) {
            val normalized = samples[i] / 32768.0
            sumSquares += normalized * normalized
        }
        val rms = kotlin.math.sqrt(sumSquares / readCount).toFloat()
        return (rms * 4f).coerceIn(0f, 1f)
    }
}
