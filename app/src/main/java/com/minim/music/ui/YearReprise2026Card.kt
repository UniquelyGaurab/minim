package com.minim.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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
 * Renders every shareable 1080x1920 (9:16) card for "Your 2026 Reprised" in Liquid Prism style
 * with custom minim × 2026 REPRISED branding.
 */
object YearReprise2026Card {

    const val W = 1080
    const val H = 1920
    private const val M = 84f

    suspend fun build(
        context: Context,
        artwork: ArtworkPipeline,
        data: YearReprise2026Data,
        kind: SlideKind,
        artistPhotoUrl: String?
    ): Bitmap = withContext(Dispatchers.Default) {
        val topSongUrl = data.topSongs.firstOrNull()?.let {
            StoryArt.coverCandidates(it.thumbnailUrl, it.trackId, MusicArt::big).firstOrNull()
        }
        val cover = topSongUrl?.let { runCatching { artwork.loadBitmap(it, 720) }.getOrNull() }
        val artistPhoto = artistPhotoUrl?.takeIf { it.isNotBlank() }
            ?.let { runCatching { artwork.loadBitmap(it, 480) }.getOrNull() }
        render(context, data, kind, cover, artistPhoto)
    }

    fun render(
        context: Context,
        data: YearReprise2026Data,
        kind: SlideKind,
        cover: Bitmap?,
        artistPhoto: Bitmap?
    ): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bold = LiquidPrismEmblem.font(context, R.font.poppins_bold, Typeface.DEFAULT_BOLD)
        val semi = LiquidPrismEmblem.font(context, R.font.poppins_semibold, Typeface.DEFAULT_BOLD)
        val regular = LiquidPrismEmblem.font(context, R.font.poppins_regular, Typeface.DEFAULT)

        val mood = when (kind) {
            SlideKind.LYRIC_STUCK -> LiquidPrismView.Mood.FLOW
            SlideKind.TOP_SONG_REVEAL, SlideKind.TOP_5_SONGS -> LiquidPrismView.Mood.HEAT
            SlideKind.TOP_ARTIST_REVEAL, SlideKind.TOP_5_ARTISTS -> LiquidPrismView.Mood.AWAKENING
            else -> LiquidPrismView.Mood.FINALE
        }
        drawPrismBackdrop(c, mood)

        // Header lockup
        LiquidPrismEmblem.drawBadgeLockup(c, M, 138f, 1.35f, bold, semi)

        // Frosted prism card frame
        val cardRect = RectF(M, 200f, W - M, H - 180f)
        drawGlassFrame(c, cardRect, mood)

        val innerL = cardRect.left + 64f
        val innerR = cardRect.right - 64f
        val innerW = (innerR - innerL).toInt()

        when (kind) {
            SlideKind.TOP_SONG_REVEAL -> {
                val song = data.topSongs.firstOrNull()
                drawKicker(c, "YOUR #1 SONG OF 2026", innerL, 286f, semi)
                val artRect = RectF(innerL, 330f, innerL + 640f, 330f + 640f)
                drawRoundedArt(c, cover, artRect, 36f)
                drawWrapped(c, song?.title ?: "Your Top Track", innerL, 1030f, innerW, 56f, bold, 0xFFFFFFFF.toInt(), 2)
                drawWrapped(c, song?.artist ?: "", innerL, 1185f, innerW, 34f, regular, 0xB8FFFFFF.toInt(), 1)
                drawBigStat(c, "${song?.plays ?: 0}", "PLAYS IN 2026", innerL, 1380f, bold, semi, mood)
            }
            SlideKind.TOP_5_SONGS -> {
                drawKicker(c, "TOP 5 SONGS · 2026", innerL, 286f, semi)
                var y = 370f
                for ((idx, song) in data.topSongs.take(5).withIndex()) {
                    drawRankedRow(c, idx + 1, song.title, "${song.artist} · ${song.plays} plays", innerL, y, innerW, bold, semi, regular, mood)
                    y += 220f
                }
            }
            SlideKind.TOP_ARTIST_REVEAL -> {
                val artist = data.topArtists.firstOrNull()
                drawKicker(c, "YOUR #1 ARTIST OF 2026", innerL, 286f, semi)
                val artRect = RectF(innerL, 330f, innerL + 580f, 330f + 580f)
                drawRoundedArt(c, artistPhoto ?: cover, artRect, 290f)
                drawWrapped(c, artist?.name ?: "Top Artist", innerL, 980f, innerW, 60f, bold, 0xFFFFFFFF.toInt(), 2)
                drawBigStat(c, "${artist?.plays ?: 0}", "PLAYS · ${data.topArtistStreakDays} DAYS LISTENED", innerL, 1260f, bold, semi, mood)
            }
            SlideKind.TOP_5_ARTISTS -> {
                drawKicker(c, "TOP 5 ARTISTS · 2026", innerL, 286f, semi)
                var y = 370f
                for ((idx, artist) in data.topArtists.take(5).withIndex()) {
                    drawRankedRow(c, idx + 1, artist.name, "${artist.plays} plays", innerL, y, innerW, bold, semi, regular, mood)
                    y += 220f
                }
            }
            SlideKind.LYRIC_STUCK -> {
                drawKicker(c, "THE LYRIC THAT STUCK", innerL, 286f, semi)
                val quote = data.lyricQuote.orEmpty()
                drawWrapped(c, "“$quote”", innerL, 480f, innerW, 56f, bold, 0xFFFFFFFF.toInt(), 6)
                val top = data.topSongs.firstOrNull()
                if (top != null) {
                    drawWrapped(c, "${top.title} — ${top.artist}", innerL, 1460f, innerW, 28f, semi, 0xB8FFFFFF.toInt(), 2)
                }
            }
            SlideKind.SONIC_IDENTITY -> {
                drawKicker(c, "YOUR 2026 SONIC IDENTITY", innerL, 286f, semi)
                drawWrapped(c, data.sonicTitle, innerL, 500f, innerW, 74f, bold, 0xFFFFFFFF.toInt(), 2)
                drawWrapped(c, data.sonicSubtitle, innerL, 740f, innerW, 34f, regular, 0xCCFFFFFF.toInt(), 4)
                drawBigStat(c, "${data.totalMinutes}", "MINUTES IN 2026", innerL, 1260f, bold, semi, mood)
            }
            else -> {
                // SUMMARY_POSTER (2026 Poster Finale)
                drawKicker(c, "2026 IN SOUND", innerL, 280f, semi)
                val artRect = RectF(innerL, 324f, innerL + 340f, 324f + 340f)
                drawRoundedArt(c, cover, artRect, 28f)
                val rightColX = innerL + 376f
                val rightColW = (innerR - rightColX).toInt()
                drawBigStat(c, "${data.totalMinutes}", "MINUTES LISTENED", rightColX, 460f, bold, semi, mood, size = 68f)
                drawWrapped(c, "${data.uniqueSongs} songs · ${data.uniqueArtists} artists", rightColX, 570f, rightColW, 26f, regular, 0xCCFFFFFF.toInt(), 2)

                drawKicker(c, "TOP SONGS", innerL, 740f, semi)
                var y = 790f
                for ((i, s) in data.topSongs.take(5).withIndex()) {
                    drawCompactRow(c, i + 1, "${s.title} — ${s.artist}", innerL, y, innerW, semi, regular)
                    y += 70f
                }

                drawKicker(c, "TOP ARTISTS", innerL, 1180f, semi)
                y = 1230f
                for ((i, a) in data.topArtists.take(5).withIndex()) {
                    drawCompactRow(c, i + 1, a.name, innerL, y, innerW, semi, regular)
                    y += 70f
                }

                drawKicker(c, "SONIC IDENTITY · ${data.sonicTitle.uppercase()}", innerL, 1630f, semi)
            }
        }

        // Bottom watermark
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = semi
            textSize = 24f
            letterSpacing = 0.16f
            color = 0x99FFFFFF.toInt()
        }
        c.drawText("minim.music  ·  2026 REPRISED", M, H - 96f, footPaint)
        return bmp
    }

    private fun drawPrismBackdrop(c: Canvas, mood: LiquidPrismView.Mood) {
        val w = W.toFloat()
        val h = H.toFloat()
        c.drawColor(mood.bg)
        val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h * 0.7f,
                intArrayOf(ColorUtils.setAlphaComponent(mood.a, 165), ColorUtils.setAlphaComponent(mood.b, 150)),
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
            shader = LinearGradient(
                w, h * 0.3f, 0f, h,
                intArrayOf(ColorUtils.setAlphaComponent(mood.b, 140), ColorUtils.setAlphaComponent(mood.c, 160)),
                null, Shader.TileMode.CLAMP
            )
        }
        val path2 = Path().apply {
            moveTo(-w * 0.15f, h * 0.62f)
            cubicTo(w * 0.35f, h * 0.48f, w * 0.65f, h * 0.88f, w * 1.15f, h * 0.68f)
            lineTo(w * 1.15f, h * 0.98f)
            cubicTo(w * 0.65f, h * 1.08f, w * 0.3f, h * 0.76f, -w * 0.15f, h * 0.92f)
            close()
        }
        c.drawPath(path2, p2)
    }

    private fun drawGlassFrame(c: Canvas, rect: RectF, mood: LiquidPrismView.Mood) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA0D0C16.toInt() }
        c.drawRoundRect(rect, 48f, 48f, fill)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    ColorUtils.setAlphaComponent(mood.a, 180),
                    ColorUtils.setAlphaComponent(mood.b, 180),
                    ColorUtils.setAlphaComponent(mood.c, 180)
                ),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawRoundRect(rect, 48f, 48f, stroke)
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
            textSize = 24f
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

    private fun drawBigStat(c: Canvas, number: String, label: String, x: Float, y: Float, bold: Typeface, semi: Typeface, mood: LiquidPrismView.Mood, size: Float = 112f) {
        val np = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = size
            shader = LinearGradient(
                x, y - size, x + 360f, y,
                intArrayOf(0xFFFFFFFF.toInt(), mood.b, mood.a),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawText(number, x, y, np)
        drawKicker(c, label, x, y + 48f, semi)
    }

    private fun drawRankedRow(c: Canvas, rank: Int, title: String, sub: String, x: Float, y: Float, w: Int, bold: Typeface, semi: Typeface, regular: Typeface, mood: LiquidPrismView.Mood) {
        val badge = RectF(x, y, x + 76f, y + 76f)
        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(badge.left, badge.top, badge.right, badge.bottom, mood.a, mood.b, Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(badge, 22f, 22f, bp)
        val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = 32f
            textAlign = Paint.Align.CENTER
            color = 0xFF0B0A12.toInt()
        }
        c.drawText("0$rank", badge.centerX(), badge.centerY() + 11f, rp)
        val tx = x + 104f
        val tw = (w - 104).coerceAtLeast(100)
        drawWrapped(c, title, tx, y - 4f, tw, 36f, semi, 0xFFFFFFFF.toInt(), 1)
        drawWrapped(c, sub, tx, y + 46f, tw, 24f, regular, 0xAAFFFFFF.toInt(), 1)
    }

    private fun drawCompactRow(c: Canvas, rank: Int, label: String, x: Float, y: Float, w: Int, semi: Typeface, regular: Typeface) {
        val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = semi
            textSize = 26f
            color = 0xFF22D3EE.toInt()
        }
        c.drawText("0$rank", x, y + 28f, rp)
        drawWrapped(c, label, x + 58f, y, (w - 58).coerceAtLeast(100), 28f, regular, 0xFFFFFFFF.toInt(), 1)
    }
}
