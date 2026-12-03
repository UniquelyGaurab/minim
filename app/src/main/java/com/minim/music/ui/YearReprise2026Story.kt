package com.minim.music.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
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
import kotlin.math.abs

/**
 * Preloaded bitmaps and palettes gathered during the "Gathering your year…" loading screen
 * so all 26 slides animate smoothly with zero image pop-in or main-thread lag.
 */
class YearReprise2026Prep(
    val primaryPal: Pal,
    val firstSongPal: Pal,
    val artistPal: Pal,
    val covers: Map<String, Bitmap>,
    val artistPhoto: Bitmap?
)

/**
 * Full-screen 26-slide "Your 2026 Reprised" story player built in Minim's native Reprise style
 * (solid cover-extracted Pal + RecapInk looks, centered Poppins editorial layouts, consistent
 * entrance/exit animation patterns, Top 10 Songs with cover art revealed 1/sec from #10 to #1,
 * and 9:16 Minim-branded share cards).
 */
@SuppressLint("ViewConstructor")
class YearReprise2026Story(
    context: Context,
    private val data: YearReprise2026Data,
    private val prep: YearReprise2026Prep,
    soundOn: Boolean?,
    private val tick: (View) -> Unit,
    private val onBars: (lightBars: Boolean) -> Unit,
    private val onShare: (Bitmap) -> Unit,
    private val onSave: (Bitmap) -> Unit,
    private val onSaveMixtape: () -> Unit,
    private val onSound: (Boolean) -> Unit,
    private val onHoldPause: (Boolean) -> Unit = {},
    private val onDuck: (Boolean) -> Unit = {},
    private val onSlideChanged: (SlideKind) -> Unit = {},
    private val onClosed: () -> Unit
) : FrameLayout(context) {

    private class Look(val bg: Int, fgRaw: Int, mutedRaw: Int) {
        val fg: Int = RecapInk.text(bg, fgRaw)
        val tone: Int = RecapInk.tone(bg, fg)
        val muted: Int = RecapInk.readableOn(listOf(bg, tone), mutedRaw, fg)
        val soft: Int get() = ColorUtils.blendARGB(bg, fg, 0.10f)
    }

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).toInt()

    private val bold = font(R.font.poppins_bold, Typeface.DEFAULT_BOLD)
    private val semi = font(R.font.poppins_semibold, Typeface.DEFAULT_BOLD)
    private val regular = font(R.font.poppins_regular, Typeface.DEFAULT)

    private val slides = YearReprise2026Slides.plan(data)
    private val looks: List<Look> = slides.mapIndexed { i, kind ->
        val p = when (kind) {
            SlideKind.FIRST_NOTE -> prep.firstSongPal
            SlideKind.TOP_ARTIST_TEASER, SlideKind.TOP_ARTIST_REVEAL, SlideKind.TOP_5_ARTISTS -> prep.artistPal
            else -> prep.primaryPal
        }
        when (i % 3) {
            0 -> Look(p.bg, p.fg, p.muted)
            1 -> Look(ColorUtils.blendARGB(p.bg, p.fg, 0.12f) or 0xFF000000.toInt(), p.fg, p.muted)
            else -> Look(p.fg, p.bg, ColorUtils.blendARGB(p.fg, p.bg, 0.6f))
        }
    }

    private var index = 0
    private var progress = 0f
    private var slideAnim: ValueAnimator? = null
    private val activeAnims = ArrayList<ValueAnimator>()
    private var muted = soundOn == false
    private var paused = false
    private var closing = false

    private val barRow = LinearLayout(context)
    private val barTracks = ArrayList<View>()
    private val barFills = ArrayList<View>()
    private val headerLabel = TextView(context)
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
        addView(stage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // 26-segment progress bar matching RecapStory, with a slightly bigger gap between acts
        barRow.orientation = LinearLayout.HORIZONTAL
        barRow.gravity = Gravity.CENTER_VERTICAL
        for (i in slides.indices) {
            val track = FrameLayout(context)
            val fill = View(context).apply {
                pivotX = 0f
                scaleX = 0f
            }
            track.addView(fill, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            barTracks.add(track)
            barFills.add(fill)
            val actBreak = i > 0 && slides[i].act != slides[i - 1].act
            barRow.addView(track, LinearLayout.LayoutParams(0, dp(2.8f), 1f).apply {
                if (i > 0) marginStart = dp(if (actBreak) 6f else 2f)
            })
        }
        addView(barRow, LayoutParams(LayoutParams.MATCH_PARENT, dp(10f)).apply {
            gravity = Gravity.TOP
            marginStart = dp(16f)
            marginEnd = dp(16f)
        })

        headerLabel.apply {
            text = "2026"
            typeface = semi
            textSize = 12f
            gravity = Gravity.CENTER
        }
        addView(headerLabel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        })

        closeBtn.apply {
            setImageResource(R.drawable.ic_close)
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
                setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
                setOnClickListener {
                    muted = !muted
                    setImageResource(if (muted) R.drawable.ic_sound_off else R.drawable.ic_sound_on)
                    onSound(!muted)
                }
            }
            addView(soundBtn, LayoutParams(dp(40f), dp(40f)).apply {
                gravity = Gravity.TOP or Gravity.END
                marginEnd = dp(56f)
            })
        }

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topInset = sys.top
            bottomInset = sys.bottom
            (barRow.layoutParams as LayoutParams).topMargin = topInset + dp(12f)
            (headerLabel.layoutParams as LayoutParams).topMargin = topInset + dp(30f)
            (closeBtn.layoutParams as LayoutParams).topMargin = topInset + dp(22f)
            (soundBtn.layoutParams as? LayoutParams)?.topMargin = topInset + dp(22f)
            barRow.requestLayout()
            insets
        }

        setImmersive(true)
        showSlide(0, forward = true, animateTransition = false)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
        if (ValueAnimator.areAnimatorsEnabled()) {
            translationY = dp(48f).toFloat()
            alpha = 0f
            animate().translationY(0f).alpha(1f).setDuration(260L).setInterpolator(DecelerateInterpolator()).start()
        }
    }

    override fun onDetachedFromWindow() {
        cancelAnims()
        super.onDetachedFromWindow()
    }

    fun close() {
        if (closing) return
        closing = true
        cancelAnims()
        setImmersive(false)
        onClosed()
    }

    private fun cancelAnims() {
        slideAnim?.cancel()
        slideAnim = null
        activeAnims.forEach { it.cancel() }
        activeAnims.clear()
    }

    private fun trackAnim(a: ValueAnimator): ValueAnimator {
        activeAnims.add(a)
        a.start()
        return a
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

    private fun paintChrome(look: Look) {
        setBackgroundColor(look.bg)
        headerLabel.setTextColor(look.muted)
        closeBtn.setColorFilter(look.muted)
        soundBtn.setColorFilter(look.muted)
        val trackCol = ColorUtils.setAlphaComponent(look.fg, 58)
        for (i in barTracks.indices) {
            barTracks[i].background = GradientDrawable().apply { cornerRadius = 999f; setColor(trackCol) }
            barFills[i].background = GradientDrawable().apply { cornerRadius = 999f; setColor(look.fg) }
        }
        onBars(ColorUtils.calculateLuminance(look.bg) > 0.5)
    }

    private fun showSlide(idx: Int, forward: Boolean, animateTransition: Boolean = true) {
        if (closing) return
        if (idx < 0) return
        if (idx >= slides.size) {
            close()
            return
        }
        cancelAnims()
        index = idx
        val kind = slides[idx]
        val look = looks[idx]
        paintChrome(look)
        onSlideChanged(kind)
        if (kind.isReveal) revealHaptic()

        for (i in barFills.indices) {
            barFills[i].scaleX = if (i < idx) 1f else 0f
        }

        val animate = animateTransition && ValueAnimator.areAnimatorsEnabled()
        val shift = if (forward) dp(18f).toFloat() else -dp(18f).toFloat()

        // Smooth exit animation for outgoing slide
        if (stage.childCount > 0) {
            val prev = stage.getChildAt(0)
            if (animate) {
                prev.animate()
                    .alpha(0f)
                    .translationX(-shift)
                    .setDuration(220L)
                    .setInterpolator(DecelerateInterpolator())
                    .withEndAction { stage.removeView(prev) }
                    .start()
            } else {
                stage.removeAllViews()
            }
        }

        val nextView = buildSlideView(kind, look)
        stage.addView(nextView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (animate) {
            nextView.alpha = 0f
            nextView.translationX = shift
            nextView.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(320L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }

        // Duck briefly on reveal slides for emphasis
        if (kind.isReveal) {
            onDuck(true)
            postDelayed({ if (!closing && index == idx) onDuck(false) }, 450L)
        } else {
            onDuck(false)
        }

        startProgress(kind)
    }

    private fun revealHaptic() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        performHapticFeedback(code)
    }

    private fun startProgress(kind: SlideKind) {
        val stayAtEnd = kind == SlideKind.SUMMARY_POSTER
        slideAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = kind.durationMs
            interpolator = LinearInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                barFills.getOrNull(index)?.scaleX = progress
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled && !paused && !stayAtEnd) showSlide(index + 1, forward = true)
                }
            })
            start()
        }
    }

    private fun buildSlideView(kind: SlideKind, look: Look): View {
        val animate = ValueAnimator.areAnimatorsEnabled()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26f), topInset + dp(68f), dp(26f), bottomInset + dp(34f))
        }

        fun kicker(label: String) = TextView(context).apply {
            text = label.uppercase()
            typeface = semi
            textSize = 11f
            letterSpacing = 0.16f
            gravity = Gravity.CENTER
            setTextColor(look.muted)
        }

        fun headline(text: String, size: Float = 28f) = TextView(context).apply {
            this.text = text
            typeface = bold
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(look.fg)
            setLineSpacing(0f, 1.08f)
        }

        fun quip(text: String) = TextView(context).apply {
            this.text = text
            typeface = regular
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(look.muted)
            setLineSpacing(0f, 1.22f)
        }

        fun highlightPill(text: String) = TextView(context).apply {
            this.text = text
            typeface = semi
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(look.fg)
            background = GradientDrawable().apply { cornerRadius = 999f; setColor(look.tone) }
            setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
        }

        // Pattern A: word-by-word fade (matching RecapStory + RecapMotion.wordAlpha)
        fun fadeWords(tv: TextView, fullText: String, color: Int, delayMs: Long = 140L, durationMs: Long = 760L) {
            if (!animate || fullText.isBlank()) {
                tv.text = fullText
                return
            }
            val starts = RecapMotion.wordStarts(fullText)
            tv.text = ""
            trackAnim(ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = delayMs
                duration = durationMs
                interpolator = LinearInterpolator()
                addUpdateListener { a ->
                    val f = a.animatedValue as Float
                    val sp = SpannableString(fullText)
                    for (i in starts.indices) {
                        val s = starts[i]
                        val e = if (i + 1 < starts.size) starts[i + 1] else fullText.length
                        val alpha = (RecapMotion.wordAlpha(f, i, starts.size) * 255).toInt().coerceIn(0, 255)
                        sp.setSpan(ForegroundColorSpan(ColorUtils.setAlphaComponent(color, alpha)), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    tv.text = sp
                }
            })
        }

        // Pattern B: count-up number
        fun countUpNumber(target: Int, suffix: String = "", size: Float = 56f): TextView {
            val tv = TextView(context).apply {
                typeface = bold
                textSize = size
                gravity = Gravity.CENTER
                setTextColor(look.fg)
                fontFeatureSettings = "tnum"
            }
            if (target > 0 && animate) {
                trackAnim(ValueAnimator.ofInt(0, target).apply {
                    startDelay = 160L
                    duration = 900L
                    interpolator = DecelerateInterpolator(2f)
                    addUpdateListener { tv.text = "${it.animatedValue}$suffix" }
                })
            } else {
                tv.text = "$target$suffix"
            }
            return tv
        }

        fun staggerIn(v: View, delayMs: Long, slideUp: Boolean = true) {
            if (!animate) return
            v.alpha = 0f
            if (slideUp) v.translationY = dp(16f).toFloat()
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(320L)
                .setInterpolator(DecelerateInterpolator(1.8f))
                .start()
        }

        // Pattern D: cover showcase pop-in
        fun coverPop(img: ImageView, delayMs: Long = 120L) {
            if (!animate) return
            img.alpha = 0f
            img.scaleX = 0.90f
            img.scaleY = 0.90f
            img.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(delayMs)
                .setDuration(420L)
                .setInterpolator(OvershootInterpolator(1.3f))
                .start()
        }

        fun coverImage(bmp: Bitmap?, sizeDp: Float, circle: Boolean = false): ImageView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                if (circle) shape = GradientDrawable.OVAL else cornerRadius = dp(18f).toFloat()
                setColor(look.tone)
            }
            clipToOutline = true
            if (bmp != null) setImageBitmap(bmp)
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }

        fun space(dpVal: Float) {
            root.addView(View(context), LinearLayout.LayoutParams(1, dp(dpVal)))
        }

        when (kind) {
            SlideKind.EMBLEM_INTRO -> {
                val k = kicker("YOUR 2026 REPRISED")
                val h = headline("2026", 68f)
                val q = quip("")
                root.addView(k); space(8f); root.addView(h); space(12f); root.addView(q)
                staggerIn(k, 40L); staggerIn(h, 140L)
                fadeWords(q, "According to your headphones. ${data.activeDaysCount} active days.", look.muted, 320L)
            }

            SlideKind.FIRST_NOTE -> {
                val k = kicker("THE FIRST NOTE OF 2026")
                root.addView(k); space(14f)
                val first = data.firstSong
                if (first != null) {
                    val img = coverImage(prep.covers[first.trackId], 196f)
                    root.addView(img); coverPop(img)
                    space(16f)
                    val h = headline(first.title, 24f)
                    val a = quip(first.artist)
                    val q = quip("Way back when you swore you'd listen to new music this year.")
                    root.addView(h); space(4f); root.addView(a); space(10f); root.addView(q)
                    staggerIn(h, 240L); staggerIn(a, 320L); staggerIn(q, 440L)
                } else {
                    val h = headline("Quiet start.", 34f)
                    val q = quip("No 2026 plays logged yet — fresh slate.")
                    root.addView(h); space(10f); root.addView(q)
                    staggerIn(h, 160L); staggerIn(q, 280L)
                }
            }

            SlideKind.TOTAL_MINUTES -> {
                val k = kicker("TIME WITH MINIM")
                val num = countUpNumber(data.totalMinutes.toInt(), " min", 52f)
                val pill = highlightPill(TimeFormat.reprise(data.totalMs))
                val q = quip(data.funComparison ?: "Productive? Debatable.")
                root.addView(k); space(10f); root.addView(num); space(10f); root.addView(pill); space(14f); root.addView(q)
                staggerIn(k, 40L); staggerIn(pill, 260L); staggerIn(q, 420L)
            }

            SlideKind.PLAYS_AND_TRACKS -> {
                val k = kicker("THE NUMBERS")
                val num = countUpNumber(data.totalPlays, "", 60f)
                val pill = highlightPill("${data.uniqueSongs} unique songs")
                val repeatNote = data.repeatOnePeak?.let { (c, _) ->
                    "\nRepeat-one record: ${c.title} (${c.count}x in one day)."
                }.orEmpty()
                val q = quip("total plays across 2026.$repeatNote")
                root.addView(k); space(10f); root.addView(num); space(10f); root.addView(pill); space(12f); root.addView(q)
                staggerIn(k, 40L); staggerIn(pill, 260L); staggerIn(q, 400L)
            }

            SlideKind.LISTENING_CLOCK -> {
                val k = kicker("YOUR 24-HOUR CLOCK")
                val h = headline(StatsFormat.hour(data.peakHour), 44f)
                val labels = (0..23).map { if (it % 6 == 0) StatsFormat.hour(it) else "" }
                val bars = RepriseBars(context, labels, data.hours.toList(), data.peakHour, -1, look.fg, look.muted, semi, regular)
                val q = quip(if (data.peakHour in 0..4 || data.peakHour >= 23) "3am you has questionable taste. Respect." else RecapSlides.peakLine(data.peakHour))
                root.addView(k); space(8f); root.addView(h); space(16f)
                root.addView(bars, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(130f)))
                space(14f); root.addView(q)
                staggerIn(k, 40L); staggerIn(h, 140L); staggerIn(q, 440L)
                if (animate) {
                    bars.grow = 0f
                    trackAnim(ValueAnimator.ofFloat(0f, 1f).apply {
                        startDelay = 220L; duration = 900L; interpolator = DecelerateInterpolator()
                        addUpdateListener { bars.grow = it.animatedValue as Float }
                    })
                }
            }

            SlideKind.LOUDEST_DAY -> {
                val k = kicker("LOUDEST DAY OF THE WEEK")
                val h = headline(YearReprise2026Slides.dayLabel(data.loudestDay), 38f)
                val labels = listOf("M", "T", "W", "T", "F", "S", "S")
                val busyIdx = data.dowTotals.indices.maxByOrNull { data.dowTotals[it] } ?: 0
                val quietIdx = data.dowTotals.indices.minByOrNull { data.dowTotals[it] } ?: -1
                val bars = RepriseBars(context, labels, data.dowTotals, busyIdx, quietIdx, look.fg, look.muted, semi, regular)
                val q = quip("${data.weekendPct}% on weekends · ${data.lateNightPct}% late at night.")
                root.addView(k); space(8f); root.addView(h); space(16f)
                root.addView(bars, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(130f)))
                space(14f); root.addView(q)
                staggerIn(k, 40L); staggerIn(h, 140L); staggerIn(q, 440L)
                if (animate) {
                    bars.grow = 0f
                    trackAnim(ValueAnimator.ofFloat(0f, 1f).apply {
                        startDelay = 220L; duration = 850L; interpolator = DecelerateInterpolator()
                        addUpdateListener { bars.grow = it.animatedValue as Float }
                    })
                }
            }

            SlideKind.PEAK_MONTH -> {
                val k = kicker("LOUDEST MONTH")
                val h = headline(YearReprise2026Slides.monthLabel(data.peakMonth), 44f)
                val pill = highlightPill(TimeFormat.reprise(data.peakMonthMs))
                val q = quip("Whatever happened that month, you survived it with headphones on.")
                root.addView(k); space(10f); root.addView(h); space(12f); root.addView(pill); space(14f); root.addView(q)
                staggerIn(k, 40L); staggerIn(h, 150L); staggerIn(pill, 280L); staggerIn(q, 400L)
            }

            SlideKind.QUIETEST_MONTH -> {
                val k = kicker("FIRST HALF VS SECOND HALF")
                val h = headline(if (data.h2Ms >= data.h1Ms) "Stronger finish" else "Started loud", 34f)
                val bars = RepriseBars(
                    context,
                    listOf("Jan–Jun", "Jul–Dec"),
                    listOf(data.h1Ms, data.h2Ms),
                    if (data.h2Ms >= data.h1Ms) 1 else 0,
                    if (data.h2Ms >= data.h1Ms) 0 else 1,
                    look.fg, look.muted, semi, regular
                )
                val q = quip(if (data.quietestMonth != null) "Calmest month: ${YearReprise2026Slides.monthLabel(data.quietestMonth)} (${TimeFormat.reprise(data.quietestMonthMs)})." else "No quiet months — you never stopped.")
                root.addView(k); space(8f); root.addView(h); space(16f)
                root.addView(bars, LinearLayout.LayoutParams(dp(220f), dp(126f)).apply { gravity = Gravity.CENTER_HORIZONTAL })
                space(14f); root.addView(q)
                staggerIn(k, 40L); staggerIn(h, 140L); staggerIn(q, 420L)
                if (animate) {
                    bars.grow = 0f
                    trackAnim(ValueAnimator.ofFloat(0f, 1f).apply {
                        startDelay = 200L; duration = 800L; interpolator = DecelerateInterpolator()
                        addUpdateListener { bars.grow = it.animatedValue as Float }
                    })
                }
            }

            SlideKind.LONGEST_STREAK -> {
                val k = kicker("LONGEST STREAK")
                root.addView(k); space(10f)
                if (data.longestStreakDays > 0) {
                    val num = countUpNumber(data.longestStreakDays, " days", 54f)
                    val q = quip("Straight without missing a single day of Minim.")
                    root.addView(num); space(12f); root.addView(q)
                    staggerIn(k, 40L); staggerIn(q, 380L)
                } else {
                    val h = headline("0 days", 52f)
                    val q = quip("No streaks this year. Commitment issues?")
                    root.addView(h); space(12f); root.addView(q)
                    staggerIn(k, 40L); staggerIn(h, 160L); staggerIn(q, 320L)
                }
            }

            SlideKind.FERMATA_DRIFT -> {
                val k = kicker("MINIM FERMATA · DRIFT")
                root.addView(k); space(10f)
                if (data.fermataPicksCount > 0) {
                    val num = countUpNumber(data.fermataPicksCount, "", 56f)
                    val pill = highlightPill("${data.driftSharePct}% of your listening")
                    val hit = data.fermataTopHit?.let { "\nBest Drift find: ${it.title}." }.orEmpty()
                    val q = quip("songs queued by Fermata.$hit")
                    root.addView(num); space(10f); root.addView(pill); space(12f); root.addView(q)
                    staggerIn(k, 40L); staggerIn(pill, 260L); staggerIn(q, 400L)
                } else {
                    val h = headline("Aux control: 100%", 34f)
                    val q = quip("0 Drift picks — you trusted nobody with the queue except yourself.")
                    root.addView(h); space(12f); root.addView(q)
                    staggerIn(k, 40L); staggerIn(h, 160L); staggerIn(q, 320L)
                }
            }

            SlideKind.FINISH_RATE -> {
                val k = kicker("PATIENCE")
                val num = countUpNumber(data.finishRatePct, "%", 58f)
                val skippedNote = data.skippedButKept?.let {
                    "\nSkipped ${it.title} ${it.count}x, came back anyway."
                }.orEmpty()
                val q = quip("of plays stayed past the intro.$skippedNote")
                root.addView(k); space(10f); root.addView(num); space(12f); root.addView(q)
                staggerIn(k, 40L); staggerIn(q, 380L)
            }

            SlideKind.HEARTS_GIVEN -> {
                val k = kicker("SAVED TO HEART")
                val num = countUpNumber(data.likedSongsCount, "", 58f)
                val q = quip(if (data.likedSongsCount > 0) "songs officially promoted to Liked." else "Playing hard to get with the heart button?")
                root.addView(k); space(10f); root.addView(num); space(12f); root.addView(q)
                staggerIn(k, 40L); staggerIn(q, 360L)
            }

            SlideKind.LYRICS_MOMENTS -> {
                val k = kicker("SINGING ALONG")
                val num = countUpNumber(data.lyricsViewsEstimate, "+", 56f)
                val q = quip("lyric sessions. Yes, the shower counts as a stage.")
                root.addView(k); space(10f); root.addView(num); space(12f); root.addView(q)
                staggerIn(k, 40L); staggerIn(q, 360L)
            }

            SlideKind.LYRIC_STUCK -> {
                val k = kicker("THE LYRIC THAT STUCK")
                val box = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply { cornerRadius = dp(22f).toFloat(); setColor(look.tone) }
                    setPadding(dp(22f), dp(24f), dp(22f), dp(24f))
                }
                val quoteTv = headline("", 22f)
                box.addView(quoteTv)
                data.topSongs.firstOrNull()?.let {
                    box.addView(View(context), LinearLayout.LayoutParams(1, dp(10f)))
                    box.addView(quip("${it.title} — ${it.artist}"))
                }
                val q = quip("Rent-free in your head all 2026.")
                root.addView(k); space(14f); root.addView(box); space(12f); root.addView(q)
                staggerIn(k, 40L); staggerIn(box, 140L); staggerIn(q, 460L)
                fadeWords(quoteTv, if (!data.lyricQuote.isNullOrBlank()) "“${data.lyricQuote}”" else "“La la la (you hummed the rest)”", look.fg, 240L, 900L)
            }

            SlideKind.SONGS_5_4 -> {
                val k = kicker("THE COUNTDOWN BEGINS")
                root.addView(k); space(14f)
                val list = data.topSongs.drop(3).take(2).reversed()
                if (list.isNotEmpty()) {
                    list.forEachIndexed { i, s ->
                        val row = songRankRow(5 - i, s.title, "${s.artist} · ${s.plays} plays", prep.covers[s.trackId], look, false)
                        staggerIn(row, 180L + i * 240L)
                        root.addView(row); space(10f)
                    }
                } else {
                    root.addView(headline("#5 & #4 still open", 26f))
                }
                val q = quip("Warm-up acts before the real obsession.")
                root.addView(q); staggerIn(q, 620L)
            }

            SlideKind.SONGS_3_2 -> {
                val k = kicker("GETTING CLOSER")
                root.addView(k); space(14f)
                val list = data.topSongs.drop(1).take(2).reversed()
                if (list.isNotEmpty()) {
                    list.forEachIndexed { i, s ->
                        val row = songRankRow(3 - i, s.title, "${s.artist} · ${s.plays} plays", prep.covers[s.trackId], look, false)
                        staggerIn(row, 180L + i * 240L)
                        root.addView(row); space(10f)
                    }
                } else {
                    root.addView(headline("Runners-up still open", 26f))
                }
                val q = quip("So close to the crown.")
                root.addView(q); staggerIn(q, 620L)
            }

            SlideKind.TOP_SONG_TEASER -> {
                val k = kicker("HOLD ON")
                val h = headline("", 32f)
                val q = quip("Brace yourself...")
                root.addView(k); space(14f); root.addView(h); space(12f); root.addView(q)
                staggerIn(k, 40L); staggerIn(q, 760L)
                fadeWords(h, "One song lived on your repeat button.", look.fg, 160L, 900L)
            }

            SlideKind.TOP_SONG_REVEAL -> {
                val k = kicker("YOUR #1 SONG OF 2026")
                root.addView(k); space(14f)
                val top = data.topSongs.firstOrNull()
                if (top != null) {
                    val img = coverImage(prep.covers[top.trackId], 216f)
                    root.addView(img); coverPop(img)
                    space(16f)
                    val h = headline(top.title, 28f)
                    val a = quip(top.artist)
                    val pill = highlightPill("${top.plays} plays")
                    val q = quip("You played this ${top.plays} times. Are you okay?")
                    root.addView(h); space(4f); root.addView(a); space(10f); root.addView(pill); space(10f); root.addView(q)
                    staggerIn(h, 240L); staggerIn(a, 320L); staggerIn(pill, 400L); staggerIn(q, 520L)
                } else {
                    val h = headline("No #1 yet", 32f)
                    root.addView(h); staggerIn(h, 160L)
                }
            }

            SlideKind.TOP_5_SONGS -> {
                // Top 10 Songs with Cover Art, revealed 1 per second starting from #10 down to #1!
                val k = kicker("YOUR TOP 10 SONGS · 2026")
                root.addView(k); space(10f)
                val songs = data.topSongs.take(10)
                if (songs.isNotEmpty()) {
                    val scroll = ScrollView(context).apply {
                        isVerticalScrollBarEnabled = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                    }
                    val col = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_HORIZONTAL
                    }
                    val total = songs.size
                    songs.forEachIndexed { idx, s ->
                        val rank = idx + 1
                        val row = songRankRow(rank, s.title, "${s.artist} · ${s.plays} plays", prep.covers[s.trackId], look, rank == 1, compact = true)
                        // Reveal 1 per second starting from #10 (#total) up to #1
                        val revealOrder = (total - rank).coerceAtLeast(0)
                        staggerIn(row, revealOrder * 1_000L)
                        col.addView(row)
                        col.addView(View(context), LinearLayout.LayoutParams(1, dp(5f)))
                    }
                    scroll.addView(col)
                    root.addView(scroll, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
                } else {
                    root.addView(quip("Play a few tracks and your Top 10 will land here."))
                }
            }

            SlideKind.ARTISTS_EXPLORED -> {
                val k = kicker("VOICES EXPLORED")
                val num = countUpNumber(data.uniqueArtists, "", 58f)
                val obs = data.oneWeekObsession?.let { "\nRandom obsession: ${it.title} (${it.plays} plays)." }.orEmpty()
                val q = quip("different artists kept you company.$obs")
                root.addView(k); space(10f); root.addView(num); space(12f); root.addView(q)
                staggerIn(k, 40L); staggerIn(q, 380L)
            }

            SlideKind.TOP_ARTIST_TEASER -> {
                val k = kicker("ONE VOICE STOOD OUT")
                val h = headline("", 30f)
                val q = quip("${data.topArtistStreakDays} different days together.")
                root.addView(k); space(14f); root.addView(h); space(12f); root.addView(q)
                staggerIn(k, 40L); staggerIn(q, 760L)
                fadeWords(h, "Someone basically paid rent in your headphones.", look.fg, 160L, 900L)
            }

            SlideKind.TOP_ARTIST_REVEAL -> {
                val k = kicker("YOUR #1 ARTIST OF 2026")
                root.addView(k); space(14f)
                val topA = data.topArtists.firstOrNull()
                if (topA != null) {
                    val img = coverImage(prep.artistPhoto ?: data.topSongs.firstOrNull()?.let { prep.covers[it.trackId] }, 196f, circle = true)
                    root.addView(img); coverPop(img)
                    space(16f)
                    val h = headline(topA.name, 32f)
                    val pill = highlightPill("${topA.plays} plays · ${data.topArtistStreakDays} days")
                    val q = quip("Loyal. Maybe too loyal.")
                    root.addView(h); space(10f); root.addView(pill); space(10f); root.addView(q)
                    staggerIn(h, 240L); staggerIn(pill, 360L); staggerIn(q, 480L)
                } else {
                    root.addView(headline("Mystery Artist", 32f))
                }
            }

            SlideKind.TOP_5_ARTISTS -> {
                val k = kicker("YOUR TOP 5 ARTISTS · 2026")
                root.addView(k); space(14f)
                if (data.topArtists.isNotEmpty()) {
                    data.topArtists.take(5).forEachIndexed { i, a ->
                        val row = songRankRow(i + 1, a.name, "${a.plays} plays · ${TimeFormat.reprise(a.ms)}", null, look, i == 0)
                        staggerIn(row, 160L + i * 160L)
                        root.addView(row); space(8f)
                    }
                } else {
                    root.addView(quip("No top artists ranked yet."))
                }
            }

            SlideKind.SONIC_IDENTITY -> {
                val k = kicker("WHO YOU ARE")
                val pill = highlightPill("2026 PERSONA")
                val h = headline("", 34f)
                val q = quip(data.sonicSubtitle)
                root.addView(k); space(10f); root.addView(pill); space(16f); root.addView(h); space(12f); root.addView(q)
                staggerIn(k, 40L); staggerIn(pill, 120L); staggerIn(q, 520L)
                fadeWords(h, data.sonicTitle, look.fg, 220L, 700L)
            }

            SlideKind.MIXTAPE_SAVE -> {
                val k = kicker("YOUR 2026 MIXTAPE")
                val topImg = coverImage(data.topSongs.firstOrNull()?.let { prep.covers[it.trackId] }, 168f)
                val h = headline("Keep 2026 in one Tape", 26f)
                val q = quip("Save your Top ${data.topSongs.size} songs of 2026 straight into Library.")
                val saveBtn = actionPill("Save 2026 Mixtape", look, filled = true) { tv ->
                    tick(tv)
                    onSaveMixtape()
                    tv.text = "Saved to Tapes ✓"
                    tv.isEnabled = false
                }
                root.addView(k); space(14f); root.addView(topImg); space(14f); root.addView(h); space(8f); root.addView(q); space(18f); root.addView(saveBtn)
                staggerIn(k, 40L); coverPop(topImg, 120L); staggerIn(h, 240L); staggerIn(q, 340L); staggerIn(saveBtn, 440L)
            }

            SlideKind.SUMMARY_POSTER -> {
                val k = kicker("YOUR 2026 REPRISED")
                val box = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply { cornerRadius = dp(22f).toFloat(); setColor(look.tone) }
                    setPadding(dp(20f), dp(20f), dp(20f), dp(20f))
                }
                box.addView(headline(TimeFormat.reprise(data.totalMs), 30f))
                box.addView(quip("${data.uniqueSongs} songs · ${data.uniqueArtists} artists"))
                box.addView(View(context), LinearLayout.LayoutParams(1, dp(10f)))
                box.addView(kicker("TOP SONG · ${data.topSongs.firstOrNull()?.title ?: "—"}"))
                box.addView(View(context), LinearLayout.LayoutParams(1, dp(4f)))
                box.addView(kicker("TOP ARTIST · ${data.topArtists.firstOrNull()?.name ?: "—"}"))
                box.addView(View(context), LinearLayout.LayoutParams(1, dp(4f)))
                box.addView(kicker("PERSONA · ${data.sonicTitle}"))

                val q = quip("Worked out on your phone. Nobody else has seen this.")
                val mixBtn = actionPill("Save 2026 Mixtape", look, filled = false) { tv ->
                    tick(tv)
                    onSaveMixtape()
                    tv.text = "Saved ✓"
                    tv.isEnabled = false
                }
                root.addView(k); space(12f); root.addView(box); space(14f); root.addView(q); space(12f); root.addView(mixBtn)
                staggerIn(k, 40L); staggerIn(box, 140L); staggerIn(q, 280L); staggerIn(mixBtn, 360L)
            }
        }

        if (kind.shareable) {
            space(14f)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            val palForCard = when (kind) {
                SlideKind.TOP_ARTIST_REVEAL, SlideKind.TOP_5_ARTISTS -> prep.artistPal
                else -> prep.primaryPal
            }
            val sharePill = actionPill("Share", look, filled = true) { tv ->
                tick(tv)
                val bmp = YearReprise2026Card.render(context, data, kind, palForCard, prep.covers, prep.artistPhoto)
                onShare(bmp)
            }
            val savePill = actionPill("Save", look, filled = false) { tv ->
                tick(tv)
                val bmp = YearReprise2026Card.render(context, data, kind, palForCard, prep.covers, prep.artistPhoto)
                onSave(bmp)
            }
            row.addView(sharePill)
            row.addView(savePill, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(10f)
            })
            root.addView(row)
        }

        return root
    }

    private fun actionPill(label: String, look: Look, filled: Boolean, onTap: (TextView) -> Unit) = TextView(context).apply {
        text = label
        typeface = semi
        textSize = 13f
        includeFontPadding = false
        setTextColor(if (filled) look.bg else look.fg)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            cornerRadius = 999f
            if (filled) setColor(look.fg)
            else {
                setColor(look.soft)
                setStroke(dp(1f).coerceAtLeast(1), ColorUtils.setAlphaComponent(look.fg, 90))
            }
        }
        setPadding(dp(20f), dp(10f), dp(20f), dp(10f))
        layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
        setOnClickListener { onTap(this) }
    }

    private fun songRankRow(
        rank: Int,
        title: String,
        subtitle: String,
        cover: Bitmap?,
        look: Look,
        highlight: Boolean,
        compact: Boolean = false
    ): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(if (compact) 12f else 16f).toFloat()
            setColor(if (highlight) look.tone else look.soft)
        }
        setPadding(dp(12f), dp(if (compact) 7f else 10f), dp(12f), dp(if (compact) 7f else 10f))

        val rankTv = TextView(context).apply {
            text = "$rank"
            typeface = bold
            textSize = if (compact) 13f else 15f
            gravity = Gravity.CENTER
            setTextColor(if (highlight) look.fg else look.muted)
            fontFeatureSettings = "tnum"
        }
        addView(rankTv, LinearLayout.LayoutParams(dp(24f), LayoutParams.WRAP_CONTENT))

        if (cover != null) {
            val artSize = dp(if (compact) 32f else 42f)
            val img = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = GradientDrawable().apply { cornerRadius = dp(7f).toFloat(); setColor(look.tone) }
                clipToOutline = true
                setImageBitmap(cover)
            }
            addView(img, LinearLayout.LayoutParams(artSize, artSize).apply { marginStart = dp(6f) })
        }

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), 0, 0, 0)
        }
        col.addView(TextView(context).apply {
            text = title
            typeface = if (highlight) bold else semi
            textSize = if (compact) 13f else 15f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(look.fg)
        })
        col.addView(TextView(context).apply {
            text = subtitle
            typeface = regular
            textSize = if (compact) 11f else 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(look.muted)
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
                activeAnims.forEach { it.pause() }
                onHoldPause(true)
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
                onHoldPause(false)
                if (draggingDown) {
                    val dy = ev.y - downY
                    if (dy > dp(120f)) {
                        close()
                    } else {
                        animate().translationY(0f).setDuration(180L).start()
                        slideAnim?.resume()
                        activeAnims.forEach { it.resume() }
                    }
                    return true
                }
                val held = System.currentTimeMillis() - downAt
                if (held < 260L && ev.actionMasked == MotionEvent.ACTION_UP) {
                    tick(this)
                    if (ev.x < width * 0.32f) showSlide((index - 1).coerceAtLeast(0), forward = false)
                    else showSlide(index + 1, forward = true)
                } else {
                    slideAnim?.resume()
                    activeAnims.forEach { it.resume() }
                }
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    private fun font(resId: Int, fallback: Typeface): Typeface =
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: fallback
}
