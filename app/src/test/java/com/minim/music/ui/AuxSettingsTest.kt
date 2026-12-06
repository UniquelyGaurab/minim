package com.minim.music.ui

import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.minim.music.MinimApp
import com.minim.music.R
import com.minim.music.data.aux.AuxPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = LaunchTestApp::class)
class AuxSettingsTest {

    private fun openSettings(): MainActivity {
        val app = ApplicationProvider.getApplicationContext<MinimApp>()
        app.preferences.welcomeDone = true
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val m = MainActivity::class.java.declaredMethods.first { it.name == "openSettings" && it.parameterCount == 1 }
        m.isAccessible = true
        m.invoke(a, null)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        return a
    }

    @Test
    fun auxPreferencesPersistFrequencyProviderAndAntiRepeat() {
        val app = ApplicationProvider.getApplicationContext<MinimApp>()
        val prefs = AuxPreferences(app)
        prefs.speakFrequency = AuxPreferences.SpeakFrequency.EVERY_SONG
        assertEquals(AuxPreferences.SpeakFrequency.EVERY_SONG, prefs.speakFrequency)

        prefs.voiceProvider = AuxPreferences.VoiceProvider.DEEPGRAM
        assertEquals(AuxPreferences.VoiceProvider.DEEPGRAM, prefs.voiceProvider)
        prefs.deepgramVoice = "aura-2-apollo-en"
        assertEquals("aura-2-apollo-en", prefs.deepgramVoice)

        prefs.muted = true
        assertTrue(prefs.muted)
        prefs.muted = false
        assertFalse(prefs.muted)

        repeat(35) { i -> prefs.recordLineId("general_transitions:$i") }
        val recent = prefs.recentLineIds()
        assertEquals(AuxPreferences.MAX_RECENT_LINES, recent.size)
        assertFalse(recent.contains("general_transitions:0"))
        assertTrue(recent.contains("general_transitions:34"))
    }

    @Test
    fun auxSettingsStartFoldedAndExpandToToggleControls() {
        val a = openSettings()
        val app = a.application as MinimApp
        assertEquals("Aux", a.findViewById<TextView>(R.id.set_aux_header).text.toString())

        val body = a.findViewById<View>(R.id.set_aux_body)
        assertEquals(View.GONE, body.visibility)

        a.findViewById<View>(R.id.set_aux_expand_row).performClick()
        assertEquals(View.VISIBLE, body.visibility)

        val powerBtn = a.findViewById<TextView>(R.id.set_aux_power_btn)
        assertEquals("Stop Aux", powerBtn.text.toString())
        powerBtn.performClick()
        assertFalse(app.auxPreferences.enabled)
        assertEquals("Start Aux", powerBtn.text.toString())

        powerBtn.performClick()
        assertTrue(app.auxPreferences.enabled)
        assertEquals("Stop Aux", powerBtn.text.toString())

        a.findViewById<View>(R.id.set_aux_mute_row).performClick()
        assertTrue(app.auxPreferences.muted)
        assertEquals("Muted", a.findViewById<TextView>(R.id.set_aux_mute_pick).text.toString())

        a.findViewById<View>(R.id.set_aux_freq_row).performClick()
        a.findViewById<View>(R.id.set_aux_keys_row).performClick()
        a.findViewById<View>(R.id.set_aux_setup_btn).performClick()
    }
}
