package com.crease.reader.engine.tactile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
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
    fun clampRateAndNaturalRateStayWithinVelocityRange() {
        assertEquals(0.95f, PaperFoleyPlayer.MIN_RATE, 0.0001f)
        assertEquals(1.05f, PaperFoleyPlayer.MAX_RATE, 0.0001f)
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
            val playbackRate = PaperFoleyPlayer.rateForPlayback(0.5f, rng)
            assertTrue(
                "Expected playback rate $playbackRate in [${PaperFoleyPlayer.MIN_RATE}, ${PaperFoleyPlayer.MAX_RATE}]",
                playbackRate in PaperFoleyPlayer.MIN_RATE..PaperFoleyPlayer.MAX_RATE
            )
        }
    }

    @Test
    fun clampVelocityHandlesBoundsAndNaN() {
        assertEquals(0f, PaperFoleyPlayer.clampVelocity(-0.25f), 0.0001f)
        assertEquals(0f, PaperFoleyPlayer.clampVelocity(Float.NEGATIVE_INFINITY), 0.0001f)
        assertEquals(1f, PaperFoleyPlayer.clampVelocity(1.75f), 0.0001f)
        assertEquals(1f, PaperFoleyPlayer.clampVelocity(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(PaperFoleyPlayer.DEFAULT_VELOCITY, PaperFoleyPlayer.clampVelocity(Float.NaN), 0.0001f)
        assertEquals(0f, PaperFoleyPlayer.clampVelocity(0f), 0.0001f)
        assertEquals(0.45f, PaperFoleyPlayer.clampVelocity(0.45f), 0.0001f)
        assertEquals(1f, PaperFoleyPlayer.clampVelocity(1f), 0.0001f)
    }

    @Test
    fun rateAndVolumeScaleAndEffectiveVolumeMapLinearlyWithVelocity() {
        assertEquals(0.95f, PaperFoleyPlayer.rateForVelocity(0f), 0.0001f)
        assertEquals(1.00f, PaperFoleyPlayer.rateForVelocity(0.5f), 0.0001f)
        assertEquals(1.05f, PaperFoleyPlayer.rateForVelocity(1f), 0.0001f)
        assertEquals(
            PaperFoleyPlayer.rateForVelocity(PaperFoleyPlayer.DEFAULT_VELOCITY),
            PaperFoleyPlayer.rateForVelocity(Float.NaN),
            0.0001f
        )

        assertEquals(0.85f, PaperFoleyPlayer.volumeScaleForVelocity(0f), 0.0001f)
        assertEquals(0.925f, PaperFoleyPlayer.volumeScaleForVelocity(0.5f), 0.0001f)
        assertEquals(1.00f, PaperFoleyPlayer.volumeScaleForVelocity(1f), 0.0001f)
        assertEquals(
            PaperFoleyPlayer.volumeScaleForVelocity(PaperFoleyPlayer.DEFAULT_VELOCITY),
            PaperFoleyPlayer.volumeScaleForVelocity(Float.NaN),
            0.0001f
        )

        assertEquals(0.85f, PaperFoleyPlayer.effectiveVolume(1.0f, 0f), 0.0001f)
        assertEquals(1.00f, PaperFoleyPlayer.effectiveVolume(1.0f, 1f), 0.0001f)
        assertEquals(0.65f * 0.85f, PaperFoleyPlayer.effectiveVolume(0.65f, 0f), 0.0001f)
        assertEquals(0.65f, PaperFoleyPlayer.effectiveVolume(0.65f, 1f), 0.0001f)
        assertEquals(0f, PaperFoleyPlayer.effectiveVolume(0f, 1f), 0.0001f)
        assertEquals(0f, PaperFoleyPlayer.effectiveVolume(Float.NaN, 1f), 0.0001f)
    }

    @Test
    fun normalizeDragVelocityPxPerSecHandlesDirectionOverflowAndNonFinite() {
        assertEquals(0f, PaperFoleyPlayer.normalizeDragVelocityPxPerSec(0f), 0.0001f)
        assertEquals(0.5f, PaperFoleyPlayer.normalizeDragVelocityPxPerSec(2250f), 0.0001f)
        assertEquals(0.5f, PaperFoleyPlayer.normalizeDragVelocityPxPerSec(-2250f), 0.0001f)
        assertEquals(1f, PaperFoleyPlayer.normalizeDragVelocityPxPerSec(4500f), 0.0001f)
        assertEquals(1f, PaperFoleyPlayer.normalizeDragVelocityPxPerSec(-9000f), 0.0001f)
        assertEquals(1f, PaperFoleyPlayer.normalizeDragVelocityPxPerSec(9000f), 0.0001f)
        assertEquals(
            PaperFoleyPlayer.DEFAULT_VELOCITY,
            PaperFoleyPlayer.normalizeDragVelocityPxPerSec(Float.NaN),
            0.0001f
        )
        assertEquals(
            PaperFoleyPlayer.DEFAULT_VELOCITY,
            PaperFoleyPlayer.normalizeDragVelocityPxPerSec(Float.POSITIVE_INFINITY),
            0.0001f
        )
        assertEquals(
            PaperFoleyPlayer.DEFAULT_VELOCITY,
            PaperFoleyPlayer.normalizeDragVelocityPxPerSec(Float.NEGATIVE_INFINITY),
            0.0001f
        )
        assertEquals(
            PaperFoleyPlayer.DEFAULT_VELOCITY,
            PaperFoleyPlayer.normalizeDragVelocityPxPerSec(1500f, maxSwipePxPerSec = 0f),
            0.0001f
        )
    }

    @Test
    fun foleyClipSelectorNeverRepeatsConsecutivelyAndCoversAllThreeIndices() {
        val selector = FoleyClipSelector(
            clipCount = PaperFoleyPlayer.CLIP_COUNT,
            random = Random(42)
        )
        val seen = mutableSetOf<Int>()
        var previous = -1

        repeat(200) {
            val next = selector.nextClipIndex()
            assertTrue("Index $next out of bounds", next in 0 until PaperFoleyPlayer.CLIP_COUNT)
            if (previous >= 0) {
                assertNotEquals("Clip index $next repeated consecutively", previous, next)
            }
            seen.add(next)
            previous = next
        }

        assertEquals(setOf(0, 1, 2), seen)

        // Velocity-aware selection prefers brisk clip 2 for fast flicks and avoids back-to-back repeats
        val velocitySelector = FoleyClipSelector(clipCount = 3, random = Random(7))
        assertEquals(2, velocitySelector.nextClipIndexForVelocity(0.9f))
        assertNotEquals(2, velocitySelector.nextClipIndexForVelocity(0.9f))

        val singleClipSelector = FoleyClipSelector(clipCount = 1, random = Random(1))
        repeat(10) {
            assertEquals(0, singleClipSelector.nextClipIndex())
        }
        val zeroClipSelector = FoleyClipSelector(clipCount = 0, random = Random(1))
        assertEquals(0, zeroClipSelector.nextClipIndex())
    }

    @Test
    fun orphanedPageTurnSoftWavIsRemovedAndThreeClipsExist() {
        assertEquals("Orphaned page_turn_soft.wav should not remain in res/raw/", null, resolveRawWav("page_turn_soft.wav"))
        assertEquals(null, resolveRawWav("page_turn_soft_4.wav"))
        assertEquals(null, resolveRawWav("page_turn_soft_5.wav"))
        for (i in 1..PaperFoleyPlayer.CLIP_COUNT) {
            assertNotNull("Expected res/raw/page_turn_soft_$i.wav to exist", resolveRawWav("page_turn_soft_$i.wav"))
        }
    }

    @Test
    fun allThreeMultiClipPaperFoleyWavsAreDistinctNonSilentAndValid() {
        val fileNames = (1..PaperFoleyPlayer.CLIP_COUNT).map { "page_turn_soft_$it.wav" }
        val byteContents = mutableListOf<ByteArray>()

        for (name in fileNames) {
            val wavFile = resolveRawWav(name)
            assertNotNull("Expected res/raw/$name to exist", wavFile)
            val bytes = wavFile!!.readBytes()
            assertValidPcmWav(bytes, requireDurationWindow = true)
            byteContents.add(bytes)
        }

        for (i in byteContents.indices) {
            for (j in i + 1 until byteContents.size) {
                assertTrue(
                    "Expected ${fileNames[i]} and ${fileNames[j]} to have distinct byte contents",
                    !byteContents[i].contentEquals(byteContents[j])
                )
            }
        }
    }

    private fun resolveRawWav(fileName: String): File? =
        listOf(
            "src/main/res/raw/$fileName",
            "app/src/main/res/raw/$fileName"
        ).map(::File).firstOrNull { it.exists() }

    private fun assertValidPcmWav(bytes: ByteArray, requireDurationWindow: Boolean) {
        assertTrue("WAV file should be > 44 bytes, was ${bytes.size}", bytes.size > 44)
        assertTrue("WAV file should be < 100KB, was ${bytes.size}", bytes.size < 100 * 1024)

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
        assertEquals("Expected 44100 Hz sample rate", 44100, sampleRate)
        assertEquals("Expected 16-bit PCM", 16, bitsPerSample)
        assertEquals("data", dataChunkId)
        assertEquals(bytes.size - 44, dataSize)
        assertEquals(0, dataSize % 2)

        val sampleCount = dataSize / 2
        val durationMs = sampleCount * 1000.0 / sampleRate
        if (requireDurationWindow) {
            assertTrue(
                "Expected duration in [650ms, 1100ms], got ${durationMs}ms",
                durationMs in 650.0..1100.0
            )
        }

        val sampleBuffer = ByteBuffer.wrap(bytes, 44, dataSize).order(ByteOrder.LITTLE_ENDIAN)
        var peak = 0
        var sumSq = 0.0
        for (i in 0 until sampleCount) {
            val sample = sampleBuffer.getShort().toInt()
            val absSample = kotlin.math.abs(sample)
            if (absSample > peak) peak = absSample
            sumSq += sample.toDouble() * sample.toDouble()
        }
        val rms = sqrt(sumSq / sampleCount)
        assertTrue("WAV clip must be non-silent (peak > 0), peak=$peak", peak > 0)
        assertTrue("WAV clip must be non-silent (rms > 0), rms=$rms", rms > 0.0)
    }
}
