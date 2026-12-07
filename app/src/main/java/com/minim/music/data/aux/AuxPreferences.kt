package com.minim.music.data.aux

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * V8 Aux preferences (stored in its own SharedPreferences file so existing prefs stay untouched).
 * Cloud TTS API keys (Groq / Deepgram) are encrypted with Android Keystore AES-GCM just like GeminiSettings.
 */
class AuxPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    enum class SpeakFrequency(val key: String) {
        EVERY_SONG("every_song"),
        OCCASIONAL("occasional"),
        OFF("off");

        companion object {
            fun fromKey(raw: String?): SpeakFrequency =
                entries.firstOrNull { it.key == raw } ?: OCCASIONAL
        }
    }

    enum class VoiceProvider(val key: String) {
        SYSTEM("system"),
        GROQ("groq"),
        DEEPGRAM("deepgram");

        companion object {
            fun fromKey(raw: String?): VoiceProvider =
                entries.firstOrNull { it.key == raw } ?: SYSTEM
        }
    }

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var muted: Boolean
        get() = prefs.getBoolean(KEY_MUTED, false)
        set(value) = prefs.edit().putBoolean(KEY_MUTED, value).apply()

    var speakFrequency: SpeakFrequency
        get() = SpeakFrequency.fromKey(prefs.getString(KEY_SPEAK_FREQUENCY, null))
        set(value) = prefs.edit().putString(KEY_SPEAK_FREQUENCY, value.key).apply()

    var voiceProvider: VoiceProvider
        get() = VoiceProvider.fromKey(prefs.getString(KEY_VOICE_PROVIDER, null))
        set(value) = prefs.edit().putString(KEY_VOICE_PROVIDER, value.key).apply()

    var voiceName: String?
        get() = prefs.getString(KEY_VOICE_NAME, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_VOICE_NAME, value).apply()

    var groqVoice: String
        get() = prefs.getString(KEY_GROQ_VOICE, DEFAULT_GROQ_VOICE)?.ifBlank { DEFAULT_GROQ_VOICE } ?: DEFAULT_GROQ_VOICE
        set(value) = prefs.edit().putString(KEY_GROQ_VOICE, value.ifBlank { DEFAULT_GROQ_VOICE }).apply()

    var deepgramVoice: String
        get() = prefs.getString(KEY_DEEPGRAM_VOICE, DEFAULT_DEEPGRAM_VOICE)?.ifBlank { DEFAULT_DEEPGRAM_VOICE } ?: DEFAULT_DEEPGRAM_VOICE
        set(value) = prefs.edit().putString(KEY_DEEPGRAM_VOICE, value.ifBlank { DEFAULT_DEEPGRAM_VOICE }).apply()

    var onboarded: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDED, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDED, value).apply()

    /**
     * 7.5 (82): which Aux welcome the user has seen. The old one-page setup only set [onboarded];
     * everyone sees the new welcome once (it's skippable), then never again. Nothing else changes.
     */
    var welcomeVersion: Int
        get() = prefs.getInt(KEY_WELCOME_VERSION, 0)
        set(value) = prefs.edit().putInt(KEY_WELCOME_VERSION, value).apply()

    val hasGroqApiKey: Boolean get() = prefs.contains(KEY_GROQ_API)
    val hasDeepgramApiKey: Boolean get() = prefs.contains(KEY_DEEPGRAM_API)

    fun groqApiKey(): String? = decryptKey(KEY_GROQ_API)
    fun saveGroqApiKey(key: String): Boolean = encryptAndSaveKey(KEY_GROQ_API, key)
    fun clearGroqApiKey() {
        prefs.edit().remove(KEY_GROQ_API).apply()
        if (voiceProvider == VoiceProvider.GROQ) voiceProvider = VoiceProvider.SYSTEM
    }

    fun deepgramApiKey(): String? = decryptKey(KEY_DEEPGRAM_API)
    fun saveDeepgramApiKey(key: String): Boolean = encryptAndSaveKey(KEY_DEEPGRAM_API, key)
    fun clearDeepgramApiKey() {
        prefs.edit().remove(KEY_DEEPGRAM_API).apply()
        if (voiceProvider == VoiceProvider.DEEPGRAM) voiceProvider = VoiceProvider.SYSTEM
    }

    private fun encryptAndSaveKey(prefKey: String, rawValue: String): Boolean {
        val clean = rawValue.trim()
        if (clean.isEmpty()) return false
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            prefs.edit().putString(prefKey, Base64.encodeToString(combined, Base64.NO_WRAP)).apply()
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun decryptKey(prefKey: String): String? {
        val stored = prefs.getString(prefKey, null) ?: return null
        return try {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            if (raw.size <= IV_LEN) return null
            val iv = raw.copyOfRange(0, IV_LEN)
            val encrypted = raw.copyOfRange(IV_LEN, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun recentLineIds(): List<String> {
        val raw = prefs.getString(KEY_RECENT_LINE_IDS, null).orEmpty()
        return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.takeLast(MAX_RECENT_LINES)
    }

    fun recordLineId(id: String) {
        val clean = id.trim().replace('\n', ' ')
        if (clean.isEmpty()) return
        val updated = (recentLineIds().filter { it != clean } + clean).takeLast(MAX_RECENT_LINES)
        prefs.edit().putString(KEY_RECENT_LINE_IDS, updated.joinToString("\n")).apply()
    }

    companion object {
        private const val PREFS_NAME = "minim_aux"
        private const val KEYSTORE_ALIAS = "minim_aux_keys_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LEN = 12

        private const val KEY_ENABLED = "aux_enabled"
        private const val KEY_WELCOME_VERSION = "aux_welcome_version"
        private const val KEY_MUTED = "aux_muted"
        private const val KEY_SPEAK_FREQUENCY = "aux_speak_frequency"
        private const val KEY_VOICE_PROVIDER = "aux_voice_provider"
        private const val KEY_VOICE_NAME = "aux_voice_name"
        private const val KEY_GROQ_VOICE = "aux_groq_voice"
        private const val KEY_DEEPGRAM_VOICE = "aux_deepgram_voice"
        private const val KEY_GROQ_API = "aux_groq_api"
        private const val KEY_DEEPGRAM_API = "aux_deepgram_api"
        private const val KEY_ONBOARDED = "aux_onboarded"
        private const val KEY_RECENT_LINE_IDS = "aux_recent_line_ids"

        const val DEFAULT_GROQ_VOICE = "troy"
        const val DEFAULT_DEEPGRAM_VOICE = "aura-asteria-en"
        const val MAX_RECENT_LINES = 30

        val GROQ_VOICES = listOf(
            "troy" to "Troy (Warm, friendly)",
            "hannah" to "Hannah (Clear, natural)",
            "diana" to "Diana (Expressive)",
            "daniel" to "Daniel (Calm)",
            "austin" to "Austin (Upbeat)",
            "autumn" to "Autumn (Soft)"
        )

        val DEEPGRAM_VOICES = listOf(
            "aura-asteria-en" to "Asteria · Aura-1 (Budget 2×, Warm)",
            "aura-luna-en" to "Luna · Aura-1 (Budget 2×, Soft)",
            "aura-orion-en" to "Orion · Aura-1 (Budget 2×, Deep)",
            "aura-arcas-en" to "Arcas · Aura-1 (Budget 2×, Casual)",
            "aura-2-thalia-en" to "Thalia · Aura-2 (Warm, clear)",
            "aura-2-apollo-en" to "Apollo · Aura-2 (Casual, confident)",
            "aura-2-helena-en" to "Helena · Aura-2 (Friendly, bright)",
            "aura-2-orpheus-en" to "Orpheus · Aura-2 (Smooth, deep)"
        )
    }
}
