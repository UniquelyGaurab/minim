package com.minim.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.minim.music.R
import com.minim.music.data.stats.TimeFormat
import com.minim.music.data.stats.YearReprise2026Data
import com.minim.music.data.stats.YearReprise2026Slides.SlideKind

/**
 * 9:16 (1080x1920) shareable card for "Your 2026 Reprised", matching Minim's Daily/Weekly/Monthly
 * RecapCard aesthetic: solid cover-derived top band over pal.bg, WCAG-checked RecapInk colours,
 * centered editorial composition, and clean "minim" branding.
 */
object YearReprise2026Card {

    const val W = 1080
    const val H = 1920
    private const val M = 96f

    fun render(
        context: Context,
        data: YearReprise2026Data,
        kind: SlideKind,
        pal: Pal,
        covers: Map<String, Bitmap>,
        artistPhoto: Bitmap?
    ): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bold = font(context, R.font.poppins_bold, Typeface.DEFAULT_BOLD)
        val semi = font(context, R.font.poppins_semibold, Typeface.DEFAULT_BOLD)
        val medium = font(context, R.font.poppins_medium, Typeface.DEFAULT)
        val regular = font(context, R.font.poppins_regular, Typeface.DEFAULT)

        val band = RecapCard.bandColor(pal)
        val fg = RecapInk.textOn(listOf(band, pal.bg), pal.fg)
        val muted = RecapInk.readableOn(listOf(band, pal.bg), pal.muted, fg)
        val soft = ColorUtils.blendARGB(pal.bg, fg, 0.08f)
        val cx = W / 2f
        val contentW = (W - 2 * M).toInt()

        // Same two-tone solid palette as RecapCard (no blur, no Liquid Prism)
        c.drawColor(pal.bg)
        c.drawRect(0f, 0f, W.toFloat(), RecapCard.BAND_BOTTOM, Paint().apply { color = band })

        // Header matching RecapCard ("2026" left, "my year in music" right)
        drawStart(c, "2026", M, 148f, 38f, medium, fg)
        drawEnd(c, "my year in music", W - M, 148f, 30f, regular, muted)

        val topSong = data.topSongs.firstOrNull()
        val topCover = topSong?.let { covers[it.trackId] }

        when (kind) {
            SlideKind.TOP_SONG_REVEAL -> {
                drawCenter(c, "YOUR #1 SONG OF 2026", cx, 260f, 26f, semi, muted)
                val artSide = 680f
                val artRect = RectF(cx - artSide / 2f, 320f, cx + artSide / 2f, 320f + artSide)
                drawRoundedArt(c, topCover, artRect, 40f, soft)
                drawWrappedCenter(c, topSong?.title ?: "Your Top Track", cx, 1080f, contentW, 56f, bold, fg, 2)
                drawWrappedCenter(c, topSong?.artist ?: "", cx, 1230f, contentW, 34f, regular, muted, 1)
                drawCenter(c, "${topSong?.plays ?: 0} plays", cx, 1420f, 74f, bold, fg)
                drawCenter(c, "on repeat all 2026", cx, 1485f, 28f, regular, muted)
            }

            SlideKind.TOP_5_SONGS -> {
                drawCenter(c, "TOP 10 SONGS · 2026", cx, 250f, 30f, semi, fg)
                var y = 320f
                val rowH = 132f
                for ((idx, song) in data.topSongs.take(10).withIndex()) {
                    val rowRect = RectF(M, y, W - M, y + rowH - 16f)
                    c.drawRoundRect(rowRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (idx == 0) ColorUtils.blendARGB(pal.bg, fg, 0.16f) else soft
                    })
                    drawCenter(c, "${idx + 1}", M + 46f, y + 68f, 28f, bold, if (idx == 0) fg else muted)
                    val artR = RectF(M + 86f, y + 18f, M + 86f + 80f, y + 18f + 80f)
                    drawRoundedArt(c, covers[song.trackId], artR, 14f, ColorUtils.blendARGB(pal.bg, fg, 0.12f))
                    val tx = M + 190f
                    val tw = (W - M - tx - 24f).toInt()
                    drawWrappedStart(c, song.title, tx, y + 20f, tw, 30f, semi, fg, 1)
                    drawWrappedStart(c, "${song.artist} · ${song.plays} plays", tx, y + 64f, tw, 22f, regular, muted, 1)
                    y += rowH
                }
            }

            SlideKind.TOP_ARTIST_REVEAL -> {
                val artist = data.topArtists.firstOrNull()
                drawCenter(c, "YOUR #1 ARTIST OF 2026", cx, 260f, 26f, semi, muted)
                val artSide = 600f
                val artRect = RectF(cx - artSide / 2f, 330f, cx + artSide / 2f, 330f + artSide)
                drawRoundedArt(c, artistPhoto ?: topCover, artRect, artSide / 2f, soft)
                drawWrappedCenter(c, artist?.name ?: "Top Artist", cx, 1020f, contentW, 64f, bold, fg, 2)
                drawCenter(c, "${artist?.plays ?: 0} plays", cx, 1260f, 72f, bold, fg)
                drawCenter(c, "across ${data.topArtistStreakDays} days in 2026", cx, 1325f, 28f, regular, muted)
            }

            SlideKind.TOP_5_ARTISTS -> {
                drawCenter(c, "TOP 5 ARTISTS · 2026", cx, 270f, 30f, semi, fg)
                var y = 370f
                for ((idx, artist) in data.topArtists.take(5).withIndex()) {
                    val rowRect = RectF(M, y, W - M, y + 170f)
                    c.drawRoundRect(rowRect, 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (idx == 0) ColorUtils.blendARGB(pal.bg, fg, 0.16f) else soft
                    })
                    drawCenter(c, "0${idx + 1}", M + 72f, y + 98f, 38f, bold, if (idx == 0) fg else muted)
                    drawWrappedStart(c, artist.name, M + 152f, y + 40f, contentW - 180, 40f, bold, fg, 1)
                    drawWrappedStart(c, "${artist.plays} plays · ${TimeFormat.reprise(artist.ms)}", M + 152f, y + 102f, contentW - 180, 26f, regular, muted, 1)
                    y += 206f
                }
            }

            SlideKind.LYRIC_STUCK -> {
                drawCenter(c, "THE LYRIC THAT STUCK", cx, 320f, 28f, semi, muted)
                val quote = data.lyricQuote ?: "Still humming it in your head."
                val box = RectF(M, 420f, W - M, 1260f)
                c.drawRoundRect(box, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = soft })
                drawWrappedCenter(c, "“$quote”", cx, 640f, contentW - 96, 54f, bold, fg, 6)
                if (topSong != null) {
                    drawWrappedCenter(c, "${topSong.title} — ${topSong.artist}", cx, 1360f, contentW, 30f, semi, muted, 2)
                }
            }

            SlideKind.SONIC_IDENTITY -> {
                drawCenter(c, "YOUR 2026 PERSONA", cx, 340f, 28f, semi, muted)
                drawWrappedCenter(c, data.sonicTitle, cx, 520f, contentW, 74f, bold, fg, 2)
                drawWrappedCenter(c, data.sonicSubtitle, cx, 780f, contentW - 60, 36f, regular, muted, 4)
                drawCenter(c, TimeFormat.reprise(data.totalMs), cx, 1240f, 76f, bold, fg)
                drawCenter(c, "${data.uniqueSongs} songs · ${data.uniqueArtists} artists", cx, 1315f, 30f, regular, muted)
            }

            else -> {
                // SUMMARY_POSTER (Year in one card, matching RecapCard's clean hierarchy)
                val artSide = 520f
                val artRect = RectF(cx - artSide / 2f, 230f, cx + artSide / 2f, 230f + artSide)
                drawRoundedArt(c, topCover, artRect, 36f, soft)

                drawCenter(c, TimeFormat.reprise(data.totalMs), cx, 860f, 78f, bold, fg)
                drawCenter(c, "${data.totalPlays} plays · ${data.uniqueSongs} songs · ${data.uniqueArtists} artists", cx, 922f, 26f, regular, muted)

                drawCenter(c, "TOP SONGS", cx, 1020f, 22f, semi, muted)
                var y = 1054f
                for ((i, s) in data.topSongs.take(5).withIndex()) {
                    drawWrappedCenter(c, "${i + 1}. ${s.title} — ${s.artist}", cx, y, contentW, 28f, if (i == 0) semi else regular, if (i == 0) fg else muted, 1)
                    y += 52f
                }

                drawCenter(c, "TOP ARTISTS", cx, 1365f, 22f, semi, muted)
                y = 1398f
                for ((i, a) in data.topArtists.take(3).withIndex()) {
                    drawWrappedCenter(c, "${i + 1}. ${a.name}", cx, y, contentW, 28f, if (i == 0) semi else regular, if (i == 0) fg else muted, 1)
                    y += 48f
                }

                drawCenter(c, data.sonicTitle, cx, 1620f, 34f, bold, fg)
            }
        }

        // Bottom Minim branding matching RecapCard
        drawCenter(c, "minim  ·  2026 reprised", cx, H - 96f, 28f, semi, muted)
        return bmp
    }

    private fun drawRoundedArt(c: Canvas, bmp: Bitmap?, rect: RectF, radius: Float, fallbackColor: Int) {
        val save = c.save()
        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        c.clipPath(clip)
        if (bmp != null) {
            val side = minOf(bmp.width, bmp.height)
            val src = Rect((bmp.width - side) / 2, (bmp.height - side) / 2, (bmp.width + side) / 2, (bmp.height + side) / 2)
            c.drawBitmap(bmp, src, rect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        } else {
            c.drawRect(rect, Paint().apply { color = fallbackColor })
        }
        c.restoreToCount(save)
    }

    private fun drawStart(c: Canvas, text: String, x: Float, y: Float, size: Float, tf: Typeface, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color }
        c.drawText(text, x, y, p)
    }

    private fun drawEnd(c: Canvas, text: String, x: Float, y: Float, size: Float, tf: Typeface, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color; textAlign = Paint.Align.RIGHT }
        c.drawText(text, x, y, p)
    }

    private fun drawCenter(c: Canvas, text: String, cx: Float, y: Float, size: Float, tf: Typeface, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color; textAlign = Paint.Align.CENTER }
        c.drawText(text, cx, y, p)
    }

    private fun drawWrappedCenter(c: Canvas, text: String, cx: Float, y: Float, width: Int, size: Float, tf: Typeface, color: Int, maxLines: Int) {
        if (text.isBlank()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width.coerceAtLeast(100))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        c.save()
        c.translate(cx - width / 2f, y)
        layout.draw(c)
        c.restore()
    }

    private fun drawWrappedStart(c: Canvas, text: String, x: Float, y: Float, width: Int, size: Float, tf: Typeface, color: Int, maxLines: Int) {
        if (text.isBlank()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color }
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

    private fun font(context: Context, resId: Int, fallback: Typeface): Typeface =
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: fallback
}
