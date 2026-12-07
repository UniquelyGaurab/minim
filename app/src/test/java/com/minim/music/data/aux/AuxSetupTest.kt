package com.minim.music.data.aux

import androidx.test.core.app.ApplicationProvider
import com.minim.music.ui.AuxWelcomeController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 7.5 (82): the Aux key-save fix, the welcome's first-launch rules and starting Aux with music. */
@RunWith(RobolectricTestRunner::class)
class AuxSetupTest {

    // ---- Key input ----

    @Test
    fun pastedKeyEnablesSave() {
        assertFalse(AuxKeyInput.canSave(""))
        assertFalse(AuxKeyInput.canSave("   \n"))
        assertTrue(AuxKeyInput.canSave("dg_1234abcd"))
        // A paste with a trailing newline, spaces or quotes still counts, and saves clean
        assertTrue(AuxKeyInput.canSave(" \"abc123def\"\n"))
        assertEquals("abc123def", AuxKeyInput.clean(" \"abc123def\"\n"))
        assertEquals("abcdef", AuxKeyInput.clean("abc def"))
    }

    // ---- Welcome ----

    @Test
    fun welcomeShowsOnceForNewAndOldUsers() {
        assertTrue(AuxWelcome.needsWelcome(0)) // never seen, including the old one-page setup
        assertTrue(AuxWelcome.needsWelcome(1))
        assertFalse(AuxWelcome.needsWelcome(AuxWelcome.VERSION))
    }

    @Test
    fun welcomeStepsRunInOrder() {
        val s = AuxWelcome.steps
        assertEquals(listOf(AuxWelcome.Step.HELLO, AuxWelcome.Step.KEYS, AuxWelcome.Step.VOICE, AuxWelcome.Step.PRIVACY), s)
        assertNull(AuxWelcome.previous(AuxWelcome.Step.HELLO))
        assertEquals(AuxWelcome.Step.KEYS, AuxWelcome.next(AuxWelcome.Step.HELLO))
        assertNull(AuxWelcome.next(AuxWelcome.Step.PRIVACY))
        assertTrue(AuxWelcome.isLast(AuxWelcome.Step.PRIVACY))
    }

    @Test
    fun welcomeVersionDefaultsToZeroAndPersists() {
        val prefs = AuxPreferences(ApplicationProvider.getApplicationContext())
        assertEquals(0, prefs.welcomeVersion)
        assertTrue(AuxWelcome.needsWelcome(prefs.welcomeVersion))
        prefs.welcomeVersion = AuxWelcome.VERSION
        val again = AuxPreferences(ApplicationProvider.getApplicationContext())
        assertFalse(AuxWelcome.needsWelcome(again.welcomeVersion))
    }

    @Test
    fun blankKeyIsNeverSaved() {
        // (The Android Keystore round trip itself can't run under Robolectric; it's the same
        // AES-GCM path the Gemini key already uses on phones.)
        val prefs = AuxPreferences(ApplicationProvider.getApplicationContext())
        assertFalse(prefs.saveDeepgramApiKey(AuxKeyInput.clean("  \n ")))
        assertFalse(prefs.hasDeepgramApiKey)
    }

    @Test
    fun voiceLabelsReadCleanly() {
        val (name, sub) = AuxWelcomeController.voiceLabel("Asteria · Aura-1 (Budget 2×, Warm)")
        assertEquals("Asteria", name)
        assertEquals("Aura-1 · Warm", sub)
    }

    // ---- Starting Aux plays music ----

    private class FakeDrift(var playingNow: Boolean = false, val canStart: Boolean = true) :
        AuxStarter.DriftPort {
        var starts = 0
        val queue = mutableListOf<String>()
        private var activeFlag = false
        override val active get() = activeFlag
        override val playing get() = playingNow
        override fun start(onResult: (Boolean) -> Unit) {
            starts++
            if (canStart) {
                activeFlag = true; playingNow = true; queue += listOf("song-1", "song-2")
            }
            onResult(canStart)
        }
    }

    private class FakeVoice : AuxStarter.VoicePort {
        val said = mutableListOf<String>()
        override fun greet(line: String) { said += line }
    }

    @Test
    fun startAuxStartsDriftAndASongPlaysWithNothingPlaying() {
        val d = FakeDrift(); val v = FakeVoice()
        var out: AuxStarter.Outcome? = null
        AuxStarter(d, v).start("hey", "fail", fresh = true) { out = it }
        assertEquals(1, d.starts)
        assertTrue(d.active)
        assertTrue(d.playing)
        assertTrue(d.queue.isNotEmpty())
        assertEquals(listOf("hey"), v.said)
        assertEquals(AuxStarter.Outcome.STARTED_DRIFT, out)
    }

    @Test
    fun startAuxTakesOverOtherMusicWhenFresh() {
        val d = FakeDrift(playingNow = true); val v = FakeVoice()
        AuxStarter(d, v).start("hey", "fail", fresh = true)
        assertEquals(1, d.starts)
        assertTrue(d.active)
    }

    @Test
    fun reopeningKeepsWhatIsPlaying() {
        val d = FakeDrift(playingNow = true); val v = FakeVoice()
        var out: AuxStarter.Outcome? = null
        AuxStarter(d, v).start("hey", "fail", fresh = false) { out = it }
        assertEquals(0, d.starts)
        assertEquals(AuxStarter.Outcome.KEPT_OTHER, out)
        // ...but a reopen with nothing playing still starts Drift
        val idle = FakeDrift()
        AuxStarter(idle, FakeVoice()).start("hey", "fail", fresh = false)
        assertEquals(1, idle.starts)
    }

    @Test
    fun driftAlreadyPlayingIsNotRestarted() {
        val d = FakeDrift(); d.start {}
        AuxStarter(d, FakeVoice()).start("hey", "fail", fresh = true)
        assertEquals(1, d.starts)
    }

    @Test
    fun driftFailureSaysSoInsteadOfGreeting() {
        // e.g. offline with nothing saved
        val d = FakeDrift(canStart = false); val v = FakeVoice()
        var out: AuxStarter.Outcome? = null
        AuxStarter(d, v).start("hey", "fail", fresh = true) { out = it }
        assertEquals(listOf("fail"), v.said)
        assertEquals(AuxStarter.Outcome.FAILED, out)
    }

    @Test
    fun musicStartsBeforeTheVoiceSoNoKeyStillPlays() {
        val order = mutableListOf<String>()
        val d = object : AuxStarter.DriftPort {
            override val active = false
            override val playing = false
            override fun start(onResult: (Boolean) -> Unit) { order += "drift"; onResult(true) }
        }
        val v = object : AuxStarter.VoicePort {
            override fun greet(line: String) { order += "voice"; throw IllegalStateException("no voice") }
        }
        try { AuxStarter(d, v).start("hey", "fail", fresh = true) } catch (_: IllegalStateException) {}
        assertEquals(listOf("drift", "voice"), order)
    }
}
