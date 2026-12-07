package com.minim.music.data.aux

import com.minim.music.data.ai.GeminiEndpoint
import com.minim.music.data.ai.GeminiSettings
import com.minim.music.data.model.Track
import com.minim.music.util.SafeRegex
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * V8 Aux Phase 4: Hybrid 2-Stage Request Router.
 * Stage 1: 0ms local regex/keyword parser (works offline, zero API cost).
 * Stage 2: Gemini Flash-Lite JSON endpoint for open-ended vibes & queue roasts (optional BYOK).
 */
sealed class AuxIntent {
    data object SkipNext : AuxIntent()
    data object Pause : AuxIntent()
    data object Resume : AuxIntent()
    data object MoreLikeThis : AuxIntent()
    data object SwitchVibe : AuxIntent()
    data object StartDrift : AuxIntent()
    data object LateNightMode : AuxIntent()
    data class PlayNow(val query: String) : AuxIntent()
    data class PlayNext(val query: String) : AuxIntent()
    data class Queue(val query: String) : AuxIntent()
    data class AskGemini(val prompt: String) : AuxIntent()
}

data class AuxGeminiReply(
    val djReply: String,
    val queueQueries: List<String>,
    val driftMoodTag: String?
)

object AuxLocalParser {

    private val PLAY_NEXT_REGEX = SafeRegex.of("""^(?:play\s+(.+?)\s+next|up\s+next\s+(.+))$""", RegexOption.IGNORE_CASE)
    private val QUEUE_REGEX = SafeRegex.of("""^(?:add\s+(.+?)(?:\s+to\s+(?:the\s+)?queue)?|queue(?:\s+up)?\s+(.+))$""", RegexOption.IGNORE_CASE)
    private val PLAY_NOW_REGEX = SafeRegex.of("""^play\s+(.+?)(?:\s+right\s+now)?$""", RegexOption.IGNORE_CASE)

    // Famous titles ending in "now" or "next" that shouldn't be stripped/misread as queue commands
    private val PROTECTED_SUFFIXES = listOf("don't stop me now", "thank u, next", "thank u next", "here and now", "right now")

    fun parse(rawInput: String): AuxIntent {
        val text = rawInput.trim().replace(SafeRegex.of("\\s+"), " ")
        val lower = text.lowercase()

        return when {
            lower in setOf("skip", "next", "next song", "next track", "skip this") -> AuxIntent.SkipNext
            lower in setOf("pause", "stop music", "pause music") -> AuxIntent.Pause
            lower in setOf("resume", "play", "continue", "unpause") -> AuxIntent.Resume
            lower in setOf("more like this", "similar", "play similar", "more of this") -> AuxIntent.MoreLikeThis
            lower in setOf("switch vibe", "switch the vibe", "change vibe", "skip this vibe", "new vibe") -> AuxIntent.SwitchVibe
            lower in setOf("start drift", "drift", "turn on drift") -> AuxIntent.StartDrift
            lower in setOf("late night mode", "late night", "chill mode", "comfort mode") -> AuxIntent.LateNightMode
            else -> {
                val isProtected = PROTECTED_SUFFIXES.any { lower.contains(it) }
                if (!isProtected) {
                    PLAY_NEXT_REGEX.matchEntire(text)?.let { m ->
                        val q = (m.groupValues[1].ifBlank { m.groupValues[2] }).trim()
                        if (q.isNotEmpty()) return AuxIntent.PlayNext(cleanByArtist(q))
                    }
                }
                QUEUE_REGEX.matchEntire(text)?.let { m ->
                    val q = (m.groupValues[1].ifBlank { m.groupValues[2] }).trim()
                    if (q.isNotEmpty()) return AuxIntent.Queue(cleanByArtist(q))
                }
                PLAY_NOW_REGEX.matchEntire(text)?.let { m ->
                    val q = m.groupValues[1].trim()
                    if (q.isNotEmpty()) return AuxIntent.PlayNow(cleanByArtist(q))
                }
                AuxIntent.AskGemini(text)
            }
        }
    }

    private fun cleanByArtist(raw: String): String =
        raw.replace(SafeRegex.of("""\s+by\s+""", RegexOption.IGNORE_CASE), " - ").trim()
}

class AuxGeminiClient(
    okHttpClient: OkHttpClient,
    private val settings: GeminiSettings
) {
    private val client: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    fun hasKey(): Boolean = settings.hasApiKey && !settings.apiKey().isNullOrBlank()

    fun ask(
        prompt: String,
        currentTrack: Track?,
        recentTracks: List<Track>,
        topArtist: String
    ): AuxGeminiReply? {
        val key = settings.apiKey()?.takeIf { it.isNotBlank() } ?: return null
        val primary = settings.model.ifBlank { "gemini-3.5-flash-lite" }
        val modelsToTry = listOf(primary, "gemini-3.1-flash-lite").distinct()

        val contextSummary = buildString {
            currentTrack?.let { append("Now playing: ${it.title} - ${it.artist}. ") }
            if (recentTracks.isNotEmpty()) {
                append("Recent: ")
                append(recentTracks.take(5).joinToString(", ") { "${it.title} - ${it.artist}" })
                append(". ")
            }
            if (topArtist.isNotBlank()) append("User's top artist: $topArtist.")
        }

        val systemInstruction = """
            You are Aux, a witty, playful, slightly teasing music co-pilot inside Minim.
            Keep dj_reply under 22 words, conversational, zero corporate buzzwords.
            Return ONLY valid JSON:
            {"dj_reply":"...","queue_queries":["Song - Artist"],"drift_mood_tag":"comfort|balanced|explore"}
            Only include queue_queries if the user asked for music recommendations/vibes; leave [] for roasts or chat.
        """.trimIndent()

        val bodyJson = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
            put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "$contextSummary\nUser request: $prompt")))))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.8)
            })
        }.toString()

        for (model in modelsToTry) {
            val url = "${GeminiEndpoint.DIRECT_BASE}/models/$model:generateContent"
            val req = Request.Builder()
                .url(url)
                .header("x-goog-api-key", key)
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 429) return@use // Try fallback model
                    if (!resp.isSuccessful) return null
                    val raw = resp.body?.string().orEmpty()
                    val parsed = parseGeminiJson(raw)
                    if (parsed != null) return parsed
                }
            } catch (_: Throwable) {
                return null
            }
        }
        return null
    }

    private fun parseGeminiJson(rawResponse: String): AuxGeminiReply? {
        return try {
            val root = JSONObject(rawResponse)
            val text = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
                .trim()
            if (text.isEmpty()) return null
            val obj = JSONObject(text)
            val reply = obj.optString("dj_reply", "").trim()
            if (reply.isEmpty()) return null
            val queriesArr = obj.optJSONArray("queue_queries") ?: JSONArray()
            val queries = ArrayList<String>(queriesArr.length())
            for (i in 0 until queriesArr.length()) {
                val q = queriesArr.optString(i, "").trim()
                if (q.isNotEmpty()) queries.add(q)
            }
            val mood = obj.optString("drift_mood_tag", "").trim().takeIf { it.isNotEmpty() }
            AuxGeminiReply(reply, queries, mood)
        } catch (_: Throwable) {
            null
        }
    }
}
