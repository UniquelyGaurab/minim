package com.minim.music.data.aux

import android.content.Context
import android.content.SharedPreferences

/**
 * V8 Aux preferences (stored in its own SharedPreferences file so existing prefs stay untouched).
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

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var muted: Boolean
        get() = prefs.getBoolean(KEY_MUTED, false)
        set(value) = prefs.edit().putBoolean(KEY_MUTED, value).apply()

    var speakFrequency: SpeakFrequency
        get() = SpeakFrequency.fromKey(prefs.getString(KEY_SPEAK_FREQUENCY, null))
        set(value) = prefs.edit().putString(KEY_SPEAK_FREQUENCY, value.key).apply()

    var voiceName: String?
        get() = prefs.getString(KEY_VOICE_NAME, null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString(KEY_VOICE_NAME, value).apply()

    var onboarded: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDED, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDED, value).apply()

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
        private const val KEY_ENABLED = "aux_enabled"
        private const val KEY_MUTED = "aux_muted"
        private const val KEY_SPEAK_FREQUENCY = "aux_speak_frequency"
        private const val KEY_VOICE_NAME = "aux_voice_name"
        private const val KEY_ONBOARDED = "aux_onboarded"
        private const val KEY_RECENT_LINE_IDS = "aux_recent_line_ids"
        const val MAX_RECENT_LINES = 30
    }
}
