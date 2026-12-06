package com.minim.music.data.aux

import androidx.test.core.app.ApplicationProvider
import com.minim.music.MinimApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class AuxRouterAndRadioTest {

    @Test
    fun localParserRoutesDirectCommandsAndProtectsSongTitles() {
        assertEquals(AuxIntent.SkipNext, AuxLocalParser.parse("skip"))
        assertEquals(AuxIntent.Pause, AuxLocalParser.parse("pause"))
        assertEquals(AuxIntent.Resume, AuxLocalParser.parse("resume"))
        assertEquals(AuxIntent.MoreLikeThis, AuxLocalParser.parse("more like this"))
        assertEquals(AuxIntent.SwitchVibe, AuxLocalParser.parse("switch the vibe"))
        assertEquals(AuxIntent.StartDrift, AuxLocalParser.parse("start drift"))
        assertEquals(AuxIntent.LateNightMode, AuxLocalParser.parse("late night mode"))

        assertEquals(AuxIntent.PlayNext("Ranjha - Jasleen Royal"), AuxLocalParser.parse("play Ranjha by Jasleen Royal next"))
        assertEquals(AuxIntent.Queue("Starboy - The Weeknd"), AuxLocalParser.parse("add Starboy by The Weeknd to queue"))
        assertEquals(AuxIntent.PlayNow("Blinding Lights"), AuxLocalParser.parse("play Blinding Lights right now"))

        // Protected titles containing "now" or "next" must not be mangled into PlayNext
        assertEquals(AuxIntent.PlayNow("Don't Stop Me Now"), AuxLocalParser.parse("play Don't Stop Me Now"))
        assertEquals(AuxIntent.PlayNow("Thank U, Next"), AuxLocalParser.parse("play Thank U, Next"))

        assertTrue(AuxLocalParser.parse("roast my queue") is AuxIntent.AskGemini)
        assertTrue(AuxLocalParser.parse("give me 2 AM rainy coding music") is AuxIntent.AskGemini)
    }

    @Test
    fun radioHostPrioritizesDoubleSkipRoast() {
        val app = ApplicationProvider.getApplicationContext<MinimApp>()
        val prefs = AuxPreferences(app)
        val tts = AuxTtsManager(app, prefs)
        val host = AuxRadioHost(prefs, tts, Random(1))

        assertEquals(
            AuxBucket.DOUBLE_SKIP_ROAST,
            host.chooseBucket(isDoubleSkip = true, playCount = 20, hasTopArtist = true, hour24 = 23)
        )
    }

    @Test
    fun deepgramDefaultsToLowCostAura1AndIncludesAura2() {
        val app = ApplicationProvider.getApplicationContext<MinimApp>()
        val prefs = AuxPreferences(app)
        assertEquals("aura-asteria-en", prefs.deepgramVoice)
        assertTrue(AuxPreferences.DEEPGRAM_VOICES.any { it.first.startsWith("aura-") && it.second.contains("Aura-1") })
        assertTrue(AuxPreferences.DEEPGRAM_VOICES.any { it.first.startsWith("aura-2-") })
    }
}
