package com.crease.reader.engine.tactile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

class PaperFoleyPlayerTest {

    @Test
    fun clampVolumeClampsOutOfRangeAndNaN() {
        assertEquals(0f, PaperFoleyPlayer.clampVolume(-0.5f), 0.0001f)
        assertEquals(0f, PaperFoleyPlayer.clampVolume(Float.NEGATIVE_INFINITY), 0.0001f)
        assertEquals(0f, PaperFoleyPlayer.clampVolume(Float.NaN), 0.0001f)
        assertEquals(1f, PaperFoleyPlayer.clampVolume(1.5f), 0.0001f)
        assertEquals(1f, PaperFoleyPlayer.clampVolume(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(0f, PaperFoleyPlayer.clampVolume(0f), 0.0001f)
        assertEquals(0.65f, PaperFoleyPlayer.clampVolume(0.65f), 0.0001f)
        assertEquals(1f, PaperFoleyPlayer.clampVolume(1f), 0.0001f)
    }

    @Test
    fun clampRateAndNaturalRateStayWithinSubtleRange() {
        assertEquals(PaperFoleyPlayer.MIN_RATE, PaperFoleyPlayer.clampRate(0.5f), 0.0001f)
        assertEquals(PaperFoleyPlayer.MAX_RATE, PaperFoleyPlayer.clampRate(1.8f), 0.0001f)
        assertEquals(1.0f, PaperFoleyPlayer.clampRate(Float.NaN), 0.0001f)
        assertEquals(1.0f, PaperFoleyPlayer.clampRate(1.0f), 0.0001f)

        val rng = Random(1234)
        repeat(50) {
            val rate = PaperFoleyPlayer.nextNaturalRate(rng)
            assertTrue(
                "Expected rate $rate in [${PaperFoleyPlayer.MIN_RATE}, ${PaperFoleyPlayer.MAX_RATE}]",
                rate in PaperFoleyPlayer.MIN_RATE..PaperFoleyPlayer.MAX_RATE
            )
        }
    }

    @Test
    fun pageTurnSoftWavExistsUnder25KbWithValidRiffPcmHeader() {
        val wavFile = listOf(
            "src/main/res/raw/page_turn_soft.wav",
            "app/src/main/res/raw/page_turn_soft.wav"
        ).map(::File).firstOrNull { it.exists() }

        assertNotNull("Expected res/raw/page_turn_soft.wav to exist", wavFile)
        val file = wavFile!!
        val bytes = file.readBytes()

        assertTrue("WAV file should be > 44 bytes, was ${bytes.size}", bytes.size > 44)
        assertTrue("WAV file should be < 25KB, was ${bytes.size}", bytes.size < 25 * 1024)

        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        val fmt = String(bytes, 12, 4, Charsets.US_ASCII)
        assertEquals("RIFF", riff)
        assertEquals("WAVE", wave)
        assertEquals("fmt ", fmt)

        val header = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
        val audioFormat = header.getShort(20).toInt()
        val channels = header.getShort(22).toInt()
        val sampleRate = header.getInt(24)
        val bitsPerSample = header.getShort(34).toInt()
        val dataChunkId = String(bytes, 36, 4, Charsets.US_ASCII)
        val dataSize = header.getInt(40)

        assertEquals("Expected PCM audio format (1)", 1, audioFormat)
        assertEquals("Expected mono channel count (1)", 1, channels)
        assertEquals("Expected 22050 Hz sample rate", 22050, sampleRate)
        assertEquals("Expected 16-bit PCM", 16, bitsPerSample)
        assertEquals("data", dataChunkId)
        assertEquals(bytes.size - 44, dataSize)
    }
}
