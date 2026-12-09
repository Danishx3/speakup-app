package com.speakup.app

import com.speakup.app.data.audio.WavHeaderHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavHeaderHelperTest {

    @Test
    fun `buildHeader writes valid 16kHz mono 16-bit RIFF WAVE header`() {
        val pcmBytes = 32_000L
        val header = WavHeaderHelper.buildHeader(pcmDataLength = pcmBytes)
        assertEquals(44, header.size)
        assertEquals("RIFF", String(header, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(header, 8, 4, Charsets.US_ASCII))

        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals((pcmBytes + 36).toInt(), bb.getInt(4))
        assertEquals(1.toShort(), bb.getShort(20)) // PCM format
        assertEquals(1.toShort(), bb.getShort(22)) // Mono
        assertEquals(16_000, bb.getInt(24)) // 16kHz
        assertEquals(16.toShort(), bb.getShort(34)) // 16-bit
        assertEquals(pcmBytes.toInt(), bb.getInt(40))
    }

    @Test
    fun `calculateNormalizedRms returns bounded float`() {
        val silent = ShortArray(16) { 0 }
        assertEquals(0f, WavHeaderHelper.calculateNormalizedRms(silent, silent.size))

        val loud = ShortArray(16) { 16_000 }
        val level = WavHeaderHelper.calculateNormalizedRms(loud, loud.size)
        assertTrue(level > 0.5f && level <= 1f)
    }
}
