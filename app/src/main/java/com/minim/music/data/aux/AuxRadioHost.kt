package com.minim.music.data.aux

import android.os.Handler
import android.os.Looper
import com.minim.music.data.model.Track
import java.util.Calendar
import kotlin.random.Random

/**
 * V8 Aux Phase 3: Passive Radio Co-Pilot.
 * Decides when Aux speaks on track transitions (respecting Every Song / Occasionally / Off),
 * handles double-skip & repeat roasts, and times speech for the first 2-3s of a new track.
 */
class AuxRadioHost(
    private val prefs: AuxPreferences,
    private val tts: AuxTtsManager,
    private val random: Random = Random.Default
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingSpeak: Runnable? = null

    private var lastTrackId: String? = null
    private var tracksSinceSpoke = 0
    private var nextOccasionalThreshold = randomThreshold()
    private var consecutiveEarlySkips = 0
    private var prewarmedTrackId: String? = null

    fun onEarlySkip() {
        consecutiveEarlySkips++
    }

    fun maybePrewarm(trackId: String?, remainingMs: Long) {
        if (!prefs.enabled || prefs.muted || prefs.speakFrequency == AuxPreferences.SpeakFrequency.OFF) return
        if (trackId != null && remainingMs in 1_000L..15_000L && prewarmedTrackId != trackId) {
            prewarmedTrackId = trackId
            tts.init()
        }
    }

    fun onTrackChanged(
        track: Track?,
        isDrift: Boolean,
        isStory: Boolean,
        playCount: Int = 0,
        topArtist: String = "",
        streakDays: Int = 0,
        onSpoke: ((String) -> Unit)? = null
    ) {
        if (track == null || track.id == lastTrackId) return
        lastTrackId = track.id

        pendingSpeak?.let { mainHandler.removeCallbacks(it) }
        pendingSpeak = null

        if (!prefs.enabled || prefs.muted || isStory) return
        val freq = prefs.speakFrequency
        if (freq == AuxPreferences.SpeakFrequency.OFF) return

        // Only auto-speak during Drift (or if user explicitly set Every Song)
        if (!isDrift && freq != AuxPreferences.SpeakFrequency.EVERY_SONG) return

        val isDoubleSkip = consecutiveEarlySkips >= 2
        tracksSinceSpoke++

        val shouldSpeak = when {
            isDoubleSkip -> true
            freq == AuxPreferences.SpeakFrequency.EVERY_SONG -> true
            else -> tracksSinceSpoke >= nextOccasionalThreshold
        }
        if (!shouldSpeak) return

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val bucket = chooseBucket(
            isDoubleSkip = isDoubleSkip,
            playCount = playCount,
            hasTopArtist = topArtist.isNotBlank() && streakDays >= 2,
            hour24 = hour
        )

        val ctx = AuxPlaceholderContext(
            song = track.title,
            artist = track.artist,
            playCount = playCount,
            topArtist = topArtist,
            streakDays = streakDays,
            hour24 = hour
        )
        val picked = AuxLineFormatter.pick(
            file = AuxLinesSync.current,
            bucket = bucket,
            ctx = ctx,
            recentIds = prefs.recentLineIds().toSet(),
            random = random
        ) ?: return

        consecutiveEarlySkips = 0
        tracksSinceSpoke = 0
        nextOccasionalThreshold = randomThreshold()

        val task = Runnable {
            if (!prefs.enabled || prefs.muted) return@Runnable
            prefs.recordLineId(picked.id)
            onSpoke?.invoke(picked.text)
            tts.speak(picked.text)
        }
        pendingSpeak = task
        // Speak ~1.5s into the new track so it lands naturally in the intro
        mainHandler.postDelayed(task, 1_500L)
    }

    fun chooseBucket(
        isDoubleSkip: Boolean,
        playCount: Int,
        hasTopArtist: Boolean,
        hour24: Int
    ): AuxBucket = when {
        isDoubleSkip -> AuxBucket.DOUBLE_SKIP_ROAST
        playCount >= 8 && random.nextInt(100) < 35 -> AuxBucket.REPEAT_ROAST
        hasTopArtist && random.nextInt(100) < 20 -> AuxBucket.TOP_ARTIST_FLEX
        random.nextInt(100) < 55 -> AuxBucket.forHour(hour24)
        else -> AuxBucket.GENERAL_TRANSITIONS
    }

    fun cancelPending() {
        pendingSpeak?.let { mainHandler.removeCallbacks(it) }
        pendingSpeak = null
    }

    private fun randomThreshold(): Int = 3 + random.nextInt(3) // 3, 4, or 5 tracks
}
