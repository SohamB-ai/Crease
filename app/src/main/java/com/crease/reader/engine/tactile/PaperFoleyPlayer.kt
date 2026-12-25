package com.crease.reader.engine.tactile

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.crease.reader.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Low-latency SoundPool player for subtle tactile paper-turn foley audio.
 *
 * Preloads [R.raw.page_turn_soft] once at startup and guards playback behind load-readiness
 * and defensive error handling so audio failures never disrupt reading.
 */
@Singleton
class PaperFoleyPlayer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Volatile
    private var soundPool: SoundPool? = null

    @Volatile
    private var soundId: Int = 0

    @Volatile
    private var isLoaded: Boolean = false

    @Volatile
    private var isReleased: Boolean = false

    init {
        runCatching {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val pool = SoundPool.Builder()
                .setMaxStreams(MAX_STREAMS)
                .setAudioAttributes(attributes)
                .build()

            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (!isReleased && status == 0 && sampleId == soundId) {
                    isLoaded = true
                }
            }

            soundPool = pool
            soundId = pool.load(context, R.raw.page_turn_soft, 1)
        }
    }

    /**
     * Plays a subtle paper-turn rustle when [enabled] is true and the sample has finished loading.
     */
    fun playPageTurn(enabled: Boolean, volume: Float = DEFAULT_VOLUME) {
        if (!enabled || isReleased || !isLoaded || soundId == 0) return

        val safeVolume = clampVolume(volume)
        if (safeVolume <= 0f) return

        val rate = nextNaturalRate()
        runCatching {
            soundPool?.play(
                soundId,
                safeVolume,
                safeVolume,
                STREAM_PRIORITY,
                NO_LOOP,
                rate
            )
        }
    }

    /**
     * Releases underlying [SoundPool] resources safely.
     */
    fun release() {
        isReleased = true
        isLoaded = false
        soundId = 0
        val pool = soundPool
        soundPool = null
        runCatching {
            pool?.release()
        }
    }

    companion object {
        const val DEFAULT_VOLUME = 0.65f
        const val MIN_RATE = 0.96f
        const val MAX_RATE = 1.04f
        private const val MAX_STREAMS = 2
        private const val STREAM_PRIORITY = 1
        private const val NO_LOOP = 0

        /**
         * Clamps playback volume to `[0f, 1f]`, treating non-finite `NaN` values as `0f`.
         */
        fun clampVolume(volume: Float): Float {
            if (volume.isNaN()) return 0f
            return volume.coerceIn(0f, 1f)
        }

        /**
         * Clamps playback rate to the subtle natural paper-rustle range `[0.96f, 1.04f]`.
         */
        fun clampRate(rate: Float): Float {
            if (rate.isNaN()) return 1.0f
            return rate.coerceIn(MIN_RATE, MAX_RATE)
        }

        /**
         * Samples a subtle pitch/rate variation in `[0.96f, 1.04f]` so consecutive flips feel organic.
         */
        fun nextNaturalRate(random: Random = Random.Default): Float {
            val raw = MIN_RATE + random.nextFloat() * (MAX_RATE - MIN_RATE)
            return clampRate(raw)
        }
    }
}
