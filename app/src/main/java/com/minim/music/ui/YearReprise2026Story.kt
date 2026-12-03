package com.minim.music.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.minim.music.R
import com.minim.music.data.stats.StatsFormat
import com.minim.music.data.stats.TimeFormat
import com.minim.music.data.stats.YearReprise2026Data
import com.minim.music.data.stats.YearReprise2026Slides
import com.minim.music.data.stats.YearReprise2026Slides.SlideKind
import com.minim.music.ui.YearReprise2026Card.CardSize
import com.minim.music.util.ArtworkPipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Full-screen 26-slide "Your 2026 Reprised" story player in Liquid Prism style.
 * - 4 Acts, 26-segment bar with act gaps, "01 / 26" counter, zero dead slides
 * - Alternating layout variants + staggered entrances + Ken Burns art + #1 shimmer
 * - Album-art Palette-driven calm Liquid Prism + per-act sweep & reveal burst transitions
 * - Immersive system-bar hiding + 9:16 / 1:1 / 4:5 share card export
 */
@SuppressLint("ViewConstructor")
class YearReprise2026Story(
    context: Context,
    private val data: YearReprise2026Data,
    private val artwork: ArtworkPipeline,
    private val artistPhotoUrl: String?,
    soundOn: Boolean?,
    private val tick: (View) -> Unit,
    private val onBars: (lightBars: Boolean) -> Unit,
    private val onShare: (Bitmap) -> Unit,
    private val onSave: (Bitmap) -> Unit,
    private val onSaveMixtape: () -> Unit,
    private val onSound: (Boolean) -> Unit,
    private val onDuck: (Boolean) -> Unit = {},
    private val onSlideChanged: (SlideKind) -> Unit = {},
    private val onClosed: () -> Unit
) : FrameLayout(context) {

    private enum class LayoutVariant { CENTERED_HERO, LEFT_ART, ART_DOMINANT, RANKED_LIST }

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).toInt()

    private val bold = LiquidPrismEmblem.font(context, R.font.poppins_bold, Typeface.DEFAULT_BOLD)
    private val semi = LiquidPrismEmblem.font(context, R.font.poppins_semibold, Typeface.DEFAULT_BOLD)
    private val regular = LiquidPrismEmblem.font(context, R.font.poppins_regular, Typeface.DEFAULT)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val slides = YearReprise2026Slides.plan(data)
    private var index = 0
    private var progress = 0f
    private var slideAnim: ValueAnimator? = null
    private var kenBurnsAnim: ValueAnimator? = null
    private var muted = soundOn == false
    private var paused = false
    private var selectedCardSize = CardSize.STORY_9_16

    private val prism = LiquidPrismView(context)
    private val barRow = LinearLayout(context)
    private val barFills = ArrayList<View>()
    private val cornerMark = object : View(context) {
        override fun onDraw(canvas: Canvas) {
            LiquidPrismEmblem.drawCompactMark(canvas, 0f, height * 0.72f, density * 0.72f, bold, regular)
        }
    }
    private val counterView = TextView(context)
    private val actView = TextView(context)
    private val stage = FrameLayout(context)
    private val soundBtn = ImageView(context)
    private val closeBtn = ImageView(context)

    private var topInset = 0
    private var bottomInset = 0
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var draggingDown = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    init {
        isClickable = true
        isFocusable = true
        addView(prism, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(stage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // 26-segment progress bar with slightly larger gap between acts
        barRow.orientation = LinearLayout.HORIZONTAL
        barRow.gravity = Gravity.CENTER_VERTICAL
        for (i in slides.indices) {
            val track = FrameLayout(context).apply {
                background = GradientDrawable().apply {
                    cornerRadius = 999f
                    setColor(0x33FFFFFF)
                }
            }
            val fill = View(context).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(0xFF8B5CF6.toInt(), 0xFF22D3EE.toInt(), 0xFFFF5E7E.toInt())
                ).apply { cornerRadius = 999f }
                pivotX = 0f
                scaleX = 0f
            }
            track.addView(fill, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            barFills.add(fill)
            val actBreak = i > 0 && slides[i].act != slides[i - 1].act
            barRow.addView(track, LinearLayout.LayoutParams(0, dp(3f), 1f).apply {
                if (i > 0) marginStart = dp(if (actBreak) 6f else 2f)
            })
        }
        addView(barRow, LayoutParams(LayoutParams.MATCH_PARENT, dp(10f)).apply {
            gravity = Gravity.TOP
            marginStart = dp(16f)
            marginEnd = dp(16f)
        })

        addView(cornerMark, LayoutParams(dp(140f), dp(26f)).apply {
            gravity = Gravity.TOP or Gravity.START
            marginStart = dp(18f)
        })

        actView.apply {
            typeface = semi
            textSize = 10f
            letterSpacing = 0.16f
            setTextColor(0x99FFFFFF.toInt())
        }
        addView(actView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.START
            marginStart = dp(18f)
        })

        counterView.apply {
            typeface = semi
            textSize = 11f
            fontFeatureSettings = "tnum"
            setTextColor(0xAAFFFFFF.toInt())
        }
        addView(counterView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            marginEnd = dp(22f)
        })

        closeBtn.apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(0xFFFFFFFF.toInt())
            setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
            setOnClickListener { close() }
        }
        addView(closeBtn, LayoutParams(dp(40f), dp(40f)).apply {
            gravity = Gravity.TOP or Gravity.END
            marginEnd = dp(14f)
        })

        if (soundOn != null) {
            soundBtn.apply {
                setImageResource(if (muted) R.drawable.ic_sound_off else R.drawable.ic_sound_on)
                setColorFilter(0xFFFFFFFF.toInt())
                setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
                setOnClickListener {
                    muted = !muted
                    setImageResource(if (muted) R.drawable.ic_sound_off else R.drawable.ic_sound_on)
                    onSound(!muted)
                }
            }
            addView(soundBtn, LayoutParams(dp(40f), dp(40f)).apply {
                gravity = Gravity.TOP or Gravity.END
                marginEnd = dp(58f)
            })
        }

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topInset = sys.top
            bottomInset = sys.bottom
            (barRow.layoutParams as LayoutParams).topMargin = topInset + dp(12f)
            (cornerMark.layoutParams as LayoutParams).topMargin = topInset + dp(28f)
            (actView.layoutParams as LayoutParams).topMargin = topInset + dp(56f)
            (closeBtn.layoutParams as LayoutParams).topMargin = topInset + dp(26f)
            (soundBtn.layoutParams as? LayoutParams)?.topMargin = topInset + dp(26f)
            (counterView.layoutParams as LayoutParams).bottomMargin = bottomInset + dp(16f)
            barRow.requestLayout()
            insets
        }

        setImmersive(true)
        onBars(false)
        showSlide(0, transition = false)
    }

    override fun onDetachedFromWindow() {
        slideAnim?.cancel()
        kenBurnsAnim?.cancel()
        prism.stopMotion()
        scope.cancel()
        super.onDetachedFromWindow()
    }

    fun close() {
        slideAnim?.cancel()
        kenBurnsAnim?.cancel()
        prism.stopMotion()
        setImmersive(false)
        onClosed()
    }

    private fun setImmersive(hide: Boolean) {
        val act = context as? Activity ?: return
        val window = act.window ?: return
        val controller = WindowCompat.getInsetsController(window, this)
        if (hide) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun fallbackMoodFor(k: SlideKind): LiquidPrismView.Mood = when (k.act) {
        YearReprise2026Slides.Act.THE_START -> LiquidPrismView.Mood.AWAKENING
        YearReprise2026Slides.Act.SHAPE_OF_YEAR -> LiquidPrismView.Mood.FLOW
        YearReprise2026Slides.Act.THE_COUNTDOWN -> LiquidPrismView.Mood.HEAT
        YearReprise2026Slides.Act.WHO_YOU_ARE -> LiquidPrismView.Mood.FINALE
    }

    private fun variantFor(idx: Int, kind: SlideKind): LayoutVariant = when (kind) {
        SlideKind.TOP_5_SONGS, SlideKind.TOP_5_ARTISTS, SlideKind.SONGS_5_4, SlideKind.SONGS_3_2 -> LayoutVariant.RANKED_LIST
        SlideKind.TOP_SONG_REVEAL, SlideKind.TOP_ARTIST_REVEAL, SlideKind.FIRST_NOTE -> LayoutVariant.ART_DOMINANT
        else -> if (idx % 2 == 0) LayoutVariant.CENTERED_HERO else LayoutVariant.LEFT_ART
    }

    private fun showSlide(idx: Int, transition: Boolean = true) {
        if (idx < 0) return
        if (idx >= slides.size) {
            close()
            return
        }
        index = idx
        val kind = slides[idx]
        onSlideChanged(kind)
        counterView.text = String.format("%02d / %02d", idx + 1, slides.size)
        actView.text = kind.act.title.uppercase()

        for (i in barFills.indices) {
            barFills[i].scaleX = if (i < idx) 1f else 0f
        }

        // Calm background palette from slide art (fallback to Mood)
        val artUrl = when (kind) {
            SlideKind.FIRST_NOTE -> data.firstSong?.thumbnailUrl
            SlideKind.TOP_ARTIST_REVEAL, SlideKind.TOP_5_ARTISTS -> artistPhotoUrl ?: data.topSongs.firstOrNull()?.thumbnailUrl
            else -> data.topSongs.firstOrNull()?.thumbnailUrl
        }
        val fallbackMood = fallbackMoodFor(kind)
        prism.setMood(fallbackMood, intensityScale = 0.45f)
        if (!artUrl.isNullOrBlank()) {
            scope.launch {
                val bmp = runCatching { artwork.loadBitmap(artUrl, 160) }.getOrNull()
                if (index == idx && bmp != null) {
                    prism.setColors(LiquidPrismPalette.fromBitmap(bmp, fallbackMood), intensityScale = 0.48f)
                }
            }
        }

        kenBurnsAnim?.cancel()
        if (transition && kind.isReveal) {
            stage.removeAllViews()
            onDuck(true)
            prism.triggerRevealBurst {
                if (index != idx) return@triggerRevealBurst
                onDuck(false)
                revealHaptic()
                renderSlideContent(kind, idx)
                startProgress(kind.durationMs)
            }
        } else {
            if (transition) prism.triggerSweep(kind.act.ordinal)
            renderSlideContent(kind, idx)
            startProgress(kind.durationMs)
        }
    }

    private fun revealHaptic() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        performHapticFeedback(code)
    }

    private fun renderSlideContent(kind: SlideKind, idx: Int) {
        stage.removeAllViews()
        val slideView = buildSlideView(kind, idx, variantFor(idx, kind))
        stage.addView(slideView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun startProgress(durationMs: Long) {
        slideAnim?.cancel()
        progress = 0f
        slideAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            addUpdateListener {
                progress = it.animatedValue as Float
                barFills.getOrNull(index)?.scaleX = progress
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: android.animation.Animator) { cancelled = true }
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (!cancelled && !paused) showSlide(index + 1)
                }
            })
            start()
        }
    }

    private fun buildSlideView(kind: SlideKind, idx: Int, variant: LayoutVariant): View {
        val centered = variant == LayoutVariant.CENTERED_HERO
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (centered) Gravity.CENTER else Gravity.CENTER_VERTICAL
            setPadding(dp(26f), topInset + dp(86f), dp(26f), bottomInset + dp(44f))
        }

        val animate = ValueAnimator.areAnimatorsEnabled()

        fun stagger(v: View, step: Int, slideUp: Boolean = false) {
            if (!animate) return
            v.alpha = 0f
            if (slideUp) v.translationY = dp(18f).toFloat()
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(step * 150L)
                .setDuration(320L)
                .setInterpolator(DecelerateInterpolator(1.8f))
                .start()
        }

        fun kicker(label: String) = TextView(context).apply {
            text = label
            typeface = semi
            textSize = 11f
            letterSpacing = 0.16f
            gravity = if (centered) Gravity.CENTER_HORIZONTAL else Gravity.START
            setTextColor(0xB8FFFFFF.toInt())
        }

        fun headline(text: String, size: Float = 28f) = TextView(context).apply {
            this.text = text
            typeface = bold
            textSize = size
            gravity = if (centered) Gravity.CENTER_HORIZONTAL else Gravity.START
            setTextColor(0xFFFFFFFF.toInt())
            setLineSpacing(0f, 1.08f)
        }

        fun quip(text: String) = TextView(context).apply {
            this.text = text
            typeface = regular
            textSize = 15f
            gravity = if (centered) Gravity.CENTER_HORIZONTAL else Gravity.START
            setTextColor(0xCCFFFFFF.toInt())
            setLineSpacing(0f, 1.22f)
        }

        fun bigNumber(target: Int, suffix: String = ""): TextView {
            val tv = TextView(context).apply {
                typeface = bold
                textSize = 58f
                gravity = if (centered) Gravity.CENTER_HORIZONTAL else Gravity.START
                setTextColor(0xFFFFFFFF.toInt())
                fontFeatureSettings = "tnum"
            }
            if (target > 0 && animate) {
                ValueAnimator.ofInt(0, target).apply {
                    startDelay = 150L
                    duration = 850L
                    interpolator = DecelerateInterpolator(2f)
                    addUpdateListener { tv.text = "${it.animatedValue}$suffix" }
                    start()
                }
            } else {
                tv.text = "$target$suffix"
            }
            return tv
        }

        fun kenBurnsArt(img: ImageView) {
            if (!animate) return
            kenBurnsAnim?.cancel()
            kenBurnsAnim = ValueAnimator.ofFloat(1f, 1.08f).apply {
                duration = 7_500L
                interpolator = LinearInterpolator()
                addUpdateListener {
                    val s = it.animatedValue as Float
                    img.scaleX = s
                    img.scaleY = s
                    img.translationX = (s - 1f) * dp(45f)
                }
                start()
            }
        }

        fun glassCard(content: LinearLayout.() -> Unit): LinearLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(22f).toFloat()
                setColor(0x440B0A14)
                setStroke(dp(1f).coerceAtLeast(1), 0x44FFFFFF)
            }
            setPadding(dp(18f), dp(18f), dp(18f), dp(18f))
            content()
        }

        fun addSpace(dpVal: Float) {
            root.addView(View(context), LinearLayout.LayoutParams(1, dp(dpVal)))
        }

        var topLabel: View? = null
        var heroView: View? = null
        var bottomQuip: View? = null

        when (kind) {
            SlideKind.EMBLEM_INTRO -> {
                var beam = if (animate) 0f else 1f
                val emblem = object : View(context) {
                    override fun onDraw(canvas: Canvas) {
                        LiquidPrismEmblem.drawHero(canvas, width / 2f, height / 2f, density * 1.15f, bold, regular, beamProgress = beam)
                    }
                }
                if (animate) {
                    ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 1_750L
                        interpolator = DecelerateInterpolator(1.3f)
                        addUpdateListener {
                            beam = it.animatedValue as Float
                            emblem.invalidate()
                        }
                        start()
                    }
                }
                root.addView(emblem, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(220f)))
                heroView = emblem
                bottomQuip = quip("Worked out on your phone. Let's see what you actually did.")
                root.addView(bottomQuip)
            }

            SlideKind.FIRST_NOTE -> {
                topLabel = kicker("FIRST NOTE OF 2026")
                root.addView(topLabel)
                addSpace(10f)
                val first = data.firstSong
                if (first != null) {
                    heroView = glassCard {
                        val img = ImageView(context).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            background = GradientDrawable().apply { cornerRadius = dp(14f).toFloat(); setColor(0x22FFFFFF) }
                            clipToOutline = true
                        }
                        addView(img, LinearLayout.LayoutParams(dp(168f), dp(168f)))
                        scope.launch {
                            runCatching { artwork.loadBitmap(first.thumbnailUrl, 360) }.getOrNull()?.let {
                                img.setImageBitmap(it)
                                kenBurnsArt(img)
                            }
                        }
                        addView(View(context), LinearLayout.LayoutParams(1, dp(14f)))
                        addView(headline(first.title, 22f))
                        addView(quip(first.artist))
                    }
                    root.addView(heroView)
                    addSpace(12f)
                    bottomQuip = quip("Way back when you swore you'd listen to new music this year.")
                } else {
                    heroView = headline("Quiet start.", 36f)
                    root.addView(heroView)
                    addSpace(10f)
                    bottomQuip = quip("No 2026 plays logged yet — fresh slate.")
                }
                root.addView(bottomQuip)
            }

            SlideKind.TOTAL_MINUTES -> {
                topLabel = kicker("TIME WITH MINIM")
                root.addView(topLabel)
                addSpace(10f)
                heroView = bigNumber(data.totalMinutes.toInt(), "m")
                root.addView(heroView)
                addSpace(10f)
                val line = if (data.totalMinutes > 0) "${TimeFormat.reprise(data.totalMs)} in your ears. Productive? Debatable." else "Zero minutes. Did you even open the app?"
                bottomQuip = quip(line)
                root.addView(bottomQuip)
            }

            SlideKind.PLAYS_AND_TRACKS -> {
                topLabel = kicker("THE NUMBERS")
                root.addView(topLabel)
                addSpace(10f)
                heroView = bigNumber(data.totalPlays)
                root.addView(heroView)
                addSpace(8f)
                val repeatNote = data.repeatOnePeak?.let { (c, _) ->
                    "\nRepeat-one record: ${c.title} (${c.count}x in one day)."
                }.orEmpty()
                bottomQuip = quip("plays across ${data.uniqueSongs} unique songs.$repeatNote")
                root.addView(bottomQuip)
            }

            SlideKind.LISTENING_CLOCK -> {
                topLabel = kicker("PEAK HOUR")
                root.addView(topLabel)
                addSpace(10f)
                heroView = headline(StatsFormat.hour(data.peakHour), 48f)
                root.addView(heroView)
                addSpace(10f)
                val line = if (data.peakHour in 0..4 || data.peakHour >= 23) "3am you has questionable taste. Respect." else RecapSlides.peakLine(data.peakHour)
                bottomQuip = quip(line)
                root.addView(bottomQuip)
            }

            SlideKind.LOUDEST_DAY -> {
                topLabel = kicker("LOUDEST DAY")
                root.addView(topLabel)
                addSpace(10f)
                heroView = headline(YearReprise2026Slides.dayLabel(data.loudestDay), 40f)
                root.addView(heroView)
                addSpace(10f)
                val line = if (data.loudestDay != null) "${TimeFormat.reprise(data.loudestDayMs)} on ${YearReprise2026Slides.dayLabel(data.loudestDay)}s. Main character energy." else "Every day was equally chill."
                bottomQuip = quip(line)
                root.addView(bottomQuip)
            }

            SlideKind.PEAK_MONTH -> {
                topLabel = kicker("LOUDEST MONTH")
                root.addView(topLabel)
                addSpace(10f)
                heroView = headline(YearReprise2026Slides.monthLabel(data.peakMonth), 42f)
                root.addView(heroView)
                addSpace(10f)
                bottomQuip = quip(if (data.peakMonth != null) "${TimeFormat.reprise(data.peakMonthMs)}. Whatever happened that month, you survived it." else "Waiting for your breakout month.")
                root.addView(bottomQuip)
            }

            SlideKind.QUIETEST_MONTH -> {
                topLabel = kicker("CALMEST CHAPTER")
                root.addView(topLabel)
                addSpace(10f)
                heroView = headline(if (data.quietestMonth != null) YearReprise2026Slides.monthLabel(data.quietestMonth) else "Touch grass", 38f)
                root.addView(heroView)
                addSpace(10f)
                bottomQuip = quip(if (data.quietestMonth != null) "Only ${TimeFormat.reprise(data.quietestMonthMs)}. Must've been busy." else "No quiet months — you never stopped.")
                root.addView(bottomQuip)
            }

            SlideKind.LONGEST_STREAK -> {
                topLabel = kicker("STREAK")
                root.addView(topLabel)
                addSpace(10f)
                if (data.longestStreakDays > 0) {
                    heroView = bigNumber(data.longestStreakDays, "d")
                    root.addView(heroView)
                    addSpace(10f)
                    bottomQuip = quip("${data.longestStreakDays} days straight without missing a beat.")
                } else {
                    heroView = headline("0 days", 46f)
                    root.addView(heroView)
                    addSpace(10f)
                    bottomQuip = quip("No streaks this year. Commitment issues?")
                }
                root.addView(bottomQuip)
            }

            SlideKind.FERMATA_DRIFT -> {
                topLabel = kicker("MINIM FERMATA")
                root.addView(topLabel)
                addSpace(10f)
                if (data.fermataPicksCount > 0) {
                    heroView = bigNumber(data.fermataPicksCount)
                    root.addView(heroView)
                    addSpace(10f)
                    bottomQuip = quip("songs picked by Drift (${data.driftSharePct}% of your plays). Zero skips needed.")
                } else {
                    heroView = headline("Control freak", 36f)
                    root.addView(heroView)
                    addSpace(10f)
                    bottomQuip = quip("0 Drift picks — you trusted nobody with the aux except yourself.")
                }
                root.addView(bottomQuip)
            }

            SlideKind.FINISH_RATE -> {
                topLabel = kicker("PATIENCE")
                root.addView(topLabel)
                addSpace(10f)
                heroView = bigNumber(data.finishRatePct, "%")
                root.addView(heroView)
                addSpace(10f)
                val skippedNote = data.skippedButKept?.let {
                    "\nSkipped ${it.title} ${it.count}x, came back anyway."
                }.orEmpty()
                bottomQuip = quip("finish rate.$skippedNote")
                root.addView(bottomQuip)
            }

            SlideKind.HEARTS_GIVEN -> {
                topLabel = kicker("HEARTS GIVEN")
                root.addView(topLabel)
                addSpace(10f)
                heroView = bigNumber(data.likedSongsCount)
                root.addView(heroView)
                addSpace(10f)
                bottomQuip = quip(if (data.likedSongsCount > 0) "songs officially promoted to Liked." else "Playing hard to get with the heart button?")
                root.addView(bottomQuip)
            }

            SlideKind.LYRICS_MOMENTS -> {
                topLabel = kicker("SINGING ALONG")
                root.addView(topLabel)
                addSpace(10f)
                heroView = bigNumber(data.lyricsViewsEstimate)
                root.addView(heroView)
                addSpace(10f)
                bottomQuip = quip("lyric sessions. Yes, the shower counts as a stage.")
                root.addView(bottomQuip)
            }

            SlideKind.LYRIC_STUCK -> {
                topLabel = kicker("THE LYRIC THAT STUCK")
                root.addView(topLabel)
                addSpace(12f)
                heroView = glassCard {
                    addView(headline(if (!data.lyricQuote.isNullOrBlank()) "“${data.lyricQuote}”" else "“La la la (you hummed the rest)”", 23f))
                    data.topSongs.firstOrNull()?.let {
                        addView(View(context), LinearLayout.LayoutParams(1, dp(10f)))
                        addView(quip("${it.title} — ${it.artist}"))
                    }
                }
                root.addView(heroView)
                addSpace(10f)
                bottomQuip = quip("Rent-free in your head all 2026.")
                root.addView(bottomQuip)
            }

            SlideKind.SONGS_5_4 -> {
                topLabel = kicker("THE COUNTDOWN BEGINS")
                root.addView(topLabel)
                addSpace(12f)
                val list = data.topSongs.drop(3).take(2)
                if (list.isNotEmpty()) {
                    list.forEachIndexed { i, s ->
                        val row = songRankCard(5 - i, s.title, "${s.artist} · ${s.plays} plays", shimmer = false)
                        stagger(row, i + 1, slideUp = true)
                        root.addView(row)
                        addSpace(10f)
                    }
                } else {
                    heroView = headline("#5 & #4 still blank", 26f)
                    root.addView(heroView)
                }
                bottomQuip = quip("Warm-up acts before the real obsession.")
                root.addView(bottomQuip)
            }

            SlideKind.SONGS_3_2 -> {
                topLabel = kicker("GETTING CLOSER")
                root.addView(topLabel)
                addSpace(12f)
                val list = data.topSongs.drop(1).take(2).reversed()
                if (list.isNotEmpty()) {
                    list.forEachIndexed { i, s ->
                        val row = songRankCard(3 - i, s.title, "${s.artist} · ${s.plays} plays", shimmer = false)
                        stagger(row, i + 1, slideUp = true)
                        root.addView(row)
                        addSpace(10f)
                    }
                } else {
                    heroView = headline("Runner-up slots open", 26f)
                    root.addView(heroView)
                }
                bottomQuip = quip("So close to the crown.")
                root.addView(bottomQuip)
            }

            SlideKind.TOP_SONG_TEASER -> {
                topLabel = kicker("HOLD ON")
                root.addView(topLabel)
                addSpace(12f)
                heroView = headline("One song lived on your repeat button.", 32f)
                root.addView(heroView)
                addSpace(12f)
                bottomQuip = quip("Brace yourself...")
                root.addView(bottomQuip)
            }

            SlideKind.TOP_SONG_REVEAL -> {
                topLabel = kicker("YOUR #1 SONG OF 2026")
                root.addView(topLabel)
                addSpace(12f)
                val top = data.topSongs.firstOrNull()
                if (top != null) {
                    val img = ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = GradientDrawable().apply { cornerRadius = dp(20f).toFloat(); setColor(0x22FFFFFF) }
                        clipToOutline = true
                    }
                    root.addView(img, LinearLayout.LayoutParams(dp(206f), dp(206f)))
                    scope.launch {
                        val url = StoryArt.coverCandidates(top.thumbnailUrl, top.trackId, MusicArt::big).firstOrNull()
                        url?.let { runCatching { artwork.loadBitmap(it, 480) }.getOrNull() }?.let {
                            img.setImageBitmap(it)
                            kenBurnsArt(img)
                        }
                    }
                    addSpace(14f)
                    heroView = headline(top.title, 28f)
                    root.addView(heroView)
                    addSpace(6f)
                    bottomQuip = quip("You played this ${top.plays} times. Are you okay?")
                } else {
                    heroView = headline("No #1 yet", 32f)
                    root.addView(heroView)
                    addSpace(8f)
                    bottomQuip = quip("Press play on something and claim the crown.")
                }
                root.addView(bottomQuip)
            }

            SlideKind.TOP_5_SONGS -> {
                topLabel = kicker("TOP 5 SONGS · 2026")
                root.addView(topLabel)
                addSpace(12f)
                if (data.topSongs.isNotEmpty()) {
                    data.topSongs.take(5).forEachIndexed { i, s ->
                        val row = songRankCard(i + 1, s.title, "${s.artist} · ${s.plays} plays", shimmer = i == 0)
                        stagger(row, i + 1, slideUp = true)
                        root.addView(row)
                        addSpace(8f)
                    }
                } else {
                    root.addView(quip("Play a few tracks and your top 5 will land here."))
                }
            }

            SlideKind.ARTISTS_EXPLORED -> {
                topLabel = kicker("VOICES EXPLORED")
                root.addView(topLabel)
                addSpace(10f)
                heroView = bigNumber(data.uniqueArtists)
                root.addView(heroView)
                addSpace(10f)
                val obs = data.oneWeekObsession?.let { "\nRandom obsession: ${it.title} (${it.plays} plays)." }.orEmpty()
                bottomQuip = quip("different artists kept you company.$obs")
                root.addView(bottomQuip)
            }

            SlideKind.TOP_ARTIST_TEASER -> {
                topLabel = kicker("ONE VOICE STOOD OUT")
                root.addView(topLabel)
                addSpace(12f)
                heroView = headline("Someone basically paid rent in your headphones.", 30f)
                root.addView(heroView)
                addSpace(10f)
                bottomQuip = quip("${data.topArtistStreakDays} different days together.")
                root.addView(bottomQuip)
            }

            SlideKind.TOP_ARTIST_REVEAL -> {
                topLabel = kicker("YOUR #1 ARTIST OF 2026")
                root.addView(topLabel)
                addSpace(12f)
                val topA = data.topArtists.firstOrNull()
                if (topA != null) {
                    val img = ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x22FFFFFF) }
                        clipToOutline = true
                    }
                    root.addView(img, LinearLayout.LayoutParams(dp(184f), dp(184f)))
                    artistPhotoUrl?.let { url ->
                        scope.launch {
                            runCatching { artwork.loadBitmap(url, 360) }.getOrNull()?.let {
                                img.setImageBitmap(it)
                                kenBurnsArt(img)
                            }
                        }
                    }
                    addSpace(14f)
                    heroView = headline(topA.name, 32f)
                    root.addView(heroView)
                    addSpace(6f)
                    bottomQuip = quip("${topA.plays} plays across ${data.topArtistStreakDays} days. Loyal.")
                } else {
                    heroView = headline("Mystery Artist", 32f)
                    root.addView(heroView)
                    addSpace(8f)
                    bottomQuip = quip("Play more to crown your #1 artist.")
                }
                root.addView(bottomQuip)
            }

            SlideKind.TOP_5_ARTISTS -> {
                topLabel = kicker("TOP 5 ARTISTS · 2026")
                root.addView(topLabel)
                addSpace(12f)
                if (data.topArtists.isNotEmpty()) {
                    data.topArtists.take(5).forEachIndexed { i, a ->
                        val row = songRankCard(i + 1, a.name, "${a.plays} plays", shimmer = i == 0)
                        stagger(row, i + 1, slideUp = true)
                        root.addView(row)
                        addSpace(8f)
                    }
                } else {
                    root.addView(quip("No top artists ranked yet."))
                }
            }

            SlideKind.SONIC_IDENTITY -> {
                topLabel = kicker("WHO YOU ARE")
                root.addView(topLabel)
                addSpace(12f)
                heroView = glassCard {
                    addView(headline(data.sonicTitle, 32f))
                    addView(View(context), LinearLayout.LayoutParams(1, dp(10f)))
                    addView(quip(data.sonicSubtitle))
                }
                root.addView(heroView)
            }

            SlideKind.MIXTAPE_SAVE -> {
                topLabel = kicker("YOUR 2026 MIXTAPE")
                root.addView(topLabel)
                addSpace(10f)
                heroView = headline("Keep 2026 in one Tape", 28f)
                root.addView(heroView)
                addSpace(10f)
                bottomQuip = quip("Save your top tracks of 2026 straight into Library.")
                root.addView(bottomQuip)
                addSpace(18f)
                val saveBtn = TextView(context).apply {
                    text = "Save 2026 Mixtape"
                    typeface = semi
                    textSize = 14f
                    setTextColor(0xFF0B0A12.toInt())
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply { cornerRadius = 999f; setColor(0xFFFFFFFF.toInt()) }
                    setPadding(dp(22f), dp(12f), dp(22f), dp(12f))
                    setOnClickListener {
                        tick(this)
                        onSaveMixtape()
                        text = "Saved to Tapes ✓"
                        isEnabled = false
                    }
                }
                root.addView(saveBtn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            }

            SlideKind.SUMMARY_POSTER -> {
                topLabel = kicker("26 / 26 · YEAR IN ONE CARD")
                root.addView(topLabel)
                addSpace(10f)
                heroView = glassCard {
                    addView(headline("${data.totalMinutes} minutes · ${data.uniqueArtists} artists", 22f))
                    addView(View(context), LinearLayout.LayoutParams(1, dp(8f)))
                    addView(kicker("TOP TRACK · ${data.topSongs.firstOrNull()?.title ?: "—"}"))
                    addView(View(context), LinearLayout.LayoutParams(1, dp(4f)))
                    addView(kicker("TOP ARTIST · ${data.topArtists.firstOrNull()?.name ?: "—"}"))
                    addView(View(context), LinearLayout.LayoutParams(1, dp(4f)))
                    addView(kicker("IDENTITY · ${data.sonicTitle.uppercase()}"))
                }
                root.addView(heroView)
                addSpace(12f)
                bottomQuip = quip("Worked out on your phone. Nobody else has seen this.")
                root.addView(bottomQuip)
                addSpace(12f)
                val mixBtn = TextView(context).apply {
                    text = "Save 2026 Mixtape"
                    typeface = semi
                    textSize = 13f
                    setTextColor(0xFFFFFFFF.toInt())
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        cornerRadius = 999f
                        setColor(0x22FFFFFF)
                        setStroke(dp(1f).coerceAtLeast(1), 0x66FFFFFF)
                    }
                    setPadding(dp(18f), dp(9f), dp(18f), dp(9f))
                    setOnClickListener {
                        tick(this)
                        onSaveMixtape()
                        text = "Saved ✓"
                        isEnabled = false
                    }
                }
                root.addView(mixBtn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            }
        }

        topLabel?.let { stagger(it, 0) }
        heroView?.let { stagger(it, 1) }
        bottomQuip?.let { stagger(it, 2, slideUp = true) }

        if (kind.shareable) {
            addSpace(16f)
            val sizeRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = if (centered) Gravity.CENTER_HORIZONTAL else Gravity.START
            }
            val sizeChips = ArrayList<TextView>()
            for (sz in CardSize.values()) {
                val chip = TextView(context).apply {
                    text = sz.label
                    typeface = semi
                    textSize = 11f
                    setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
                    setOnClickListener {
                        tick(this)
                        selectedCardSize = sz
                        sizeChips.forEachIndexed { idxChip, tv ->
                            val active = CardSize.values()[idxChip] == sz
                            tv.setTextColor(if (active) 0xFF0B0A12.toInt() else 0xCCFFFFFF.toInt())
                            tv.background = GradientDrawable().apply {
                                cornerRadius = 999f
                                setColor(if (active) 0xFFFFFFFF.toInt() else 0x22FFFFFF)
                            }
                        }
                    }
                }
                val active = sz == selectedCardSize
                chip.setTextColor(if (active) 0xFF0B0A12.toInt() else 0xCCFFFFFF.toInt())
                chip.background = GradientDrawable().apply {
                    cornerRadius = 999f
                    setColor(if (active) 0xFFFFFFFF.toInt() else 0x22FFFFFF)
                }
                sizeChips.add(chip)
                sizeRow.addView(chip, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6f)
                })
            }
            root.addView(sizeRow)
            addSpace(10f)

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = if (centered) Gravity.CENTER_HORIZONTAL else Gravity.START
            }
            fun pill(label: String, filled: Boolean, onTap: (TextView) -> Unit) = TextView(context).apply {
                text = label
                typeface = semi
                textSize = 13f
                setTextColor(if (filled) 0xFF0B0A12.toInt() else 0xFFFFFFFF.toInt())
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    cornerRadius = 999f
                    if (filled) setColor(0xFFFFFFFF.toInt())
                    else {
                        setColor(0x22FFFFFF)
                        setStroke(dp(1f).coerceAtLeast(1), 0x66FFFFFF)
                    }
                }
                setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
                setOnClickListener { onTap(this) }
            }
            val sharePill = pill("Share Card", true) {
                tick(it)
                scope.launch {
                    val bmp = YearReprise2026Card.build(context, artwork, data, kind, artistPhotoUrl, selectedCardSize)
                    onShare(bmp)
                }
            }
            val savePill = pill("Save", false) {
                tick(it)
                scope.launch {
                    val bmp = YearReprise2026Card.build(context, artwork, data, kind, artistPhotoUrl, selectedCardSize)
                    onSave(bmp)
                }
            }
            row.addView(sharePill)
            row.addView(savePill, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(10f)
            })
            root.addView(row)
        }

        return root
    }

    private fun songRankCard(rank: Int, title: String, subtitle: String, shimmer: Boolean): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(16f).toFloat()
            setColor(0x380B0A14)
            setStroke(dp(if (shimmer) 1.5f else 1f).coerceAtLeast(1), if (shimmer) 0xAA22D3EE.toInt() else 0x33FFFFFF)
        }
        setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
        val badge = TextView(context).apply {
            text = "0$rank"
            typeface = bold
            textSize = 14f
            setTextColor(0xFF0B0A12.toInt())
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF22D3EE.toInt(), 0xFFFF5E7E.toInt())
            ).apply { cornerRadius = dp(10f).toFloat() }
        }
        addView(badge, LinearLayout.LayoutParams(dp(34f), dp(34f)))
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), 0, 0, 0)
        }
        col.addView(TextView(context).apply {
            text = title
            typeface = semi
            textSize = 15f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(0xFFFFFFFF.toInt())
        })
        col.addView(TextView(context).apply {
            text = subtitle
            typeface = regular
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(0xB8FFFFFF.toInt())
        })
        addView(col, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            downX = ev.x
            downY = ev.y
            downAt = System.currentTimeMillis()
            draggingDown = false
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                downAt = System.currentTimeMillis()
                draggingDown = false
                paused = true
                slideAnim?.pause()
                prism.pauseMotion()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = ev.y - downY
                if (!draggingDown && dy > touchSlop && dy > abs(ev.x - downX)) {
                    draggingDown = true
                }
                if (draggingDown && dy > 0) {
                    translationY = dy * 0.65f
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                paused = false
                prism.startMotion()
                if (draggingDown) {
                    val dy = ev.y - downY
                    if (dy > dp(120f)) {
                        close()
                    } else {
                        animate().translationY(0f).setDuration(180L).start()
                        slideAnim?.resume()
                    }
                    return true
                }
                val held = System.currentTimeMillis() - downAt
                if (held < 260L && ev.actionMasked == MotionEvent.ACTION_UP) {
                    tick(this)
                    if (ev.x < width * 0.32f) showSlide((index - 1).coerceAtLeast(0))
                    else showSlide(index + 1)
                } else {
                    slideAnim?.resume()
                }
                return true
            }
        }
        return super.onTouchEvent(ev)
    }
}
