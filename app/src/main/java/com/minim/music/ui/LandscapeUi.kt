package com.minim.music.ui

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.minim.music.R
import kotlin.math.roundToInt

/**
 * Pure sizing and breakpoint math for Minim's lightweight adaptive landscape layouts.
 * Kept pure so every orientation rule is unit-testable on the JVM.
 */
object LandscapeMetrics {

    const val RAIL_WIDTH_DP = 76f
    const val MIN_LANDSCAPE_WIDTH_DP = 480f
    const val READING_MAX_WIDTH_DP = 620f
    const val SHEET_MAX_WIDTH_DP = 520f
    const val MINI_LANDSCAPE_MAX_DP = 320f
    const val PORTRAIT_ART_RATIO = 0.84f
    const val PORTRAIT_MIN_ART_DP = 156f
    const val LANDSCAPE_MIN_ART_DP = 136f
    const val ARTIST_BANNER_MAX_DP = 240f
    const val ARTIST_BANNER_HEIGHT_FRACTION = 0.54f

    /** True when the viewport is genuinely wider than tall and wide enough for split layouts. */
    fun isLandscape(widthPx: Int, heightPx: Int, density: Float): Boolean {
        if (widthPx <= 0 || heightPx <= 0 || density <= 0f) return false
        return widthPx > heightPx && (widthPx / density) >= MIN_LANDSCAPE_WIDTH_DP
    }

    /** Dynamic column count for Library and Shelf grids: 2 in portrait, 3–4 in landscape. */
    fun gridSpanCount(contentWidthPx: Int, density: Float, landscape: Boolean): Int {
        if (!landscape || density <= 0f) return 2
        val dpW = contentWidthPx / density
        return when {
            dpW >= 680f -> 4
            dpW >= 480f -> 3
            else -> 2
        }
    }

    /** Equal-gap vertical rhythm result for portrait Now Playing. */
    data class PortraitNowPlayingRhythm(
        val artSizePx: Int,
        val visualGapPx: Int,
        val statusTopMarginPx: Int,
        val statusBottomMarginPx: Int,
        val deckPaddingTopPx: Int,
        val lyricGapPx: Int,
        val metaGapPx: Int,
        val controlsGapPx: Int,
        val deckPaddingBottomPx: Int
    )

    /**
     * Portrait editorial Now Playing cover size: ~84% of width, capped by remaining vertical space
     * above the bottom-anchored editorial deck, never smaller than [PORTRAIT_MIN_ART_DP].
     */
    fun portraitNowPlayingArtPx(
        widthPx: Int,
        heightPx: Int,
        chromeAndDeckPx: Int,
        density: Float
    ): Int {
        val wanted = (widthPx * PORTRAIT_ART_RATIO).roundToInt()
        val maxH = (heightPx - chromeAndDeckPx).coerceAtLeast(0)
        val floor = (PORTRAIT_MIN_ART_DP * density).roundToInt()
        return minOf(wanted, maxH).coerceAtLeast(minOf(floor, wanted))
    }

    /**
     * Distributes portrait Now Playing vertical breathing room into one equal visual gap across:
     * Close pill <-> Drifting badge <-> Cover <-> Lyrics <-> Title, while lifting the lower deck
     * comfortably above the bottom edge.
     */
    fun portraitNowPlayingRhythm(
        widthPx: Int,
        availHeightPx: Int,
        statusHeightPx: Int,
        lyricHeightPx: Int,
        deckBelowLyricPx: Int,
        density: Float
    ): PortraitNowPlayingRhythm {
        val d = density.coerceAtLeast(1f)
        fun px(dpVal: Float) = (dpVal * d).roundToInt()

        val baseBottomPad = px(24f)
        val minGap = px(12f)
        val maxGap = px(34f)
        val minChrome = statusHeightPx + lyricHeightPx + deckBelowLyricPx + baseBottomPad + minGap * 6
        val artSize = portraitNowPlayingArtPx(widthPx, availHeightPx, minChrome, d)

        val fixedHeight = statusHeightPx + artSize + lyricHeightPx + deckBelowLyricPx + baseBottomPad
        val spare = (availHeightPx - fixedHeight).coerceAtLeast(0)
        val gap = (spare / 6f).roundToInt().coerceIn(px(10f), maxGap)
        val excess = (spare - gap * 6).coerceAtLeast(0)
        val extraTop = (excess * 0.4f).roundToInt()
        val extraBottom = excess - extraTop

        // np_back (28dp) sits centered inside np_top_bar (40dp) -> 6dp trailing air at top bar bottom.
        // Single-line synced lyrics inside 56dp np_lyric carry ~9dp internal vertical centering air.
        val topBarInset = px(6f)
        val lyricInnerInset = px(9f)

        return PortraitNowPlayingRhythm(
            artSizePx = artSize,
            visualGapPx = gap,
            statusTopMarginPx = (gap - topBarInset + extraTop).coerceIn(px(2f), gap),
            statusBottomMarginPx = gap,
            deckPaddingTopPx = (gap - lyricInnerInset).coerceAtLeast(px(2f)),
            lyricGapPx = (gap - lyricInnerInset).coerceAtLeast(px(4f)),
            metaGapPx = gap,
            controlsGapPx = gap,
            deckPaddingBottomPx = baseBottomPad + extraBottom
        )
    }

    /** Landscape 2-pane Now Playing cover size: fits comfortably in the left pane height & width. */
    fun landscapeNowPlayingArtPx(
        leftPaneWidthPx: Int,
        availableHeightPx: Int,
        density: Float
    ): Int {
        val marginPx = (24f * density).roundToInt()
        val maxSide = minOf(leftPaneWidthPx - marginPx, availableHeightPx - marginPx).coerceAtLeast(0)
        val floor = (LANDSCAPE_MIN_ART_DP * density).roundToInt()
        return maxSide.coerceAtLeast(minOf(floor, leftPaneWidthPx))
    }

    /** Bounded Artist/Channel banner height in landscape so songs/shelves appear above the fold. */
    fun artistHeaderMaxHeightPx(viewportHeightPx: Int, density: Float): Int {
        if (viewportHeightPx <= 0 || density <= 0f) return 0
        val cap = (ARTIST_BANNER_MAX_DP * density).roundToInt()
        return minOf((viewportHeightPx * ARTIST_BANNER_HEIGHT_FRACTION).roundToInt(), cap)
    }

    /** Horizontal padding that centers wide reading screens inside [maxWidthDp] with at least [basePadDp]. */
    fun readingSidePaddingPx(contentWidthPx: Int, maxWidthDp: Float, basePadDp: Float, density: Float): Int {
        val base = (basePadDp * density).roundToInt()
        val maxW = (maxWidthDp * density).roundToInt()
        if (contentWidthPx <= maxW + 2 * base) return base
        return ((contentWidthPx - maxW) / 2).coerceAtLeast(base)
    }

    /** Maximum width for bottom sheets in landscape (0 = full width in portrait). */
    fun sheetMaxWidthPx(viewportWidthPx: Int, density: Float, landscape: Boolean): Int {
        if (!landscape || viewportWidthPx <= 0) return 0
        val cap = (SHEET_MAX_WIDTH_DP * density).roundToInt()
        return minOf(viewportWidthPx - (32f * density).roundToInt(), cap).coerceAtLeast(0)
    }
}

/**
 * Shared compact left navigation rail shown in landscape on top-level tabs and Search.
 */
class LandscapeRail(val root: View) {
    val logo: TextView = root.findViewById(R.id.rail_logo)
    val search: View = root.findViewById(R.id.rail_search)
    val tabHome: View = root.findViewById(R.id.rail_tab_home)
    val tabStories: View = root.findViewById(R.id.rail_tab_stories)
    val tabStats: View = root.findViewById(R.id.rail_tab_stats)
    val tabLibrary: View = root.findViewById(R.id.rail_tab_library)
    val lineHome: View = root.findViewById(R.id.rail_line_home)
    val lineStories: View = root.findViewById(R.id.rail_line_stories)
    val lineStats: View = root.findViewById(R.id.rail_line_stats)
    val lineLibrary: View = root.findViewById(R.id.rail_line_library)
    val storiesNew: View = root.findViewById(R.id.rail_stories_new)
    val statsNew: View = root.findViewById(R.id.rail_stats_new)
    val statsDot: View = root.findViewById(R.id.rail_stats_dot)
    val gear: AvatarView = root.findViewById(R.id.rail_gear)

    fun setActive(activeIndex: Int, showLogo: Boolean, showSearch: Boolean) {
        logo.visibility = if (showLogo) View.VISIBLE else View.GONE
        search.visibility = if (showSearch) View.VISIBLE else View.GONE
        lineHome.visibility = if (activeIndex == 0) View.VISIBLE else View.INVISIBLE
        lineStories.visibility = if (activeIndex == 1) View.VISIBLE else View.INVISIBLE
        lineStats.visibility = if (activeIndex == 2) View.VISIBLE else View.INVISIBLE
        lineLibrary.visibility = if (activeIndex == 3) View.VISIBLE else View.INVISIBLE
        // Subtle weight/alpha distinction so the active destination stands out immediately
        tabHome.alpha = if (activeIndex == 0) 1f else 0.62f
        tabStories.alpha = if (activeIndex == 1) 1f else 0.62f
        tabStats.alpha = if (activeIndex == 2) 1f else 0.62f
        tabLibrary.alpha = if (activeIndex == 3) 1f else 0.62f
    }

    fun syncBadges(showStoriesNew: Boolean, showStatsNew: Boolean, showStatsDot: Boolean) {
        storiesNew.visibility = if (showStoriesNew) View.VISIBLE else View.GONE
        statsNew.visibility = if (showStatsNew) View.VISIBLE else View.GONE
        statsDot.visibility = if (showStatsDot) View.VISIBLE else View.GONE
    }
}

/**
 * In-place adaptive layout coordinator for Minim.
 * Switches portrait ↔ landscape live inside [MainActivity.onConfigurationChanged] with zero
 * Activity recreation, zero bitmap reloads, and zero extra view inflations.
 */
class LandscapeController(
    private val root: ViewGroup,
    val rail: LandscapeRail,
    private val portraitTopRows: List<View>,
    private val onListHeaderChanged: () -> Unit
) {
    private val density = root.resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).roundToInt()

    var isLandscape: Boolean = false
        private set

    private var appliedLandscape: Boolean? = null
    private var lastHomeHasTrack: Boolean? = null
    private var lastWidth = 0
    private var lastHeight = 0

    // Cached portrait ConstraintSet for Home so returning to portrait is exact
    private val homeLayout: ConstraintLayout? = root.findViewById(R.id.screen_home)
    private val portraitHomeSet = ConstraintSet()
    private var portraitHomeCaptured = false

    // Top-level screens that sit beside the left rail in landscape
    private val railScreens: List<View> = listOfNotNull(
        root.findViewById(R.id.screen_home),
        root.findViewById(R.id.screen_stories),
        root.findViewById(R.id.screen_stats),
        root.findViewById(R.id.screen_library),
        root.findViewById(R.id.screen_search)
    )

    // Now Playing views
    private val npBody: LinearLayout? = root.findViewById(R.id.np_body)
    private val npTopBar: View? = root.findViewById(R.id.np_top_bar)
    private val npArtPane: LinearLayout? = root.findViewById(R.id.np_art_pane)
    private val npStatusSlot: View? = root.findViewById(R.id.np_status_slot)
    private val npArt: ImageView? = root.findViewById(R.id.np_art)
    private val npDeck: LinearLayout? = root.findViewById(R.id.np_deck)
    private val npLyric: NowPlayingLyricView? = root.findViewById(R.id.np_lyric)
    private val npGapLyric: View? = root.findViewById(R.id.np_gap_lyric)
    private val npGapMeta: View? = root.findViewById(R.id.np_gap_meta)
    private val npGapControls: View? = root.findViewById(R.id.np_gap_controls)
    private val npPillRow: View? = root.findViewById(R.id.np_pill_row)

    // Floating mini player
    private val floatMiniRoot: View? = root.findViewById(R.id.mini_player)

    // Grids, Artist, Playlist, Reading screens, Sheets, Welcome
    private val libraryGrid: RecyclerView? = root.findViewById(R.id.library_grid)
    private val shelfGrid: RecyclerView? = root.findViewById(R.id.shelf_grid)
    private val libraryPills: View? = root.findViewById(R.id.library_pills)
    private val artistHeader: SquareFrameLayout? = root.findViewById(R.id.artist_header)
    private val listHeaderBody: LinearLayout? = root.findViewById(R.id.list_header_body)
    private val listCoverRow: LinearLayout? = root.findViewById(R.id.list_cover_row)
    private val listCover: View? = root.findViewById(R.id.list_cover)
    private val listCoverSpacer: View? = root.findViewById(R.id.list_cover_spacer)
    private val listShare: View? = root.findViewById(R.id.list_share)
    private val listAddSongs: View? = root.findViewById(R.id.list_add_songs)
    private val listHeaderMeta: LinearLayout? = root.findViewById(R.id.list_header_meta)
    private val listTitleRow: LinearLayout? = root.findViewById(R.id.list_title_row)
    private val listSubtitleRow: View? = root.findViewById(R.id.list_subtitle_row)
    private val listFilterRow: View? = root.findViewById(R.id.list_filter_row)
    private val listPills: LinearLayout? = root.findViewById(R.id.list_pills)
    private val statsScroll: ViewGroup? = root.findViewById(R.id.stats_scroll)
    private val settingsContent: View? = root.findViewById(R.id.settings_content)
    private val queueList: View? = root.findViewById(R.id.queue_list)
    private val storiesList: View? = root.findViewById(R.id.stories_list)
    private val searchBar: View? = root.findViewById(R.id.search_bar)
    private val sheetPanel: SheetPanel? = root.findViewById(R.id.sheet_panel)
    private val welcomePage1: View? = root.findViewById(R.id.welcome_page_1)
    private val welcomePage2: View? = root.findViewById(R.id.welcome_page_2)
    private val welcomePage3: View? = root.findViewById(R.id.welcome_page_3)
    private val welcomeTitle1: TextView? = root.findViewById(R.id.welcome_title_1)
    private val welcomeTitle2: TextView? = root.findViewById(R.id.welcome_title_2)
    private val welcomeTitle3: TextView? = root.findViewById(R.id.welcome_title_3)

    init {
        homeLayout?.let {
            portraitHomeSet.clone(it)
            ignoreHomeVisibilities(portraitHomeSet)
            portraitHomeCaptured = true
        }
        // Editorial Now Playing uses left-aligned synced lyrics matching left-aligned title/artist
        npLyric?.editorialAlign = true
    }

    private fun ignoreHomeVisibilities(set: ConstraintSet) {
        for (id in intArrayOf(
            R.id.home_top, R.id.home_listening, R.id.home_mini, R.id.home_mini_actions,
            R.id.home_greeting, R.id.home_search, R.id.home_drift, R.id.home_gemini,
            R.id.home_banner, R.id.home_hint
        )) {
            set.setVisibilityMode(id, ConstraintSet.VISIBILITY_MODE_IGNORE)
        }
    }

    /** Available workspace width inside the root's system-bar padding. */
    private fun workspaceWidth(): Int {
        val rw = root.width.takeIf { it > 0 } ?: root.resources.displayMetrics.widthPixels
        return (rw - root.paddingLeft - root.paddingRight).coerceAtLeast(0)
    }

    private fun workspaceHeight(): Int {
        val rh = root.height.takeIf { it > 0 } ?: root.resources.displayMetrics.heightPixels
        return (rh - root.paddingTop - root.paddingBottom).coerceAtLeast(0)
    }

    /** Width available to Home's greeting text (left column in landscape when a track is playing). */
    fun homeGreetingAvailableWidthPx(hasTrack: Boolean): Int {
        val contentW = workspaceWidth() - if (isLandscape) dp(LandscapeMetrics.RAIL_WIDTH_DP) else 0
        if (!isLandscape) return contentW
        return if (hasTrack) (contentW * 0.54f).roundToInt() else contentW
    }

    /** Width available to Home's mini pill (right column in landscape). */
    fun homeMiniAvailableWidthPx(): Int {
        val contentW = workspaceWidth() - if (isLandscape) dp(LandscapeMetrics.RAIL_WIDTH_DP) else 0
        if (!isLandscape) return contentW
        return (contentW * 0.46f).roundToInt()
    }

    /** Re-evaluates orientation & reapplies adaptive rules across all screens. */
    fun apply(
        showRailForCurrentScreen: Boolean,
        homeHasTrack: Boolean
    ) {
        val w = workspaceWidth()
        val h = workspaceHeight()
        if (w <= 0 || h <= 0) return
        val land = LandscapeMetrics.isLandscape(w, h, density)
        val orientationChanged = appliedLandscape != land
        val sizeChanged = w != lastWidth || h != lastHeight
        isLandscape = land
        lastWidth = w
        lastHeight = h

        // Rail visibility updates on every navigation change too (overlays hide the rail)
        rail.root.visibility = if (land && showRailForCurrentScreen) View.VISIBLE else View.GONE

        if (orientationChanged || sizeChanged) {
            appliedLandscape = land
            val railW = if (land) dp(LandscapeMetrics.RAIL_WIDTH_DP) else 0
            val contentW = (w - railW).coerceAtLeast(0)

            // 1. Toggle portrait top bars vs. left padding for shared landscape rail
            for (row in portraitTopRows) {
                row.visibility = if (land) View.GONE else View.VISIBLE
            }
            for (screen in railScreens) {
                if (screen.paddingStart != railW) {
                    screen.setPaddingRelative(railW, screen.paddingTop, screen.paddingEnd, screen.paddingBottom)
                }
            }

            // 2. Floating mini player: bottom-center in portrait, bottom-end compact in landscape
            applyFloatingMini(land, contentW)

            // 3. Dynamic grid spans for Library & Shelf
            applyGrids(land, contentW, w)

            // 4. Artist/Channel bounded header in landscape
            artistHeader?.maxHeightPx = if (land) LandscapeMetrics.artistHeaderMaxHeightPx(h, density) else 0

            // 5. Playlist / Liked Songs compact horizontal header in landscape
            if (orientationChanged) {
                applyListHeader(land)
                onListHeaderChanged()
            }

            // 6. Reading-width constraints for Stats, Settings, Queue, Stories, Search, Sheets, Welcome
            applyReadingColumns(land, contentW, w)
            applyWelcome(land)
        }

        // 7. Home layout depends on both orientation and whether a track is active
        if (orientationChanged || sizeChanged || lastHomeHasTrack != homeHasTrack) {
            lastHomeHasTrack = homeHasTrack
            applyHomeLayout(land, homeHasTrack)
        }

        // 8. Now Playing sizing runs whenever viewport or orientation changes
        fitNowPlaying()
    }

    /** Sizes and arranges Now Playing for either Portrait Editorial or Landscape 2-Pane Split. */
    fun fitNowPlaying() {
        val w = workspaceWidth()
        val h = workspaceHeight()
        val body = npBody ?: return
        val artPane = npArtPane ?: return
        val deck = npDeck ?: return
        val art = npArt ?: return
        if (w <= 0 || h <= 0) return

        val land = LandscapeMetrics.isLandscape(w, h, density)
        val topBarH = (npTopBar?.layoutParams?.height ?: dp(40f)) + dp(8f)
        val availH = (h - topBarH).coerceAtLeast(0)

        if (land) {
            if (body.orientation != LinearLayout.HORIZONTAL) body.orientation = LinearLayout.HORIZONTAL
            body.gravity = Gravity.CENTER_VERTICAL
            body.setPaddingRelative(dp(24f), 0, dp(24f), dp(8f))

            // Move status/Drifting badge into the top of the right editorial deck
            moveStatusSlot(into = deck, index = 0, startAligned = true)

            val leftW = ((w - dp(48f)) * 0.43f).roundToInt()
            val artSize = LandscapeMetrics.landscapeNowPlayingArtPx(leftW, availH, density)

            artPane.updateLayoutParams<LinearLayout.LayoutParams> {
                width = 0
                height = ViewGroup.LayoutParams.MATCH_PARENT
                weight = 0.43f
                marginEnd = dp(16f)
            }
            artPane.gravity = Gravity.CENTER

            art.updateLayoutParams {
                width = artSize
                height = artSize
            }

            deck.updateLayoutParams<LinearLayout.LayoutParams> {
                width = 0
                height = ViewGroup.LayoutParams.MATCH_PARENT
                weight = 0.57f
                marginStart = dp(8f)
            }
            deck.gravity = Gravity.CENTER_VERTICAL
            deck.setPadding(0, dp(4f), 0, dp(8f))

            // Compact vertical gaps so lyrics, title, controls, and pills fit comfortably on 360dp height
            setHeight(npLyric, dp(52f))
            setHeight(npGapLyric, dp(4f))
            setHeight(npGapMeta, dp(8f))
            setHeight(npGapControls, dp(10f))
            (npPillRow?.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                if (lp.gravity != Gravity.START) {
                    lp.gravity = Gravity.START
                    npPillRow.layoutParams = lp
                }
            }
        } else {
            if (body.orientation != LinearLayout.VERTICAL) body.orientation = LinearLayout.VERTICAL
            body.gravity = Gravity.CENTER_HORIZONTAL
            body.setPaddingRelative(0, 0, 0, 0)

            // Restore status/Drifting badge cleanly above the hero artwork
            moveStatusSlot(into = artPane, index = 0, startAligned = false)

            artPane.updateLayoutParams<LinearLayout.LayoutParams> {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                weight = 0f
                marginEnd = 0
            }
            artPane.gravity = Gravity.CENTER_HORIZONTAL

            val wantedWidth = (w * LandscapeMetrics.PORTRAIT_ART_RATIO).roundToInt()
            val lyricH = dp(56f)
            setHeight(npLyric, lyricH)
            setHeight(npGapLyric, 0)
            setHeight(npGapMeta, 0)
            setHeight(npGapControls, 0)
            (npPillRow?.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                if (lp.gravity != Gravity.CENTER_HORIZONTAL) {
                    lp.gravity = Gravity.CENTER_HORIZONTAL
                    npPillRow.layoutParams = lp
                }
            }

            // Measure only the fixed lower-deck core (title, artist, controls, bottom pills)
            deck.gravity = Gravity.NO_GRAVITY
            deck.setPadding(0, 0, 0, 0)
            val wSpec = View.MeasureSpec.makeMeasureSpec(wantedWidth, View.MeasureSpec.EXACTLY)
            val hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            deck.measure(wSpec, hSpec)
            val deckBelowLyric = (deck.measuredHeight - lyricH).coerceAtLeast(0)
            val statusH = dp(32f)

            val rhythm = LandscapeMetrics.portraitNowPlayingRhythm(
                widthPx = w,
                availHeightPx = availH,
                statusHeightPx = statusH,
                lyricHeightPx = lyricH,
                deckBelowLyricPx = deckBelowLyric,
                density = density
            )

            (npStatusSlot?.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                lp.topMargin = rhythm.statusTopMarginPx
                lp.bottomMargin = rhythm.statusBottomMarginPx
                npStatusSlot.layoutParams = lp
            }
            art.updateLayoutParams {
                width = rhythm.artSizePx
                height = rhythm.artSizePx
            }
            setHeight(npGapLyric, rhythm.lyricGapPx)
            setHeight(npGapMeta, rhythm.metaGapPx)
            setHeight(npGapControls, rhythm.controlsGapPx)
            deck.setPadding(0, rhythm.deckPaddingTopPx, 0, rhythm.deckPaddingBottomPx)
            deck.updateLayoutParams<LinearLayout.LayoutParams> {
                width = wantedWidth
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                weight = 0f
                marginStart = 0
            }
        }
    }

    private fun moveStatusSlot(into: ViewGroup, index: Int, startAligned: Boolean) {
        val slot = npStatusSlot ?: return
        if (slot.parent !== into) {
            (slot.parent as? ViewGroup)?.removeView(slot)
            into.addView(slot, index.coerceAtMost(into.childCount))
        }
        (slot.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
            lp.gravity = if (startAligned) Gravity.START else Gravity.CENTER_HORIZONTAL
            lp.topMargin = 0
            lp.bottomMargin = if (startAligned) dp(4f) else dp(16f)
            slot.layoutParams = lp
        }
        // Align inner children to match slot gravity
        if (slot is FrameLayout) {
            val childGravity = if (startAligned) (Gravity.START or Gravity.CENTER_VERTICAL) else Gravity.CENTER
            for (i in 0 until slot.childCount) {
                val c = slot.getChildAt(i)
                val clp = c.layoutParams as? FrameLayout.LayoutParams ?: continue
                if (clp.gravity != childGravity) {
                    clp.gravity = childGravity
                    c.layoutParams = clp
                }
            }
        }
    }

    private fun applyHomeLayout(land: Boolean, hasTrack: Boolean) {
        val home = homeLayout ?: return
        if (!portraitHomeCaptured) return
        if (!land) {
            portraitHomeSet.applyTo(home)
            return
        }

        val set = ConstraintSet()
        set.clone(portraitHomeSet)
        ignoreHomeVisibilities(set)

        // Left pane boundary: full width when idle, or 54% split when mini player sits on the right
        val leftEndId = if (hasTrack) R.id.home_gl_split else ConstraintSet.PARENT_ID
        val leftEndSide = if (hasTrack) ConstraintSet.START else ConstraintSet.END
        val leftStartSide = ConstraintSet.START

        // Clear portrait constraints for views we rearrange
        for (id in intArrayOf(
            R.id.home_greeting, R.id.home_search, R.id.home_drift, R.id.home_gemini,
            R.id.home_banner, R.id.home_hint, R.id.home_listening, R.id.home_mini, R.id.home_mini_actions
        )) {
            set.clear(id, ConstraintSet.TOP)
            set.clear(id, ConstraintSet.BOTTOM)
            set.clear(id, ConstraintSet.START)
            set.clear(id, ConstraintSet.END)
        }

        // Greeting + primary pill row vertically centered in left column
        set.constrainedWidth(R.id.home_greeting, true)
        set.connect(R.id.home_greeting, ConstraintSet.START, ConstraintSet.PARENT_ID, leftStartSide, dp(20f))
        set.connect(R.id.home_greeting, ConstraintSet.END, leftEndId, leftEndSide, dp(20f))
        set.connect(R.id.home_greeting, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP, dp(20f))
        set.connect(R.id.home_greeting, ConstraintSet.BOTTOM, R.id.home_search, ConstraintSet.TOP, dp(18f))
        set.setVerticalChainStyle(R.id.home_greeting, ConstraintSet.CHAIN_PACKED)

        // Search + Drift side-by-side horizontally for compact vertical rhythm
        set.connect(R.id.home_search, ConstraintSet.TOP, R.id.home_greeting, ConstraintSet.BOTTOM, dp(18f))
        set.connect(R.id.home_search, ConstraintSet.BOTTOM, R.id.home_gemini, ConstraintSet.TOP, dp(10f))
        set.connect(R.id.home_search, ConstraintSet.START, ConstraintSet.PARENT_ID, leftStartSide, dp(16f))
        set.connect(R.id.home_search, ConstraintSet.END, R.id.home_drift, ConstraintSet.START, dp(8f))
        set.setHorizontalChainStyle(R.id.home_search, ConstraintSet.CHAIN_PACKED)

        set.connect(R.id.home_drift, ConstraintSet.TOP, R.id.home_search, ConstraintSet.TOP)
        set.connect(R.id.home_drift, ConstraintSet.BOTTOM, R.id.home_search, ConstraintSet.BOTTOM)
        set.connect(R.id.home_drift, ConstraintSet.START, R.id.home_search, ConstraintSet.END, dp(8f))
        set.connect(R.id.home_drift, ConstraintSet.END, leftEndId, leftEndSide, dp(16f))

        // Ask Gemini pill neatly below the primary row, chained with optional festival banner
        set.connect(R.id.home_gemini, ConstraintSet.TOP, R.id.home_search, ConstraintSet.BOTTOM, dp(10f))
        set.connect(R.id.home_gemini, ConstraintSet.BOTTOM, R.id.home_banner, ConstraintSet.TOP, dp(10f))
        set.connect(R.id.home_gemini, ConstraintSet.START, ConstraintSet.PARENT_ID, leftStartSide)
        set.connect(R.id.home_gemini, ConstraintSet.END, leftEndId, leftEndSide)

        // Optional festival banner participates cleanly in the vertical chain (collapses when GONE)
        set.connect(R.id.home_banner, ConstraintSet.TOP, R.id.home_gemini, ConstraintSet.BOTTOM, dp(10f))
        set.connect(R.id.home_banner, ConstraintSet.BOTTOM, R.id.home_hint, ConstraintSet.TOP, dp(8f))
        set.connect(R.id.home_banner, ConstraintSet.START, ConstraintSet.PARENT_ID, leftStartSide)
        set.connect(R.id.home_banner, ConstraintSet.END, leftEndId, leftEndSide)

        // Quiet tip anchored cleanly near bottom of left column
        set.connect(R.id.home_hint, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM, dp(12f))
        set.connect(R.id.home_hint, ConstraintSet.START, ConstraintSet.PARENT_ID, leftStartSide, dp(16f))
        set.connect(R.id.home_hint, ConstraintSet.END, leftEndId, leftEndSide, dp(16f))

        // Right column: listening caption + Home mini pill + 3 quick action circles, vertically centered
        set.connect(R.id.home_listening, ConstraintSet.START, R.id.home_gl_split, ConstraintSet.END, dp(12f))
        set.connect(R.id.home_listening, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END, dp(20f))
        set.connect(R.id.home_listening, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
        set.connect(R.id.home_listening, ConstraintSet.BOTTOM, R.id.home_mini, ConstraintSet.TOP, dp(8f))
        set.setVerticalChainStyle(R.id.home_listening, ConstraintSet.CHAIN_PACKED)

        set.connect(R.id.home_mini, ConstraintSet.START, R.id.home_gl_split, ConstraintSet.END, dp(12f))
        set.connect(R.id.home_mini, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END, dp(20f))
        set.connect(R.id.home_mini, ConstraintSet.TOP, R.id.home_listening, ConstraintSet.BOTTOM, dp(8f))
        set.connect(R.id.home_mini, ConstraintSet.BOTTOM, R.id.home_mini_actions, ConstraintSet.TOP, dp(8f))

        set.connect(R.id.home_mini_actions, ConstraintSet.START, R.id.home_gl_split, ConstraintSet.END, dp(12f))
        set.connect(R.id.home_mini_actions, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END, dp(20f))
        set.connect(R.id.home_mini_actions, ConstraintSet.TOP, R.id.home_mini, ConstraintSet.BOTTOM, dp(8f))
        set.connect(R.id.home_mini_actions, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)

        set.applyTo(home)
    }

    private fun applyFloatingMini(land: Boolean, contentW: Int) {
        val mini = floatMiniRoot ?: return
        val lp = mini.layoutParams as? FrameLayout.LayoutParams ?: return
        if (land) {
            lp.gravity = Gravity.BOTTOM or Gravity.END
            lp.width = minOf(dp(LandscapeMetrics.MINI_LANDSCAPE_MAX_DP), (contentW - dp(32f)).coerceAtLeast(dp(220f)))
            lp.marginStart = dp(16f)
            lp.marginEnd = dp(20f)
            lp.bottomMargin = dp(16f)
        } else {
            lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            lp.marginStart = dp(MiniPill.SIDE_MARGIN_DP)
            lp.marginEnd = dp(MiniPill.SIDE_MARGIN_DP)
            lp.bottomMargin = dp(26f)
        }
        mini.layoutParams = lp
    }

    private fun applyGrids(land: Boolean, railContentW: Int, fullW: Int) {
        (libraryGrid?.layoutManager as? GridLayoutManager)?.let { lm ->
            val spans = LandscapeMetrics.gridSpanCount(railContentW, density, land)
            if (lm.spanCount != spans) lm.spanCount = spans
        }
        (shelfGrid?.layoutManager as? GridLayoutManager)?.let { lm ->
            val spans = LandscapeMetrics.gridSpanCount(fullW, density, land)
            if (lm.spanCount != spans) lm.spanCount = spans
        }
        libraryPills?.let { pills ->
            val lp = pills.layoutParams as? ViewGroup.MarginLayoutParams ?: return@let
            val side = if (land) LandscapeMetrics.readingSidePaddingPx(railContentW, 540f, 24f, density) else dp(36f)
            lp.marginStart = side
            lp.marginEnd = side
            lp.topMargin = if (land) dp(14f) else dp(22f)
            pills.layoutParams = lp
        }
    }

    private fun applyListHeader(land: Boolean) {
        val body = listHeaderBody ?: return
        val coverRow = listCoverRow ?: return
        val cover = listCover ?: return
        val spacer = listCoverSpacer ?: return
        val meta = listHeaderMeta ?: return
        val titleRow = listTitleRow ?: return
        val subRow = listSubtitleRow ?: return
        val filterRow = listFilterRow ?: return
        val pills = listPills ?: return

        if (land) {
            body.orientation = LinearLayout.HORIZONTAL
            body.gravity = Gravity.CENTER_VERTICAL
            body.setPaddingRelative(dp(28f), dp(14f), dp(24f), dp(6f))

            coverRow.updateLayoutParams<LinearLayout.LayoutParams> {
                width = ViewGroup.LayoutParams.WRAP_CONTENT
                marginStart = 0
                topMargin = 0
                marginEnd = dp(18f)
            }
            cover.updateLayoutParams {
                width = dp(88f)
                height = dp(88f)
            }
            spacer.visibility = View.GONE
            moveView(listShare, into = titleRow, topMarginPx = 0)
            moveView(listAddSongs, into = titleRow, topMarginPx = 0)

            meta.updateLayoutParams<LinearLayout.LayoutParams> {
                width = 0
                weight = 1f
            }
            setHorizontalMargins(titleRow, 0, 0, top = 0)
            setHorizontalMargins(subRow, 0, 0, top = dp(2f))
            setHorizontalMargins(filterRow, 0, 0, top = dp(8f))
            setHorizontalMargins(pills, 0, 0, top = dp(10f))
        } else {
            body.orientation = LinearLayout.VERTICAL
            body.gravity = Gravity.NO_GRAVITY
            body.setPaddingRelative(0, 0, 0, 0)

            coverRow.updateLayoutParams<LinearLayout.LayoutParams> {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                marginStart = dp(36f)
                topMargin = dp(30f)
                marginEnd = dp(24f)
            }
            cover.updateLayoutParams {
                width = dp(140f)
                height = dp(140f)
            }
            spacer.visibility = View.VISIBLE
            moveView(listShare, into = coverRow, topMarginPx = dp(2f))
            moveView(listAddSongs, into = coverRow, topMarginPx = dp(2f))

            meta.updateLayoutParams<LinearLayout.LayoutParams> {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                weight = 0f
            }
            setHorizontalMargins(titleRow, dp(36f), dp(24f), top = dp(16f))
            setHorizontalMargins(subRow, dp(36f), 0, top = dp(4f))
            setHorizontalMargins(filterRow, dp(36f), 0, top = dp(14f))
            setHorizontalMargins(pills, dp(36f), dp(24f), top = dp(16f))
        }
    }

    private fun moveView(child: View?, into: ViewGroup?, topMarginPx: Int) {
        if (child == null || into == null) return
        if (child.parent !== into) {
            (child.parent as? ViewGroup)?.removeView(child)
            into.addView(child)
        }
        (child.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
            lp.topMargin = topMarginPx
            child.layoutParams = lp
        }
    }

    private fun applyReadingColumns(land: Boolean, railContentW: Int, fullW: Int) {
        // Stats inner column
        val statsInner = statsScroll?.getChildAt(0)
        if (statsInner != null) {
            val side = if (land) LandscapeMetrics.readingSidePaddingPx(
                railContentW, LandscapeMetrics.READING_MAX_WIDTH_DP, 24f, density
            ) else dp(30f)
            val top = if (land) dp(16f) else dp(26f)
            if (statsInner.paddingStart != side || statsInner.paddingTop != top) {
                statsInner.setPaddingRelative(side, top, side, statsInner.paddingBottom)
            }
        }

        // Settings content column
        settingsContent?.let { sc ->
            val side = if (land) LandscapeMetrics.readingSidePaddingPx(
                fullW, LandscapeMetrics.READING_MAX_WIDTH_DP, 28f, density
            ) else dp(30f)
            if (sc.paddingStart != side) {
                sc.setPaddingRelative(side, sc.paddingTop, side, sc.paddingBottom)
            }
        }

        // Queue list centered column
        queueList?.let { ql ->
            val side = if (land) LandscapeMetrics.readingSidePaddingPx(
                fullW, LandscapeMetrics.READING_MAX_WIDTH_DP, 24f, density
            ) else 0
            if (ql.paddingStart != side) {
                ql.setPaddingRelative(side, ql.paddingTop, side, ql.paddingBottom)
            }
        }

        // Stories list slightly tighter top padding in landscape
        storiesList?.let { sl ->
            val top = if (land) dp(12f) else dp(24f)
            if (sl.paddingTop != top) sl.setPadding(sl.paddingLeft, top, sl.paddingRight, sl.paddingBottom)
        }

        // Search bar tighter top margin & comfortable max width in landscape
        searchBar?.let { sb ->
            val side = if (land) LandscapeMetrics.readingSidePaddingPx(railContentW, 640f, 24f, density) else dp(34f)
            sb.setPaddingRelative(side, sb.paddingTop, if (land) side else dp(32f), sb.paddingBottom)
            val lp = sb.layoutParams as? ViewGroup.MarginLayoutParams
            if (lp != null) {
                val top = if (land) dp(12f) else dp(14f)
                if (lp.topMargin != top) {
                    lp.topMargin = top
                    sb.layoutParams = lp
                }
            }
        }

        // Bottom sheets: centered max width & slightly shorter cap in landscape
        sheetPanel?.let { sp ->
            sp.maxWidthPx = LandscapeMetrics.sheetMaxWidthPx(fullW, density, land)
            sp.maxHeightFraction = if (land) 0.84f else 0.88f
            val lp = sp.layoutParams as? FrameLayout.LayoutParams
            if (lp != null) {
                val g = if (land) (Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) else Gravity.BOTTOM
                if (lp.gravity != g) {
                    lp.gravity = g
                    sp.layoutParams = lp
                }
            }
        }
    }

    private fun applyWelcome(land: Boolean) {
        val topPad = if (land) dp(42f) else dp(64f)
        val bottomPad = if (land) dp(20f) else dp(72f)
        val titleSp = if (land) 30f else 40f
        for (page in listOfNotNull(welcomePage1, welcomePage2, welcomePage3)) {
            if (page.paddingTop != topPad || page.paddingBottom != bottomPad) {
                page.setPaddingRelative(page.paddingStart, topPad, page.paddingEnd, bottomPad)
            }
        }
        for (t in listOfNotNull(welcomeTitle1, welcomeTitle2, welcomeTitle3)) {
            t.textSize = titleSp
        }
    }

    private fun setHeight(v: View?, h: Int) {
        val view = v ?: return
        val lp = view.layoutParams ?: return
        if (lp.height != h) {
            lp.height = h
            view.layoutParams = lp
        }
    }

    private fun setHorizontalMargins(v: View, start: Int, end: Int, top: Int) {
        val lp = v.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        lp.marginStart = start
        lp.marginEnd = end
        lp.topMargin = top
        v.layoutParams = lp
    }
}
