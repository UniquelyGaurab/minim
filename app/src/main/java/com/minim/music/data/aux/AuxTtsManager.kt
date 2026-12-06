package com.minim.music.data.aux

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.minim.music.playback.TrackFadeController
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.UUID

/**
 * V8 Aux Voice Engine:
 * - Routes to Groq Orpheus or Deepgram Aura-2 when selected + BYOK key is saved.
 * - Falls back automatically to Android's built-in TextToSpeech (en-IN `*-network` -> `*-local`).
 * - Ducks playback internally via [TrackFadeController.setAuxDuck] (works on speaker, headset & BT car).
 */
class AuxTtsManager(
    context: Context,
    private val prefs: AuxPreferences,
    okHttpClient: OkHttpClient? = null
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cloudTts = okHttpClient?.let { AuxCloudTts(appContext, it) }

    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var speaking = false
    private var pendingSpeech: PendingSpeech? = null

    private data class PendingSpeech(
        val text: String,
        val overrideVoiceName: String?,
        val onStart: (() -> Unit)?,
        val onDone: (() -> Unit)?
    )

    data class VoiceOption(
        val name: String,
        val localeTag: String,
        val isNetwork: Boolean,
        val quality: Int
    )

    fun init(onReady: ((Boolean) -> Unit)? = null) {
        if (tts != null) {
            onReady?.invoke(ready)
            return
        }
        tts = TextToSpeech(appContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                configureDefaults()
                pendingSpeech?.let { pending ->
                    pendingSpeech = null
                    speakSystem(pending.text, pending.overrideVoiceName, pending.onStart, pending.onDone)
                }
            } else {
                TrackFadeController.active?.setAuxDuck(false)
            }
            mainHandler.post { onReady?.invoke(ready) }
        }
    }

    private fun configureDefaults() {
        val engine = tts ?: return
        engine.setPitch(DEFAULT_PITCH)
        engine.setSpeechRate(DEFAULT_RATE)
        applyBestVoice(engine, prefs.voiceName)
    }

    fun isSpeaking(): Boolean = speaking

    fun canSpeakNow(): Boolean {
        val am = audioManager ?: return true
        val mode = am.mode
        if (mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
        ) {
            return false
        }
        if (am.ringerMode == AudioManager.RINGER_MODE_SILENT) return false
        return true
    }

    fun speak(
        text: String,
        overrideVoiceName: String? = null,
        onStart: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null
    ) {
        val clean = text.trim()
        if (clean.isEmpty() || !canSpeakNow()) {
            onDone?.let { mainHandler.post(it) }
            return
        }

        // Route to Cloud TTS (Groq / Deepgram) when active & not previewing a specific System voice
        if (overrideVoiceName == null && cloudTts != null) {
            val provider = prefs.voiceProvider
            val key = when (provider) {
                AuxPreferences.VoiceProvider.GROQ -> prefs.groqApiKey()
                AuxPreferences.VoiceProvider.DEEPGRAM -> prefs.deepgramApiKey()
                AuxPreferences.VoiceProvider.SYSTEM -> null
            }
            val voice = when (provider) {
                AuxPreferences.VoiceProvider.GROQ -> prefs.groqVoice
                AuxPreferences.VoiceProvider.DEEPGRAM -> prefs.deepgramVoice
                AuxPreferences.VoiceProvider.SYSTEM -> ""
            }
            if (provider != AuxPreferences.VoiceProvider.SYSTEM && !key.isNullOrBlank()) {
                cloudTts.speak(
                    provider = provider,
                    apiKey = key,
                    voice = voice,
                    text = clean,
                    onStart = {
                        speaking = true
                        onStart?.invoke()
                    },
                    onDone = {
                        speaking = false
                        onDone?.invoke()
                    },
                    onFallback = {
                        speakSystem(clean, null, onStart, onDone)
                    }
                )
                return
            }
        }

        speakSystem(clean, overrideVoiceName, onStart, onDone)
    }

    fun previewCloudVoice(
        provider: AuxPreferences.VoiceProvider,
        voiceId: String,
        text: String
    ): Boolean {
        val ct = cloudTts ?: return false
        val key = when (provider) {
            AuxPreferences.VoiceProvider.GROQ -> prefs.groqApiKey()
            AuxPreferences.VoiceProvider.DEEPGRAM -> prefs.deepgramApiKey()
            AuxPreferences.VoiceProvider.SYSTEM -> null
        } ?: return false
        ct.speak(
            provider = provider,
            apiKey = key,
            voice = voiceId,
            text = text,
            onStart = { speaking = true },
            onDone = { speaking = false },
            onFallback = { speakSystem(text, null, null, null) }
        )
        return true
    }

    private fun speakSystem(
        clean: String,
        overrideVoiceName: String?,
        onStart: (() -> Unit)?,
        onDone: (() -> Unit)?
    ) {
        val engine = tts
        if (engine == null || !ready) {
            pendingSpeech = PendingSpeech(clean, overrideVoiceName, onStart, onDone)
            init()
            return
        }

        applyBestVoice(engine, overrideVoiceName ?: prefs.voiceName)
        engine.setPitch(DEFAULT_PITCH)
        engine.setSpeechRate(DEFAULT_RATE)

        val utteranceId = "aux_${UUID.randomUUID()}"
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                if (id != utteranceId) return
                speaking = true
                TrackFadeController.active?.setAuxDuck(true)
                onStart?.let { mainHandler.post(it) }
            }

            override fun onDone(id: String?) {
                if (id != utteranceId) return
                finishSpeech(onDone)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id != utteranceId) return
                finishSpeech(onDone)
            }

            override fun onError(id: String?, errorCode: Int) {
                if (id != utteranceId) return
                finishSpeech(onDone)
            }

            override fun onStop(id: String?, interrupted: Boolean) {
                if (id != utteranceId) return
                finishSpeech(onDone)
            }
        })

        // Split on natural double-dash pauses so comedic timing lands reliably without SSML tags
        val segments = clean.split(" — ").map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.size <= 1) {
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, Bundle.EMPTY, utteranceId)
        } else {
            segments.forEachIndexed { index, seg ->
                val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val segId = if (index == segments.lastIndex) utteranceId else "${utteranceId}_$index"
                engine.speak(seg, queueMode, Bundle.EMPTY, segId)
                if (index < segments.lastIndex) {
                    engine.playSilentUtterance(220L, TextToSpeech.QUEUE_ADD, "${utteranceId}_gap_$index")
                }
            }
        }
    }

    private fun finishSpeech(onDone: (() -> Unit)?) {
        speaking = false
        TrackFadeController.active?.setAuxDuck(false)
        onDone?.let { mainHandler.post(it) }
    }

    /** Tap-to-Hush: stops both Cloud & System TTS immediately and restores playback volume. */
    fun stop() {
        pendingSpeech = null
        speaking = false
        cloudTts?.stop()
        try {
            tts?.stop()
        } catch (_: Throwable) {
        } finally {
            TrackFadeController.active?.setAuxDuck(false)
        }
    }

    fun availableVoices(): List<VoiceOption> {
        val engine = tts ?: return emptyList()
        val voices = try {
            engine.voices.orEmpty()
        } catch (_: Throwable) {
            emptySet()
        }
        return voices
            .filter { it.locale?.language == "en" }
            .sortedWith(
                compareByDescending<Voice> { it.locale?.toLanguageTag() == "en-IN" }
                    .thenByDescending { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
                    .thenBy { it.name }
            )
            .map {
                VoiceOption(
                    name = it.name,
                    localeTag = it.locale?.toLanguageTag().orEmpty(),
                    isNetwork = it.isNetworkConnectionRequired || it.name.contains("-network"),
                    quality = it.quality
                )
            }
    }

    private fun applyBestVoice(engine: TextToSpeech, preferredName: String?) {
        val voices = try {
            engine.voices.orEmpty()
        } catch (_: Throwable) {
            emptySet()
        }
        if (voices.isEmpty()) {
            engine.language = Locale("en", "IN")
            return
        }

        val chosen = if (!preferredName.isNullOrBlank()) {
            voices.firstOrNull { it.name == preferredName }
        } else {
            null
        } ?: pickBestEnglishVoice(voices)

        if (chosen != null) {
            try {
                engine.voice = chosen
            } catch (_: Throwable) {
                engine.language = Locale("en", "IN")
            }
        } else {
            engine.language = Locale("en", "IN")
        }
    }

    private fun pickBestEnglishVoice(voices: Set<Voice>): Voice? {
        val enIn = voices.filter { it.locale?.toLanguageTag() == "en-IN" }
        val enAny = voices.filter { it.locale?.language == "en" }
        val pool = if (enIn.isNotEmpty()) enIn else enAny
        return pool
            .sortedWith(
                compareByDescending<Voice> { it.name.contains("-network") || it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
            )
            .firstOrNull()
    }

    fun release() {
        stop()
        cloudTts?.release()
        try {
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        ready = false
    }

    companion object {
        const val DEFAULT_PITCH = 0.95f
        const val DEFAULT_RATE = 1.06f
    }
}
