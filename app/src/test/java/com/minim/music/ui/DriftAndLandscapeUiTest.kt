package com.minim.music.ui

import android.app.Application
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.minim.music.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DriftAndLandscapeUiTest {

    private val ctx: Context = ApplicationProvider.getApplicationContext<Context>().apply {
        setTheme(R.style.Theme_Minim)
    }

    @Test
    fun driftUiLogic_classifiesModesAndBadgeFormatting() {
        assertTrue(DriftUiLogic.isDriftingSong(driftActive = true, isStory = false))
        assertFalse(DriftUiLogic.isDriftingSong(driftActive = true, isStory = true))
        assertFalse(DriftUiLogic.isDriftingSong(driftActive = false, isStory = false))

        assertEquals(DriftUiLogic.DialMode.COMFORT, DriftUiLogic.dialMode(0.1f))
        assertEquals(DriftUiLogic.DialMode.BALANCED, DriftUiLogic.dialMode(0.5f))
        assertEquals(DriftUiLogic.DialMode.EXPLORE, DriftUiLogic.dialMode(0.9f))
        assertEquals(DriftUiLogic.DIAL_COMFORT, DriftUiLogic.dialValue(DriftUiLogic.DialMode.COMFORT))
        assertEquals(DriftUiLogic.DIAL_BALANCED, DriftUiLogic.dialValue(DriftUiLogic.DialMode.BALANCED))
        assertEquals(DriftUiLogic.DIAL_EXPLORE, DriftUiLogic.dialValue(DriftUiLogic.DialMode.EXPLORE))
        assertEquals("Drifting · Balanced", DriftUiLogic.badgeLabel("Drifting · %1\$s", "Balanced"))
    }

    @Test
    fun landscapeMetrics_computesSpansAndSizesCleanly() {
        assertFalse(LandscapeMetrics.isLandscape(widthPx = 1080, heightPx = 2400, density = 2.625f))
        assertFalse(LandscapeMetrics.isLandscape(widthPx = 900, heightPx = 600, density = 3f)) // 300dp wide
        assertTrue(LandscapeMetrics.isLandscape(widthPx = 2400, heightPx = 1080, density = 2.625f))

        assertEquals(2, LandscapeMetrics.gridSpanCount(contentWidthPx = 1080, density = 2.625f, landscape = false))
        assertEquals(3, LandscapeMetrics.gridSpanCount(contentWidthPx = 1500, density = 2.625f, landscape = true))
        assertEquals(4, LandscapeMetrics.gridSpanCount(contentWidthPx = 2200, density = 2.625f, landscape = true))

        val portraitArt = LandscapeMetrics.portraitNowPlayingArtPx(
            widthPx = 1080,
            heightPx = 2340,
            chromeAndDeckPx = 1050,
            density = 2.625f
        )
        assertEquals((1080 * LandscapeMetrics.PORTRAIT_ART_RATIO).toInt(), portraitArt)

        val landscapeArt = LandscapeMetrics.landscapeNowPlayingArtPx(
            leftPaneWidthPx = 960,
            availableHeightPx = 900,
            density = 2.625f
        )
        assertTrue(landscapeArt in 350..900)

        val artistMax = LandscapeMetrics.artistHeaderMaxHeightPx(viewportHeightPx = 1080, density = 2.625f)
        assertEquals(583, artistMax)

        val d = 3f
        val rhythm = LandscapeMetrics.portraitNowPlayingRhythm(
            widthPx = (410 * d).toInt(),
            availHeightPx = (780 * d).toInt(),
            statusHeightPx = (32 * d).toInt(),
            lyricHeightPx = (56 * d).toInt(),
            deckBelowLyricPx = (232 * d).toInt(),
            density = d
        )
        // Visual gaps across top-bar<->badge, badge<->art, art<->lyric, lyric<->title stay balanced
        assertEquals(rhythm.visualGapPx, rhythm.statusBottomMarginPx)
        assertTrue(rhythm.statusTopMarginPx <= rhythm.visualGapPx)
        assertTrue(rhythm.deckPaddingTopPx < rhythm.visualGapPx)
        assertEquals(rhythm.deckPaddingTopPx, rhythm.lyricGapPx)
        assertTrue(rhythm.deckPaddingBottomPx >= (24 * d).toInt())
    }

    @Test
    fun driftUiController_updatesHomeAndNowPlayingViews() {
        val root = FrameLayout(ctx)
        val home = LayoutInflater.from(ctx).inflate(R.layout.view_home, root, false)
        val np = LayoutInflater.from(ctx).inflate(R.layout.view_now_playing, root, false)
        root.addView(home)
        root.addView(np)

        var tapped = false
        val controller = DriftUiController(
            root = root,
            animationsOn = { false },
            onBadgeTap = { tapped = true }
        )

        val homeText = root.findViewById<TextView>(R.id.home_drift_text)
        val homeDot = root.findViewById<View>(R.id.home_drift_dot)
        val homeListening = root.findViewById<TextView>(R.id.home_listening)
        val npVibing = root.findViewById<TextView>(R.id.np_vibing)
        val npBadge = root.findViewById<View>(R.id.np_drift_badge)
        val npLabel = root.findViewById<TextView>(R.id.np_drift_label)

        controller.update(active = false, currentTrackIsStory = false, driftExplore = 0.5f)
        assertEquals(ctx.getString(R.string.drift_pill), homeText.text.toString())
        assertEquals(View.GONE, homeDot.visibility)
        assertEquals(ctx.getString(R.string.youre_listening), homeListening.text.toString())
        assertEquals(View.VISIBLE, npVibing.visibility)
        assertEquals(View.GONE, npBadge.visibility)

        controller.update(active = true, currentTrackIsStory = false, driftExplore = 0.8f)
        assertEquals(ctx.getString(R.string.drift_drifting), homeText.text.toString())
        assertEquals(View.VISIBLE, homeDot.visibility)
        assertEquals(ctx.getString(R.string.drift_home_listening), homeListening.text.toString())
        assertEquals(View.GONE, npVibing.visibility)
        assertEquals(View.VISIBLE, npBadge.visibility)
        assertTrue(npLabel.text.toString().contains(ctx.getString(R.string.drift_explore)))

        controller.updateDial(0.1f)
        assertTrue(npLabel.text.toString().contains(ctx.getString(R.string.drift_comfort)))

        npBadge.performClick()
        assertTrue(tapped)

        // Stories tapes suppress Drifting song chrome on Now Playing
        controller.update(active = true, currentTrackIsStory = true, driftExplore = 0.5f)
        assertEquals(View.VISIBLE, npVibing.visibility)
        assertEquals(View.GONE, npBadge.visibility)
    }

    @Test
    fun landscapeRailLayout_inflatesAndHighlightsActiveDestination() {
        val railView = LayoutInflater.from(ctx).inflate(R.layout.view_landscape_rail, FrameLayout(ctx), false)
        val rail = LandscapeRail(railView)
        assertNotNull(rail.tabHome)
        assertNotNull(rail.tabStories)
        assertNotNull(rail.tabStats)
        assertNotNull(rail.tabLibrary)

        rail.setActive(activeIndex = 2, showLogo = false, showSearch = true)
        assertEquals(View.GONE, rail.logo.visibility)
        assertEquals(View.VISIBLE, rail.search.visibility)
        assertEquals(View.INVISIBLE, rail.lineHome.visibility)
        assertEquals(View.VISIBLE, rail.lineStats.visibility)

        rail.syncBadges(showStoriesNew = true, showStatsNew = false, showStatsDot = true)
        assertEquals(View.VISIBLE, rail.storiesNew.visibility)
        assertEquals(View.GONE, rail.statsNew.visibility)
        assertEquals(View.VISIBLE, rail.statsDot.visibility)
    }

    @Test
    fun landscapeNowPlayingLayout_switchesToTwoPaneSplitInLandscape() {
        val main = LayoutInflater.from(ctx).inflate(R.layout.activity_main, null) as android.view.ViewGroup
        val rail = LandscapeRail(main.findViewById(R.id.landscape_rail))
        val topRows = listOf<View>(
            main.findViewById(R.id.home_top),
            main.findViewById(R.id.stories_top),
            main.findViewById(R.id.stats_top),
            main.findViewById(R.id.library_top),
            main.findViewById(R.id.search_top)
        )
        val controller = LandscapeController(main, rail, topRows) {}
        main.measure(
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        )
        main.layout(0, 0, 2400, 1080)

        controller.apply(showRailForCurrentScreen = true, homeHasTrack = true)
        assertTrue(controller.isLandscape)
        assertEquals(View.VISIBLE, rail.root.visibility)
        assertEquals(LinearLayout.HORIZONTAL, main.findViewById<LinearLayout>(R.id.np_body).orientation)
        assertEquals(LinearLayout.HORIZONTAL, main.findViewById<LinearLayout>(R.id.list_header_body).orientation)
        assertTrue(main.findViewById<SquareFrameLayout>(R.id.artist_header).maxHeightPx > 0)
        assertEquals(View.GONE, main.findViewById<View>(R.id.home_top).visibility)
    }

    @Test
    fun portraitNowPlayingUpliftsArtPane_andUsesInkAndHairlineControls() {
        val main = LayoutInflater.from(ctx).inflate(R.layout.activity_main, null) as android.view.ViewGroup
        val rail = LandscapeRail(main.findViewById(R.id.landscape_rail))
        val topRows = listOf<View>(
            main.findViewById(R.id.home_top),
            main.findViewById(R.id.stories_top),
            main.findViewById(R.id.stats_top),
            main.findViewById(R.id.library_top),
            main.findViewById(R.id.search_top)
        )
        val controller = LandscapeController(main, rail, topRows) {}
        main.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY)
        )
        main.layout(0, 0, 1080, 2340)

        controller.apply(showRailForCurrentScreen = true, homeHasTrack = true)
        assertFalse(controller.isLandscape)
        val artPane = main.findViewById<LinearLayout>(R.id.np_art_pane)
        val artPaneLp = artPane.layoutParams as LinearLayout.LayoutParams
        assertEquals(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, artPaneLp.height)
        assertEquals(0f, artPaneLp.weight)

        val statusSlot = main.findViewById<View>(R.id.np_status_slot)
        val deck = main.findViewById<LinearLayout>(R.id.np_deck)
        val gapLyric = main.findViewById<View>(R.id.np_gap_lyric)
        val statusLp = statusSlot.layoutParams as LinearLayout.LayoutParams
        val lyricInset = (9f * ctx.resources.displayMetrics.density).toInt()
        assertTrue(kotlin.math.abs(statusLp.bottomMargin - (deck.paddingTop + lyricInset)) <= 6)
        assertTrue(kotlin.math.abs(deck.paddingTop - gapLyric.layoutParams.height) <= 6)

        assertNotNull(main.findViewById<View>(R.id.pc_transport_track))
        assertNotNull(main.findViewById<View>(R.id.pc_play_pill))
        assertNotNull(main.findViewById<View>(R.id.pc_play_icon))
    }
}
