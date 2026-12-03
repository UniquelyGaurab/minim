package com.minim.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.ColorUtils
import com.minim.music.R
import com.minim.music.data.stats.YearReprise2026Data
import com.minim.music.data.stats.YearReprise2026Slides.SlideKind
import com.minim.music.util.ArtworkPipeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders shareable Liquid Prism cards for "Your 2026 Reprised" in 9:16, 1:1, or 4:5,
 * tinted from the user's top album Palette colors with frosted-glass panels and procedural noise.
 */
object YearReprise2026Card {

    enum class CardSize(val label: String, val w: Int, val h: Int) {
        STORY_9_16("9:16", 1080, 1920),
        SQUARE_1_1("1:1", 1080, 1080),
        PORTRAIT_4_5("4:5", 1080, 1350)
    }

    suspend fun build(
        context: Context,
        artwork: ArtworkPipeline,
        data: YearReprise2026Data,
        kind: SlideKind,
        artistPhotoUrl: String?,
        size: CardSize = CardSize.STORY_9_16
    ): Bitmap = withContext(Dispatchers.Default) {
        val topSongUrl = data.topSongs.firstOrNull()?.let {
            StoryArt.coverCandidates(it.thumbnailUrl, it.trackId, MusicArt::big).firstOrNull()
        }
        val cover = topSongUrl?.let { runCatching { artwork.loadBitmap(it, 720) }.getOrNull() }
        val artistPhoto = artistPhotoUrl?.takeIf { it.isNotBlank() }
            ?.let { runCatching { artwork.loadBitmap(it, 480) }.getOrNull() }
        render(context, data, kind, cover, artistPhoto, size)
    }

    fun render(
        context: Context,
        data: YearReprise2026Data,
        kind: SlideKind,
        cover: Bitmap?,
        artistPhoto: Bitmap?,
        size: CardSize = CardSize.STORY_9_16
    ): Bitmap {
        val w = size.w
        val h = size.h
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bold = LiquidPrismEmblem.font(context, R.font.poppins_bold, Typeface.DEFAULT_BOLD)
        val semi = LiquidPrismEmblem.font(context, R.font.poppins_semibold, Typeface.DEFAULT_BOLD)
        val thin = LiquidPrismEmblem.font(context, R.font.poppins_regular, Typeface.DEFAULT)

        val fallbackMood = when (kind) {
            SlideKind.LYRIC_STUCK -> LiquidPrismView.Mood.FLOW
            SlideKind.TOP_SONG_REVEAL, SlideKind.TOP_5_SONGS -> LiquidPrismView.Mood.HEAT
            SlideKind.TOP_ARTIST_REVEAL, SlideKind.TOP_5_ARTISTS -> LiquidPrismView.Mood.AWAKENING
            else -> LiquidPrismView.Mood.FINALE
        }
        val paletteSource = if (kind == SlideKind.TOP_ARTIST_REVEAL || kind == SlideKind.TOP_5_ARTISTS) {
            artistPhoto ?: cover
        } else cover
        val colors = LiquidPrismPalette.fromBitmap(paletteSource, fallbackMood)

        drawPrismBackdrop(c, w.toFloat(), h.toFloat(), colors)

        val margin = 76f
        val compact = size != CardSize.STORY_9_16
        val headerY = if (compact) 104f else 128f
        LiquidPrismEmblem.drawCompactMark(c, margin, headerY, if (compact) 1.1f else 1.25f, bold, thin)

        val topY = headerY + 46f
        val botY = h - (if (compact) 108f else 144f)
        val cardRect = RectF(margin, topY, w - margin, botY)
        drawFrostedGlass(c, cardRect, colors)

        val innerL = cardRect.left + 56f
        val innerR = cardRect.right - 56f
        val innerW = (innerR - innerL).toInt()
        val y0 = cardRect.top + 64f

        when (kind) {
            SlideKind.TOTAL_MINUTES -> {
                drawKicker(c, "TIME WITH MINIM · 2026", innerL, y0, semi)
                drawBigStat(c, "${data.totalMinutes}", "MINUTES LISTENED", innerL, y0 + 210f, bold, semi, colors, if (compact) 118f else 148f)
                drawWrapped(c, "${data.totalPlays} plays across ${data.uniqueSongs} tracks.", innerL, y0 + (if (compact) 340f else 420f), innerW, 34f, thin, 0xCCFFFFFF.toInt(), 2)
            }
            SlideKind.TOP_SONG_REVEAL -> {
                val song = data.topSongs.firstOrNull()
                drawKicker(c, "YOUR #1 SONG OF 2026", innerL, y0, semi)
                val artSize = if (compact) 340f else 560f
                val artRect = RectF(innerL, y0 + 36f, innerL + artSize, y0 + 36f + artSize)
                drawRoundedArt(c, cover, artRect, 32f)
                val textY = artRect.bottom + 42f
                drawWrapped(c, song?.title ?: "Your Top Track", innerL, textY, innerW, if (compact) 42f else 52f, bold, 0xFFFFFFFF.toInt(), 2)
                drawWrapped(c, song?.artist ?: "", innerL, textY + (if (compact) 96f else 118f), innerW, 30f, thin, 0xB8FFFFFF.toInt(), 1)
                drawBigStat(c, "${song?.plays ?: 0}", "PLAYS IN 2026", innerL, cardRect.bottom - 92f, bold, semi, colors, if (compact) 76f else 98f)
            }
            SlideKind.TOP_5_SONGS -> {
                drawKicker(c, "TOP 5 SONGS · 2026", innerL, y0, semi)
                val step = ((cardRect.bottom - y0 - 90f) / 5f).coerceAtMost(210f)
                var y = y0 + 54f
                for ((idx, song) in data.topSongs.take(5).withIndex()) {
                    drawRankedRow(c, idx + 1, song.title, "${song.artist} · ${song.plays} plays", innerL, y, innerW, bold, semi, thin, colors)
                    y += step
                }
            }
            SlideKind.TOP_ARTIST_REVEAL -> {
                val artist = data.topArtists.firstOrNull()
                drawKicker(c, "YOUR #1 ARTIST OF 2026", innerL, y0, semi)
                val artSize = if (compact) 320f else 520f
                val artRect = RectF(innerL, y0 + 36f, innerL + artSize, y0 + 36f + artSize)
                drawRoundedArt(c, artistPhoto ?: cover, artRect, artSize / 2f)
                val textY = artRect.bottom + 40f
                drawWrapped(c, artist?.name ?: "Top Artist", innerL, textY, innerW, if (compact) 46f else 56f, bold, 0xFFFFFFFF.toInt(), 2)
                drawBigStat(c, "${artist?.plays ?: 0}", "PLAYS · ${data.topArtistStreakDays} DAYS", innerL, cardRect.bottom - 92f, bold, semi, colors, if (compact) 76f else 98f)
            }
            SlideKind.TOP_5_ARTISTS -> {
                drawKicker(c, "TOP 5 ARTISTS · 2026", innerL, y0, semi)
                val step = ((cardRect.bottom - y0 - 90f) / 5f).coerceAtMost(210f)
                var y = y0 + 54f
                for ((idx, artist) in data.topArtists.take(5).withIndex()) {
                    drawRankedRow(c, idx + 1, artist.name, "${artist.plays} plays", innerL, y, innerW, bold, semi, thin, colors)
                    y += step
                }
            }
            SlideKind.LYRIC_STUCK -> {
                drawKicker(c, "THE LYRIC THAT STUCK", innerL, y0, semi)
                val quote = data.lyricQuote ?: "Still humming it in your head."
                drawWrapped(c, "“$quote”", innerL, y0 + 110f, innerW, if (compact) 42f else 54f, bold, 0xFFFFFFFF.toInt(), 5)
                val top = data.topSongs.firstOrNull()
                if (top != null) {
                    drawWrapped(c, "${top.title} — ${top.artist}", innerL, cardRect.bottom - 88f, innerW, 26f, semi, 0xB8FFFFFF.toInt(), 1)
                }
            }
            SlideKind.SONIC_IDENTITY -> {
                drawKicker(c, "YOUR 2026 SONIC IDENTITY", innerL, y0, semi)
                drawWrapped(c, data.sonicTitle, innerL, y0 + 110f, innerW, if (compact) 56f else 70f, bold, 0xFFFFFFFF.toInt(), 2)
                drawWrapped(c, data.sonicSubtitle, innerL, y0 + (if (compact) 250f else 310f), innerW, 32f, thin, 0xCCFFFFFF.toInt(), 3)
                drawBigStat(c, "${data.totalMinutes}", "MINUTES IN 2026", innerL, cardRect.bottom - 92f, bold, semi, colors, if (compact) 76f else 98f)
            }
            else -> {
                // Year in one card (SUMMARY_POSTER)
                drawKicker(c, "YEAR IN ONE CARD · 2026", innerL, y0, semi)
                val artSize = if (compact) 220f else 310f
                val artRect = RectF(innerL, y0 + 34f, innerL + artSize, y0 + 34f + artSize)
                drawRoundedArt(c, cover, artRect, 24f)
                val rightColX = innerL + artSize + 36f
                val rightColW = (innerR - rightColX).toInt()
                drawBigStat(c, "${data.totalMinutes}", "MINUTES", rightColX, y0 + 150f, bold, semi, colors, if (compact) 58f else 72f)
                drawWrapped(c, "${data.uniqueSongs} songs · ${data.uniqueArtists} artists", rightColX, y0 + 230f, rightColW, 24f, thin, 0xCCFFFFFF.toInt(), 2)

                val listStartY = artRect.bottom + 46f
                drawKicker(c, "TOP SONGS", innerL, listStartY, semi)
                var y = listStartY + 34f
                val rowGap = if (compact) 46f else 66f
                for ((i, s) in data.topSongs.take(if (compact) 3 else 5).withIndex()) {
                    drawCompactRow(c, i + 1, "${s.title} — ${s.artist}", innerL, y, innerW, semi, thin, colors)
                    y += rowGap
                }
                if (!compact) {
                    drawKicker(c, "TOP ARTISTS", innerL, y + 32f, semi)
                    y += 66f
                    for ((i, a) in data.topArtists.take(5).withIndex()) {
                        drawCompactRow(c, i + 1, a.name, innerL, y, innerW, semi, thin, colors)
                        y += rowGap
                    }
                }
                drawKicker(c, "IDENTITY · ${data.sonicTitle.uppercase()}", innerL, cardRect.bottom - 48f, semi)
            }
        }

        // Minimal branding footer: "minim" wordmark only
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = semi
            textSize = 26f
            letterSpacing = 0.14f
            color = 0xCCFFFFFF.toInt()
        }
        c.drawText("minim", margin, h - (if (compact) 44f else 64f), footPaint)
        return bmp
    }

    private fun drawPrismBackdrop(c: Canvas, w: Float, h: Float, colors: LiquidPrismPalette.PrismColors) {
        c.drawColor(colors.bg)
        val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h * 0.72f,
                intArrayOf(ColorUtils.setAlphaComponent(colors.a, 155), ColorUtils.setAlphaComponent(colors.b, 140)),
                null, Shader.TileMode.CLAMP
            )
        }
        val path1 = Path().apply {
            moveTo(-w * 0.2f, h * 0.12f)
            cubicTo(w * 0.3f, 0f, w * 0.65f, h * 0.45f, w * 1.2f, h * 0.24f)
            lineTo(w * 1.2f, h * 0.52f)
            cubicTo(w * 0.7f, h * 0.68f, w * 0.25f, h * 0.30f, -w * 0.2f, h * 0.42f)
            close()
        }
        c.drawPath(path1, p1)

        val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.75f, h * 0.78f, maxOf(w, h) * 0.65f,
                intArrayOf(ColorUtils.setAlphaComponent(colors.c, 165), 0x00000000),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w, h, p2)
    }

    private fun drawFrostedGlass(c: Canvas, rect: RectF, colors: LiquidPrismPalette.PrismColors) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(0xBC0E0D18.toInt(), 0x9C141222.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawRoundRect(rect, 44f, 44f, fill)

        // Subtle procedural frosted noise texture (works cleanly on API 28+)
        val save = c.save()
        val clip = Path().apply { addRoundRect(rect, 44f, 44f, Path.Direction.CW) }
        c.clipPath(clip)
        val dot = Paint().apply { color = 0x0BFFFFFF }
        var seed = 1337
        var i = 0
        while (i < 420) {
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            val nx = rect.left + (seed % rect.width().toInt().coerceAtLeast(1))
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            val ny = rect.top + (seed % rect.height().toInt().coerceAtLeast(1))
            c.drawRect(nx, ny, nx + 2f, ny + 2f, dot)
            i++
        }
        c.restoreToCount(save)

        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    ColorUtils.setAlphaComponent(colors.a, 180),
                    ColorUtils.setAlphaComponent(colors.b, 180),
                    ColorUtils.setAlphaComponent(colors.c, 180)
                ),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawRoundRect(rect, 44f, 44f, stroke)
    }

    private fun drawRoundedArt(c: Canvas, bmp: Bitmap?, rect: RectF, radius: Float) {
        val save = c.save()
        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        c.clipPath(clip)
        if (bmp != null) {
            val side = minOf(bmp.width, bmp.height)
            val src = Rect((bmp.width - side) / 2, (bmp.height - side) / 2, (bmp.width + side) / 2, (bmp.height + side) / 2)
            c.drawBitmap(bmp, src, rect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        } else {
            c.drawRect(rect, Paint().apply { color = 0x22FFFFFF })
        }
        c.restoreToCount(save)
    }

    private fun drawKicker(c: Canvas, text: String, x: Float, y: Float, semi: Typeface) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = semi
            textSize = 22f
            letterSpacing = 0.18f
            color = 0xAAFFFFFF.toInt()
        }
        c.drawText(text, x, y, p)
    }

    private fun drawWrapped(c: Canvas, text: String, x: Float, y: Float, width: Int, size: Float, tf: Typeface, color: Int, maxLines: Int) {
        if (text.isBlank()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = size
            this.color = color
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width.coerceAtLeast(100))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        c.save()
        c.translate(x, y)
        layout.draw(c)
        c.restore()
    }

    private fun drawBigStat(c: Canvas, number: String, label: String, x: Float, y: Float, bold: Typeface, semi: Typeface, colors: LiquidPrismPalette.PrismColors, size: Float = 112f) {
        val np = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = size
            shader = LinearGradient(
                x, y - size, x + 360f, y,
                intArrayOf(0xFFFFFFFF.toInt(), colors.b, colors.a),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawText(number, x, y, np)
        drawKicker(c, label, x, y + 42f, semi)
    }

    private fun drawRankedRow(c: Canvas, rank: Int, title: String, sub: String, x: Float, y: Float, w: Int, bold: Typeface, semi: Typeface, regular: Typeface, colors: LiquidPrismPalette.PrismColors) {
        val badge = RectF(x, y, x + 70f, y + 70f)
        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(badge.left, badge.top, badge.right, badge.bottom, colors.a, colors.b, Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(badge, 20f, 20f, bp)
        val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = 30f
            textAlign = Paint.Align.CENTER
            color = 0xFF0B0A12.toInt()
        }
        c.drawText("0$rank", badge.centerX(), badge.centerY() + 10f, rp)
        val tx = x + 94f
        val tw = (w - 94).coerceAtLeast(100)
        drawWrapped(c, title, tx, y - 4f, tw, 34f, semi, 0xFFFFFFFF.toInt(), 1)
        drawWrapped(c, sub, tx, y + 40f, tw, 22f, regular, 0xAAFFFFFF.toInt(), 1)
    }

    private fun drawCompactRow(c: Canvas, rank: Int, label: String, x: Float, y: Float, w: Int, semi: Typeface, regular: Typeface, colors: LiquidPrismPalette.PrismColors) {
        val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = semi
            textSize = 24f
            color = colors.b
        }
        c.drawText("0$rank", x, y + 26f, rp)
        drawWrapped(c, label, x + 54f, y, (w - 54).coerceAtLeast(100), 26f, regular, 0xFFFFFFFF.toInt(), 1)
    }
}
