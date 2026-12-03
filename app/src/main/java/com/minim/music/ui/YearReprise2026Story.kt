package com.minim.music.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.minim.music.R
import com.minim.music.data.stats.StatsFormat
import com.minim.music.data.stats.TimeFormat
import com.minim.music.data.stats.YearReprise2026Data
import com.minim.music.data.stats.YearReprise2026Slides
import com.minim.music.data.stats.YearReprise2026Slides.SlideKind
import com.minim.music.util.ArtworkPipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Full-screen 26-slide "Your 2026 Reprised" story player in Liquid Prism style.
 * Lightweight GPU-only transitions + single reused LiquidPrismView for smooth 60fps on low-end phones.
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
    private val onSlideChanged: (SlideKind) -> Unit = {},
    private val onClosed: () -> Unit
) : FrameLayout(context) {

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
    private var muted = soundOn == false
    private var paused = false

    private val prism = LiquidPrismView(context)
    private val barRow = LinearLayout(context)
    private val barFills = ArrayList<View>()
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
            barRow.addView(track, LinearLayout.LayoutParams(0, dp(3f), 1f).apply {
                if (i > 0) marginStart = dp(2.5f)
            })
        }
        addView(barRow, LayoutParams(LayoutParams.MATCH_PARENT, dp(10f)).apply {
            gravity = Gravity.TOP
            marginStart = dp(16f)
            marginEnd = dp(16f)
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
                setImageResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_up)
                setColorFilter(0xFFFFFFFF.toInt())
                setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
                setOnClickListener {
                    muted = !muted
                    setImageResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_up)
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
            (closeBtn.layoutParams as LayoutParams).topMargin = topInset + dp(26f)
            (soundBtn.layoutParams as? LayoutParams)?.topMargin = topInset + dp(26f)
            barRow.requestLayout()
            insets
        }

        onBars(false)
        showSlide(0)
    }

    override fun onDetachedFromWindow() {
        slideAnim?.cancel()
        prism.stopMotion()
        scope.cancel()
        super.onDetachedFromWindow()
    }

    fun close() {
        slideAnim?.cancel()
        prism.stopMotion()
        onClosed()
    }

    private fun moodFor(k: SlideKind): LiquidPrismView.Mood = when (k) {
        SlideKind.EMBLEM_INTRO, SlideKind.FIRST_NOTE, SlideKind.TOTAL_MINUTES, SlideKind.PLAYS_AND_TRACKS ->
            LiquidPrismView.Mood.AWAKENING
        SlideKind.LISTENING_CLOCK, SlideKind.LOUDEST_DAY, SlideKind.PEAK_MONTH,
        SlideKind.QUIETEST_MONTH, SlideKind.LONGEST_STREAK ->
            LiquidPrismView.Mood.FLOW
        SlideKind.FERMATA_DRIFT, SlideKind.FINISH_RATE, SlideKind.HEARTS_GIVEN,
        SlideKind.LYRICS_MOMENTS, SlideKind.LYRIC_STUCK ->
            LiquidPrismView.Mood.AWAKENING
        SlideKind.SONGS_5_4, SlideKind.SONGS_3_2, SlideKind.TOP_SONG_TEASER,
        SlideKind.TOP_SONG_REVEAL, SlideKind.TOP_5_SONGS, SlideKind.ARTISTS_EXPLORED,
        SlideKind.TOP_ARTIST_TEASER, SlideKind.TOP_ARTIST_REVEAL, SlideKind.TOP_5_ARTISTS ->
            LiquidPrismView.Mood.HEAT
        SlideKind.SONIC_IDENTITY, SlideKind.MIXTAPE_SAVE, SlideKind.SUMMARY_POSTER ->
            LiquidPrismView.Mood.FINALE
    }

    private fun showSlide(idx: Int) {
        if (idx < 0) return
        if (idx >= slides.size) {
            close()
            return
        }
        index = idx
        val kind = slides[idx]
        prism.setMood(moodFor(kind))
        onSlideChanged(kind)

        for (i in barFills.indices) {
            barFills[i].scaleX = when {
                i < idx -> 1f
                i == idx -> 0f
                else -> 0f
            }
        }

        stage.removeAllViews()
        val slideView = buildSlideView(kind, idx + 1)
        slideView.alpha = 0f
        slideView.translationY = dp(20f).toFloat()
        stage.addView(slideView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        slideView.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(320L)
            .setInterpolator(DecelerateInterpolator(1.8f))
            .start()

        startProgress(kind.durationMs)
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

    private fun buildSlideView(kind: SlideKind, slideNum: Int): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(26f), topInset + dp(76f), dp(26f), bottomInset + dp(34f))
        }

        fun kicker(label: String) = TextView(context).apply {
            text = label
            typeface = semi
            textSize = 11f
            letterSpacing = 0.16f
            setTextColor(0xB8FFFFFF.toInt())
        }

        fun headline(text: String, size: Float = 28f) = TextView(context).apply {
            this.text = text
            typeface = bold
            textSize = size
            setTextColor(0xFFFFFFFF.toInt())
            setLineSpacing(0f, 1.08f)
        }

        fun sub(text: String) = TextView(context).apply {
            this.text = text
            typeface = regular
            textSize = 15f
            setTextColor(0xCCFFFFFF.toInt())
            setLineSpacing(0f, 1.2f)
        }

        fun bigNumber(target: Int, suffix: String = ""): TextView {
            val tv = TextView(context).apply {
                typeface = bold
                textSize = 56f
                setTextColor(0xFFFFFFFF.toInt())
                fontFeatureSettings = "tnum"
            }
            if (target > 0 && ValueAnimator.areAnimatorsEnabled()) {
                ValueAnimator.ofInt(0, target).apply {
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

        fun glassCard(content: LinearLayout.() -> Unit): LinearLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(22f).toFloat()
                setColor(0x330D0C16)
                setStroke(dp(1f).coerceAtLeast(1), 0x44FFFFFF)
            }
            setPadding(dp(18f), dp(18f), dp(18f), dp(18f))
            content()
        }

        fun addSpace(dpVal: Float) {
            root.addView(View(context), LinearLayout.LayoutParams(1, dp(dpVal)))
        }

        when (kind) {
            SlideKind.EMBLEM_INTRO -> {
                val emblem = object : View(context) {
                    override fun onDraw(canvas: Canvas) {
                        LiquidPrismEmblem.drawHero(canvas, width / 2f, height / 2f, density * 1.15f, bold, semi)
                    }
                }
                root.addView(emblem, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(220f)))
                root.addView(sub("26 moments from your year in sound.\nAll yours, on-device.").apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                })
            }

            SlideKind.FIRST_NOTE -> {
                val first = data.firstSong!!
                root.addView(kicker("02 · THE FIRST NOTE OF 2026"))
                addSpace(10f)
                root.addView(headline("Your year started with"))
                addSpace(18f)
                root.addView(glassCard {
                    val img = ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = GradientDrawable().apply { cornerRadius = dp(14f).toFloat(); setColor(0x22FFFFFF) }
                        clipToOutline = true
                    }
                    addView(img, LinearLayout.LayoutParams(dp(160f), dp(160f)))
                    scope.launch {
                        runCatching { artwork.loadBitmap(first.thumbnailUrl, 360) }.getOrNull()?.let { img.setImageBitmap(it) }
                    }
                    addView(View(context), LinearLayout.LayoutParams(1, dp(14f)))
                    addView(headline(first.title, 22f))
                    addView(sub(first.artist))
                })
            }

            SlideKind.TOTAL_MINUTES -> {
                root.addView(kicker("03 · TIME WITH MINIM"))
                addSpace(12f)
                root.addView(bigNumber(data.totalMinutes.toInt()))
                root.addView(headline("minutes of music", 24f))
                addSpace(10f)
                root.addView(sub("That's ${TimeFormat.reprise(data.totalMs)} keeping you company in 2026."))
            }

            SlideKind.PLAYS_AND_TRACKS -> {
                root.addView(kicker("04 · TRACKS PLAYED"))
                addSpace(12f)
                root.addView(bigNumber(data.totalPlays))
                root.addView(headline("total plays", 24f))
                addSpace(10f)
                root.addView(sub("Spread across ${data.uniqueSongs} unique songs."))
            }

            SlideKind.LISTENING_CLOCK -> {
                root.addView(kicker("05 · YOUR CLOCK"))
                addSpace(12f)
                root.addView(headline(StatsFormat.hour(data.peakHour), 48f))
                addSpace(8f)
                root.addView(headline("was your loudest hour", 24f))
                addSpace(10f)
                root.addView(sub(RecapSlides.peakLine(data.peakHour)))
            }

            SlideKind.LOUDEST_DAY -> {
                root.addView(kicker("06 · WEEKLY RHYTHM"))
                addSpace(12f)
                root.addView(headline(YearReprise2026Slides.dayLabel(data.loudestDay), 40f))
                addSpace(8f)
                root.addView(sub("Nothing beat ${YearReprise2026Slides.dayLabel(data.loudestDay)}s — ${TimeFormat.reprise(data.loudestDayMs)} played."))
            }

            SlideKind.PEAK_MONTH -> {
                root.addView(kicker("07 · PEAK MONTH"))
                addSpace(12f)
                root.addView(headline(YearReprise2026Slides.monthLabel(data.peakMonth), 42f))
                addSpace(8f)
                root.addView(sub("Your biggest month of 2026 with ${TimeFormat.reprise(data.peakMonthMs)} of music."))
            }

            SlideKind.QUIETEST_MONTH -> {
                root.addView(kicker("08 · THE CALMEST CHAPTER"))
                addSpace(12f)
                root.addView(headline(YearReprise2026Slides.monthLabel(data.quietestMonth), 38f))
                addSpace(8f)
                root.addView(sub("Everyone needs a breather — just ${TimeFormat.reprise(data.quietestMonthMs)} this month."))
            }

            SlideKind.LONGEST_STREAK -> {
                root.addView(kicker("09 · CONSISTENCY"))
                addSpace(12f)
                root.addView(bigNumber(data.longestStreakDays, " days"))
                addSpace(8f)
                root.addView(headline("without missing a beat", 24f))
                addSpace(8f)
                root.addView(sub("Your longest daily Minim streak in 2026."))
            }

            SlideKind.FERMATA_DRIFT -> {
                root.addView(kicker("10 · MINIM FERMATA"))
                addSpace(12f)
                if (data.fermataPicksCount > 0) {
                    root.addView(bigNumber(data.fermataPicksCount))
                    root.addView(headline("songs picked by Drift", 24f))
                    addSpace(8f)
                    root.addView(sub("${data.driftSharePct}% of your listening flowed through Fermata."))
                } else {
                    root.addView(headline("100% hand-picked by you", 28f))
                    addSpace(8f)
                    root.addView(sub("You stayed in complete control of every queue in 2026."))
                }
            }

            SlideKind.FINISH_RATE -> {
                root.addView(kicker("11 · PATIENCE"))
                addSpace(12f)
                root.addView(bigNumber(data.finishRatePct, "%"))
                addSpace(6f)
                root.addView(headline(if (data.finishRatePct >= 75) "Locked into the music" else "Always chasing the next hook", 24f))
                addSpace(8f)
                root.addView(sub("${data.finishRatePct}% of your plays stayed past the first verse."))
            }

            SlideKind.HEARTS_GIVEN -> {
                root.addView(kicker("12 · SAVED TO HEART"))
                addSpace(12f)
                root.addView(bigNumber(data.likedSongsCount))
                root.addView(headline("liked songs in your library", 24f))
            }

            SlideKind.LYRICS_MOMENTS -> {
                root.addView(kicker("13 · SINGING ALONG"))
                addSpace(12f)
                root.addView(headline("You knew every word", 30f))
                addSpace(8f)
                root.addView(sub("With ${data.lyricsViewsEstimate}+ lyric sessions across your favorite tracks."))
            }

            SlideKind.LYRIC_STUCK -> {
                val top = data.topSongs.firstOrNull()
                root.addView(kicker("14 · THE LYRIC THAT STUCK"))
                addSpace(14f)
                root.addView(glassCard {
                    addView(headline("“${data.lyricQuote}”", 24f))
                    if (top != null) {
                        addView(View(context), LinearLayout.LayoutParams(1, dp(12f)))
                        addView(sub("${top.title} — ${top.artist}"))
                    }
                })
            }

            SlideKind.SONGS_5_4 -> {
                root.addView(kicker("15 · THE COUNTDOWN BEGINS"))
                addSpace(12f)
                root.addView(headline("Almost at the top", 26f))
                addSpace(14f)
                data.topSongs.drop(3).take(2).forEachIndexed { i, s ->
                    root.addView(songRankCard(5 - i, s.title, "${s.artist} · ${s.plays} plays"))
                    addSpace(10f)
                }
            }

            SlideKind.SONGS_3_2 -> {
                root.addView(kicker("16 · GETTING CLOSER"))
                addSpace(12f)
                root.addView(headline("Your top runners-up", 26f))
                addSpace(14f)
                data.topSongs.drop(1).take(2).reversed().forEachIndexed { i, s ->
                    root.addView(songRankCard(3 - i, s.title, "${s.artist} · ${s.plays} plays"))
                    addSpace(10f)
                }
            }

            SlideKind.TOP_SONG_TEASER -> {
                root.addView(kicker("17 · READY?"))
                addSpace(12f)
                root.addView(headline("One song took over your 2026...", 32f))
                addSpace(10f)
                root.addView(sub("Tap to reveal your #1 track."))
            }

            SlideKind.TOP_SONG_REVEAL -> {
                val top = data.topSongs.first()
                root.addView(kicker("18 · YOUR #1 SONG OF 2026"))
                addSpace(14f)
                val img = ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = GradientDrawable().apply { cornerRadius = dp(20f).toFloat(); setColor(0x22FFFFFF) }
                    clipToOutline = true
                }
                root.addView(img, LinearLayout.LayoutParams(dp(200f), dp(200f)))
                scope.launch {
                    val url = StoryArt.coverCandidates(top.thumbnailUrl, top.trackId, MusicArt::big).firstOrNull()
                    url?.let { runCatching { artwork.loadBitmap(it, 480) }.getOrNull() }?.let { img.setImageBitmap(it) }
                }
                addSpace(16f)
                root.addView(headline(top.title, 28f))
                root.addView(sub("${top.artist} · ${top.plays} plays"))
            }

            SlideKind.TOP_5_SONGS -> {
                root.addView(kicker("19 · YOUR TOP 5 SONGS"))
                addSpace(14f)
                data.topSongs.take(5).forEachIndexed { i, s ->
                    root.addView(songRankCard(i + 1, s.title, "${s.artist} · ${s.plays} plays"))
                    addSpace(8f)
                }
            }

            SlideKind.ARTISTS_EXPLORED -> {
                root.addView(kicker("20 · VOICES IN YOUR YEAR"))
                addSpace(12f)
                root.addView(bigNumber(data.uniqueArtists))
                root.addView(headline("different artists", 24f))
                data.oneWeekObsession?.let {
                    addSpace(12f)
                    root.addView(sub("Random obsession along the way: ${it.title} (${it.plays} plays)."))
                }
            }

            SlideKind.TOP_ARTIST_TEASER -> {
                root.addView(kicker("21 · ONE VOICE STOOD OUT"))
                addSpace(12f)
                root.addView(headline("Someone owned your headphones.", 30f))
                addSpace(10f)
                root.addView(sub("You came back to them on ${data.topArtistStreakDays} different days."))
            }

            SlideKind.TOP_ARTIST_REVEAL -> {
                val topA = data.topArtists.first()
                root.addView(kicker("22 · YOUR #1 ARTIST OF 2026"))
                addSpace(14f)
                val img = ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x22FFFFFF) }
                    clipToOutline = true
                }
                root.addView(img, LinearLayout.LayoutParams(dp(180f), dp(180f)))
                artistPhotoUrl?.let { url ->
                    scope.launch { runCatching { artwork.loadBitmap(url, 360) }.getOrNull()?.let { img.setImageBitmap(it) } }
                }
                addSpace(16f)
                root.addView(headline(topA.name, 32f))
                root.addView(sub("${topA.plays} plays · ${data.topArtistStreakDays} days in 2026"))
            }

            SlideKind.TOP_5_ARTISTS -> {
                root.addView(kicker("23 · YOUR TOP 5 ARTISTS"))
                addSpace(14f)
                data.topArtists.take(5).forEachIndexed { i, a ->
                    root.addView(songRankCard(i + 1, a.name, "${a.plays} plays"))
                    addSpace(8f)
                }
            }

            SlideKind.SONIC_IDENTITY -> {
                root.addView(kicker("24 · YOUR 2026 SONIC IDENTITY"))
                addSpace(14f)
                root.addView(glassCard {
                    addView(headline(data.sonicTitle, 32f))
                    addView(View(context), LinearLayout.LayoutParams(1, dp(10f)))
                    addView(sub(data.sonicSubtitle))
                })
            }

            SlideKind.MIXTAPE_SAVE -> {
                root.addView(kicker("25 · YOUR 2026 MIXTAPE"))
                addSpace(12f)
                root.addView(headline("Keep your year in one Tape", 28f))
                addSpace(10f)
                root.addView(sub("Save your top ${data.topSongs.size} tracks of 2026 as a playlist in Library."))
                addSpace(20f)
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
                root.addView(kicker("26 · THAT'S A WRAP ON 2026"))
                addSpace(12f)
                root.addView(headline("${data.totalMinutes} minutes. ${data.uniqueArtists} artists.", 26f))
                addSpace(12f)
                root.addView(glassCard {
                    addView(kicker("TOP TRACK · ${data.topSongs.firstOrNull()?.title ?: "—"}"))
                    addView(View(context), LinearLayout.LayoutParams(1, dp(6f)))
                    addView(kicker("TOP ARTIST · ${data.topArtists.firstOrNull()?.name ?: "—"}"))
                    addView(View(context), LinearLayout.LayoutParams(1, dp(6f)))
                    addView(kicker("PERSONA · ${data.sonicTitle.uppercase()}"))
                })
                addSpace(14f)
                root.addView(sub("Thanks for listening with Minim. See you in 2027."))
            }
        }

        if (kind.shareable) {
            addSpace(18f)
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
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
            val sharePill = pill("Share 2026 Card", true) {
                tick(it)
                scope.launch {
                    val bmp = YearReprise2026Card.build(context, artwork, data, kind, artistPhotoUrl)
                    onShare(bmp)
                }
            }
            val savePill = pill("Save", false) {
                tick(it)
                scope.launch {
                    val bmp = YearReprise2026Card.build(context, artwork, data, kind, artistPhotoUrl)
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

    private fun songRankCard(rank: Int, title: String, subtitle: String): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(16f).toFloat()
            setColor(0x2A0D0C16)
            setStroke(dp(1f).coerceAtLeast(1), 0x33FFFFFF)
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
