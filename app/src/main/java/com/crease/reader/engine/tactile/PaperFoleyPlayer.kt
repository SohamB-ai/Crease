package com.crease.reader.engine.tactile

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.crease.reader.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicIntegerArray
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.random.Random

/**
 * Thread-safe non-repeating clip selector for multi-sample paper foley playback.
 *
 * Guarantees consecutive calls never return the same clip index when [clipCount] > 1.
 */
class FoleyClipSelector(
    private val clipCount: Int = PaperFoleyPlayer.CLIP_COUNT,
    private val random: Random = Random.Default
) {
    private val lock = Any()
    private var lastIndex: Int = NO_PRIOR_CLIP

    /**
     * Picks the next clip index in `0 until clipCount`, never repeating the immediately
     * prior index when [clipCount] > 1, or returning `0` when [clipCount] <= 1.
     */
    fun nextClipIndex(): Int {
        if (clipCount <= 1) return 0
        return synchronized(lock) {
            val prev = lastIndex
            val next = if (prev !in 0 until clipCount) {
                random.nextInt(clipCount)
            } else {
                val raw = random.nextInt(clipCount - 1)
                if (raw >= prev) raw + 1 else raw
            }
            lastIndex = next
            next
        }
    }

    /**
     * Picks the best-matching real paper-turn clip for [normalizedVelocity] while avoiding
     * back-to-back repeats: brisk turns prefer clip 2, gentle drags prefer clips 0/1,
     * and standard taps cycle across all available samples.
     */
    fun nextClipIndexForVelocity(normalizedVelocity: Float): Int {
        if (clipCount != 3) return nextClipIndex()
        val velocity = normalizedVelocity.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            ?: PaperFoleyPlayer.DEFAULT_VELOCITY
        return synchronized(lock) {
            val prev = lastIndex
            val next = when {
                velocity >= 0.68f -> when (prev) {
                    2 -> random.nextInt(2)
                    else -> 2
                }
                velocity <= 0.25f -> when (prev) {
                    0 -> 1
                    1 -> 0
                    else -> random.nextInt(2)
                }
                else -> if (prev !in 0 until clipCount) {
                    random.nextInt(clipCount)
                } else {
                    val raw = random.nextInt(clipCount - 1)
                    if (raw >= prev) raw + 1 else raw
                }
            }
            lastIndex = next
            next
        }
    }

    private companion object {
        const val NO_PRIOR_CLIP = -1
    }
}

/**
 * Low-latency SoundPool player for multi-clip, velocity-pitched tactile paper-turn foley audio.
 *
 * Preloads 5 distinct soft paper-rustle samples once at startup, selects non-repeating clips via
 * [FoleyClipSelector], modulates playback rate and gain from drag velocity, and guards playback
 * behind per-sound load-readiness and defensive error handling.
 */
@Singleton
class PaperFoleyPlayer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Volatile
    private var soundPool: SoundPool? = null

    private val soundIds = AtomicIntegerArray(CLIP_COUNT)
    private val loadedSoundIds = ConcurrentHashMap<Int, Boolean>()
    private val clipSelector = FoleyClipSelector(CLIP_COUNT)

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
                if (!isReleased && status == 0 && sampleId > 0) {
                    loadedSoundIds[sampleId] = true
                }
            }

            soundPool = pool
            val clipResources = intArrayOf(
                R.raw.page_turn_soft_1,
                R.raw.page_turn_soft_2,
                R.raw.page_turn_soft_3
            )
            clipResources.forEachIndexed { index, resId ->
                val id = pool.load(context, resId, 1)
                if (id > 0) {
                    soundIds.set(index, id)
                }
            }
        }
    }

    /**
     * Plays a non-repeating paper-turn rustle when [enabled] is true and at least one clip has
     * finished loading, modulating playback pitch and gain by [normalizedVelocity].
     */
    fun playPageTurn(
        enabled: Boolean,
        volume: Float = DEFAULT_VOLUME,
        normalizedVelocity: Float = DEFAULT_VELOCITY
    ) {
        if (!enabled || isReleased) return
        val pool = soundPool ?: return

        val safeVolume = effectiveVolume(volume, normalizedVelocity)
        if (safeVolume <= 0f) return

        val clampedVelocity = clampVelocity(normalizedVelocity)
        val preferredIndex = clipSelector.nextClipIndexForVelocity(clampedVelocity)
        val playableSoundId = resolvePlayableSoundId(preferredIndex)
        if (playableSoundId <= 0) return

        val rate = rateForPlayback(clampedVelocity)
        runCatching {
            pool.play(
                playableSoundId,
                safeVolume,
                safeVolume,
                STREAM_PRIORITY,
                NO_LOOP,
                rate
            )
        }
    }

    private fun resolvePlayableSoundId(preferredIndex: Int): Int {
        val preferredId = soundIds.get(preferredIndex.coerceIn(0, CLIP_COUNT - 1))
        if (preferredId > 0 && loadedSoundIds[preferredId] == true) {
            return preferredId
        }
        // Fallback to any loaded clip so early turns still sound cleanly during startup warmup
        for (offset in 1 until CLIP_COUNT) {
            val candidateIndex = (preferredIndex + offset) % CLIP_COUNT
            val candidateId = soundIds.get(candidateIndex)
            if (candidateId > 0 && loadedSoundIds[candidateId] == true) {
                return candidateId
            }
        }
        return 0
    }

    /**
     * Releases underlying [SoundPool] resources safely.
     */
    fun release() {
        isReleased = true
        loadedSoundIds.clear()
        for (i in 0 until CLIP_COUNT) {
            soundIds.set(i, 0)
        }
        val pool = soundPool
        soundPool = null
        runCatching {
            pool?.release()
        }
    }

    companion object {
        const val CLIP_COUNT = 3
        const val DEFAULT_VOLUME = 0.65f
        const val DEFAULT_VELOCITY = 0.45f
        const val MIN_RATE = 0.95f
        const val MAX_RATE = 1.05f
        const val MIN_VELOCITY_VOLUME_SCALE = 0.85f
        const val MAX_VELOCITY_VOLUME_SCALE = 1.00f
        private const val MICRO_RATE_JITTER = 0.015f
        private const val DEFAULT_MAX_SWIPE_PX_PER_SEC = 4500f
        private const val MAX_STREAMS = 3
        private const val STREAM_PRIORITY = 1
        private const val NO_LOOP = 0

        /**
         * Clamps playback volume to `[0f, 1f]`, treating `NaN` as `0f`.
         */
        fun clampVolume(volume: Float): Float {
            if (volume.isNaN()) return 0f
            return volume.coerceIn(0f, 1f)
        }

        /**
         * Clamps playback rate to the organic velocity-modulated range `[MIN_RATE, MAX_RATE]`,
         * treating `NaN` as `1.0f`.
         */
        fun clampRate(rate: Float): Float {
            if (rate.isNaN()) return 1.0f
            return rate.coerceIn(MIN_RATE, MAX_RATE)
        }

        /**
         * Clamps normalized swipe velocity to `[0f, 1f]`, treating `NaN` as [DEFAULT_VELOCITY].
         */
        fun clampVelocity(velocity: Float): Float {
            if (velocity.isNaN()) return DEFAULT_VELOCITY
            return velocity.coerceIn(0f, 1f)
        }

        /**
         * Linearly maps normalized velocity `[0f, 1f]` onto playback rate `[MIN_RATE, MAX_RATE]`.
         */
        fun rateForVelocity(velocity: Float): Float {
            val clamped = clampVelocity(velocity)
            return clampRate(MIN_RATE + clamped * (MAX_RATE - MIN_RATE))
        }

        /**
         * Applies a subtle organic micro-variation on top of [rateForVelocity] so consecutive
         * page turns at the same velocity (e.g. repeated taps) remain distinct.
         */
        fun rateForPlayback(velocity: Float, random: Random = Random.Default): Float {
            val base = rateForVelocity(velocity)
            val jitter = (random.nextFloat() * 2f - 1f) * MICRO_RATE_JITTER
            return clampRate(base + jitter)
        }

        /**
         * Linearly maps normalized velocity `[0f, 1f]` onto gain multiplier
         * `[MIN_VELOCITY_VOLUME_SCALE, MAX_VELOCITY_VOLUME_SCALE]`.
         */
        fun volumeScaleForVelocity(velocity: Float): Float {
            val clamped = clampVelocity(velocity)
            return (MIN_VELOCITY_VOLUME_SCALE +
                clamped * (MAX_VELOCITY_VOLUME_SCALE - MIN_VELOCITY_VOLUME_SCALE))
                .coerceIn(MIN_VELOCITY_VOLUME_SCALE, MAX_VELOCITY_VOLUME_SCALE)
        }

        /**
         * Computes final SoundPool gain from [baseVolume] and normalized drag [velocity].
         */
        fun effectiveVolume(baseVolume: Float, velocity: Float): Float {
            return (clampVolume(baseVolume) * volumeScaleForVelocity(velocity)).coerceIn(0f, 1f)
        }

        /**
         * Normalizes raw horizontal pointer speed in px/s into `[0f, 1f]`, returning
         * [DEFAULT_VELOCITY] when either input is non-finite or [maxSwipePxPerSec] <= 0.
         */
        fun normalizeDragVelocityPxPerSec(
            velocityPxPerSec: Float,
            maxSwipePxPerSec: Float = DEFAULT_MAX_SWIPE_PX_PER_SEC
        ): Float {
            if (!velocityPxPerSec.isFinite() || !maxSwipePxPerSec.isFinite() || maxSwipePxPerSec <= 0f) {
                return DEFAULT_VELOCITY
            }
            return (abs(velocityPxPerSec) / maxSwipePxPerSec).coerceIn(0f, 1f)
        }

        /**
         * Samples a subtle pitch/rate variation in `[MIN_RATE, MAX_RATE]` so consecutive flips feel organic.
         */
        fun nextNaturalRate(random: Random = Random.Default): Float {
            val raw = MIN_RATE + random.nextFloat() * (MAX_RATE - MIN_RATE)
            return clampRate(raw)
        }
    }
}
