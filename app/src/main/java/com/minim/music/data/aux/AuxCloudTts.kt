package com.minim.music.data.aux

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.minim.music.playback.TrackFadeController
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * V8 Aux Cloud TTS (BYOK):
 * - Groq Orpheus (`canopylabs/orpheus-v1-english`, 100 req/day free resetting daily, no card)
 * - Deepgram Aura-2 (`aura-2-thalia-en`, $200 non-expiring free credit, no card)
 * Plays audio via MediaPlayer with internal TrackFadeController ducking and falls back to System TTS on error.
 */
class AuxCloudTts(
    context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val cacheDir = File(context.applicationContext.cacheDir, "aux_tts")
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private val client: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    @Volatile private var player: MediaPlayer? = null
    @Volatile private var stopped = false

    fun speak(
        provider: AuxPreferences.VoiceProvider,
        apiKey: String,
        voice: String,
        text: String,
        onStart: (() -> Unit)?,
        onDone: (() -> Unit)?,
        onFallback: () -> Unit
    ) {
        stopped = false
        executor.execute {
            val file = try {
                when (provider) {
                    AuxPreferences.VoiceProvider.GROQ -> fetchGroqWav(apiKey, voice, text)
                    AuxPreferences.VoiceProvider.DEEPGRAM -> fetchDeepgramMp3(apiKey, voice, text)
                    AuxPreferences.VoiceProvider.SYSTEM -> null
                }
            } catch (_: Throwable) {
                null
            }

            if (stopped) return@execute
            if (file == null || !file.exists() || file.length() == 0L) {
                mainHandler.post { onFallback() }
                return@execute
            }

            mainHandler.post {
                if (stopped) {
                    file.delete()
                    return@post
                }
                playFile(file, onStart, onDone, onFallback)
            }
        }
    }

    private fun fetchGroqWav(apiKey: String, voice: String, text: String): File? {
        // Orpheus input cap is 200 characters
        val trimmed = if (text.length <= 200) text else text.take(197).trimEnd() + "..."
        val payload = JSONObject().apply {
            put("model", "canopylabs/orpheus-v1-english")
            put("input", trimmed)
            put("voice", voice)
            put("response_format", "wav")
        }.toString()

        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/audio/speech")
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val bytes = resp.body?.bytes() ?: return null
            if (bytes.isEmpty()) return null
            cacheDir.mkdirs()
            val out = File(cacheDir, "aux_groq.wav")
            out.writeBytes(bytes)
            return out
        }
    }

    private fun fetchDeepgramMp3(apiKey: String, voice: String, text: String): File? {
        val payload = JSONObject().apply {
            put("text", text)
        }.toString()

        val req = Request.Builder()
            .url("https://api.deepgram.com/v1/speak?model=$voice&encoding=mp3")
            .header("Authorization", "Token $apiKey")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val bytes = resp.body?.bytes() ?: return null
            if (bytes.isEmpty()) return null
            cacheDir.mkdirs()
            val out = File(cacheDir, "aux_deepgram.mp3")
            out.writeBytes(bytes)
            return out
        }
    }

    private fun playFile(
        file: File,
        onStart: (() -> Unit)?,
        onDone: (() -> Unit)?,
        onFallback: () -> Unit
    ) {
        releasePlayer()
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setDataSource(file.absolutePath)
            mp.setOnPreparedListener {
                if (stopped) {
                    releasePlayer()
                    return@setOnPreparedListener
                }
                TrackFadeController.active?.setAuxDuck(true)
                onStart?.invoke()
                it.start()
            }
            mp.setOnCompletionListener {
                TrackFadeController.active?.setAuxDuck(false)
                releasePlayer()
                file.delete()
                onDone?.invoke()
            }
            mp.setOnErrorListener { _, _, _ ->
                TrackFadeController.active?.setAuxDuck(false)
                releasePlayer()
                file.delete()
                onFallback()
                true
            }
            mp.prepareAsync()
        } catch (_: Throwable) {
            TrackFadeController.active?.setAuxDuck(false)
            releasePlayer()
            file.delete()
            onFallback()
        }
    }

    fun stop() {
        stopped = true
        mainHandler.post { releasePlayer() }
    }

    private fun releasePlayer() {
        try {
            player?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Throwable) {
        }
        player = null
    }

    fun release() {
        stop()
        executor.shutdownNow()
    }
}
