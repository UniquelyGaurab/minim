package com.minim.music.data.aux

import org.json.JSONObject
import java.util.Calendar
import kotlin.random.Random

enum class AuxBucket(val jsonKey: String) {
    GENERAL_TRANSITIONS("general_transitions"),
    MORNING("morning"),
    AFTERNOON("afternoon"),
    EVENING("evening"),
    LATE_NIGHT("late_night"),
    REPEAT_ROAST("repeat_roast"),
    TOP_ARTIST_FLEX("top_artist_flex"),
    DOUBLE_SKIP_ROAST("double_skip_roast"),
    COMMAND_CONFIRMATIONS("command_confirmations"),
    ONBOARDING_AND_IDLE("onboarding_and_idle"),
    OPEN_GREETINGS("open_greetings"),
    SIGN_OFF("sign_off");

    companion object {
        fun forHour(hour24: Int): AuxBucket = when (hour24) {
            in 6..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..22 -> EVENING
            else -> LATE_NIGHT
        }

        fun timeVibeForHour(hour24: Int): String = when (hour24) {
            in 6..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..22 -> "evening"
            else -> "late night"
        }
    }
}

data class AuxLinesFile(
    val version: Int,
    val language: String,
    val buckets: Map<AuxBucket, List<String>>
) {
    fun linesFor(bucket: AuxBucket): List<String> = buckets[bucket].orEmpty()

    fun totalLineCount(): Int = buckets.values.sumOf { it.size }

    companion object {
        val EMPTY = AuxLinesFile(version = 0, language = "en", buckets = emptyMap())

        fun parse(rawJson: String): AuxLinesFile? {
            if (rawJson.isBlank()) return null
            return try {
                val root = JSONObject(rawJson)
                val version = root.optInt("version", 1)
                val language = root.optString("language", "en").ifBlank { "en" }
                val bucketsObj = root.optJSONObject("buckets") ?: return null
                val parsed = LinkedHashMap<AuxBucket, List<String>>()
                for (bucket in AuxBucket.entries) {
                    val arr = bucketsObj.optJSONArray(bucket.jsonKey) ?: continue
                    val lines = ArrayList<String>(arr.length())
                    for (i in 0 until arr.length()) {
                        val line = arr.optString(i, "").trim()
                        if (line.isNotEmpty()) lines.add(line)
                    }
                    if (lines.isNotEmpty()) parsed[bucket] = lines
                }
                if (parsed.isEmpty()) null else AuxLinesFile(version, language, parsed)
            } catch (_: Throwable) {
                null
            }
        }
    }
}

data class AuxPlaceholderContext(
    val song: String = "",
    val artist: String = "",
    val playCount: Int = 0,
    val topArtist: String = "",
    val streakDays: Int = 0,
    val hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
)

data class PickedAuxLine(
    val id: String,
    val text: String
)

object AuxLineFormatter {

    fun format(template: String, ctx: AuxPlaceholderContext): String {
        val song = ctx.song.ifBlank { "this track" }
        val artist = ctx.artist.ifBlank { "this artist" }
        val playCount = if (ctx.playCount > 0) ctx.playCount.toString() else "a few"
        val topArtist = ctx.topArtist.ifBlank { artist }
        val streakDays = if (ctx.streakDays > 0) ctx.streakDays.toString() else "1"
        val timeVibe = AuxBucket.timeVibeForHour(ctx.hour24)

        return template
            .replace("{song}", song)
            .replace("{artist}", artist)
            .replace("{play_count}", playCount)
            .replace("{top_artist}", topArtist)
            .replace("{streak_days}", streakDays)
            .replace("{time_vibe}", timeVibe)
    }

    /**
     * Picks a non-repeating line from [bucket] using [recentIds] (rolling 30-line window).
     * Falls back to GENERAL_TRANSITIONS if [bucket] is empty.
     */
    fun pick(
        file: AuxLinesFile,
        bucket: AuxBucket,
        ctx: AuxPlaceholderContext,
        recentIds: Set<String> = emptySet(),
        random: Random = Random.Default
    ): PickedAuxLine? {
        val activeBucket = if (file.linesFor(bucket).isNotEmpty()) bucket else AuxBucket.GENERAL_TRANSITIONS
        val candidates = file.linesFor(activeBucket)
        if (candidates.isEmpty()) return null

        val indexed = candidates.mapIndexed { idx, line ->
            "${activeBucket.jsonKey}:$idx" to line
        }
        val fresh = indexed.filter { (id, _) -> id !in recentIds }
        val pool = if (fresh.isNotEmpty()) fresh else indexed
        val (pickedId, template) = pool[random.nextInt(pool.size)]
        return PickedAuxLine(
            id = pickedId,
            text = format(template, ctx)
        )
    }
}
