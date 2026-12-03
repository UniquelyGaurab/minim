package com.minim.music.data.stats

import com.minim.music.data.local.PeriodData
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Schedule and countdown logic for "Your 2026 Reprised".
 * - Teaser appears on Dec 5, 2026 (local time)
 * - Drops on Dec 15, 2026 at 6:00 PM (18:00 local time)
 */
object Reprise2026Clock {

    const val YEAR = 2026

    enum class Phase { HIDDEN, COMING_SOON, DATE_REVEAL, LIVE_TIMER, DIVE_IN }

    enum class PreviewMode(val label: String) {
        COMING_SOON("2026 Teaser: Coming Soon (Dec 5)"),
        DATE_REVEAL("2026 Teaser: Date Reveal (Dec 10)"),
        LIVE_TIMER("2026 Teaser: Live Timer (Dec 15, 5:48 PM)"),
        THE_DROP("2026 Teaser: The Drop (8s -> Dive In)")
    }

    data class TeaserState(
        val phase: Phase,
        val badgeText: String,
        val headline: String,
        val subline: String,
        val countdown: String,
        val progress: Float,
        val msLeft: Long
    )

    fun teaserStartMs(zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDate.of(YEAR, Month.DECEMBER, 5).atStartOfDay(zone).toInstant().toEpochMilli()

    fun dropAtMs(zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDate.of(YEAR, Month.DECEMBER, 15).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()

    fun previewTimeMs(mode: PreviewMode, zone: ZoneId = ZoneId.systemDefault()): Long {
        val drop = dropAtMs(zone)
        return when (mode) {
            PreviewMode.COMING_SOON -> LocalDate.of(YEAR, Month.DECEMBER, 5).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            PreviewMode.DATE_REVEAL -> LocalDate.of(YEAR, Month.DECEMBER, 10).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            PreviewMode.LIVE_TIMER -> drop - 12L * 60_000L
            PreviewMode.THE_DROP -> drop - 8_000L
        }
    }

    fun state(now: Long, zone: ZoneId = ZoneId.systemDefault()): TeaserState {
        val start = teaserStartMs(zone)
        val drop = dropAtMs(zone)
        if (now < start) {
            return TeaserState(Phase.HIDDEN, "", "", "", "", 0f, 0L)
        }
        if (now >= drop) {
            return TeaserState(
                phase = Phase.DIVE_IN,
                badgeText = "2026 REPRISED",
                headline = "Your 2026 Reprised is here",
                subline = "Worked out on your phone. Nobody else has seen this.",
                countdown = "",
                progress = 1f,
                msLeft = 0L
            )
        }
        val left = (drop - now).coerceAtLeast(0L)
        val progress = ((now - start).toFloat() / (drop - start).toFloat()).coerceIn(0f, 1f)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val dropDate = LocalDate.of(YEAR, Month.DECEMBER, 15)
        val daysLeft = ChronoUnit.DAYS.between(today, dropDate)

        return when {
            daysLeft >= 7 -> TeaserState(
                phase = Phase.COMING_SOON,
                badgeText = "COMING SOON · 2026",
                headline = "Your 2026 is quietly rendering",
                subline = "Someone played one song way too many times. We're not naming names.",
                countdown = "Drops Dec 15 · 6:00 PM",
                progress = progress,
                msLeft = left
            )
            daysLeft >= 2 -> TeaserState(
                phase = Phase.DATE_REVEAL,
                badgeText = "DEC 15 · 6:00 PM",
                headline = "$daysLeft days until your receipts drop",
                subline = "Zero judgment (mostly). Tap for a quick peek.",
                countdown = "Dec 15 at 6:00 PM",
                progress = progress,
                msLeft = left
            )
            else -> TeaserState(
                phase = Phase.LIVE_TIMER,
                badgeText = "ALMOST HERE",
                headline = "2026 Reprised drops in",
                subline = "Your headphones already know what's coming.",
                countdown = formatTimer(left),
                progress = progress,
                msLeft = left
            )
        }
    }

    fun formatTimer(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val days = totalSec / 86400L
        val hrs = (totalSec % 86400L) / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (days > 0) {
            String.format(Locale.US, "%02dd : %02dh : %02dm : %02ds", days, hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02dh : %02dm : %02ds", hrs, mins, secs)
        }
    }

    fun tickMs(state: TeaserState): Long = when (state.phase) {
        Phase.LIVE_TIMER -> 1_000L
        Phase.COMING_SOON, Phase.DATE_REVEAL -> 60_000L
        else -> 0L
    }
}

/**
 * All read-only stats powering the 26-slide "Your 2026 Reprised" experience.
 */
data class YearReprise2026Data(
    val totalMs: Long,
    val totalMinutes: Long,
    val totalPlays: Int,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    val activeDaysCount: Int,
    val firstSong: PlayRow?,
    val topSongs: List<TopSong>,
    val topArtists: List<TopArtist>,
    val hours: LongArray,
    val peakHour: Int,
    val lateNightPct: Int,
    val weekendPct: Int,
    val dowTotals: List<Long>,
    val loudestDay: DayOfWeek?,
    val loudestDayMs: Long,
    val peakMonth: YearMonth?,
    val peakMonthMs: Long,
    val quietestMonth: YearMonth?,
    val quietestMonthMs: Long,
    val h1Ms: Long,
    val h2Ms: Long,
    val longestStreakDays: Int,
    val fermataPicksCount: Int,
    val fermataTopHit: CountedSong?,
    val driftSharePct: Int,
    val finishRatePct: Int,
    val likedSongsCount: Int,
    val lyricsViewsEstimate: Int,
    val lyricQuote: String?,
    val oneWeekObsession: TopSong?,
    val funComparison: String?,
    val sonicTitle: String,
    val sonicSubtitle: String,
    val topSongPeakMonth: YearMonth?,
    val topArtistStreakDays: Int,
    val repeatOnePeak: Pair<CountedSong, Int>? = null,
    val skippedButKept: CountedSong? = null
) {
    companion object {
        fun build(
            period: PeriodData,
            log: List<LogRow>,
            likedSongsCount: Int,
            topLyricLine: String?,
            zone: ZoneId = ZoneId.systemDefault()
        ): YearReprise2026Data {
            val plays = period.plays.sortedBy { it.playedAt }
            val stats = period.stats
            val totalMs = stats.totalMs
            val totalMinutes = (totalMs / 60_000L).coerceAtLeast(if (totalMs > 0L) 1L else 0L)
            val firstSong = plays.firstOrNull()
            val topSongs = StatsEngine.rankSongs(plays, period.listens).take(10)

            val artistMs = HashMap<String, Long>()
            val artistNameMap = HashMap<String, String>()
            val artistPlays = HashMap<String, Int>()
            for (l in period.listens) {
                val n = StatsEngine.primaryArtist(l.artist)
                val k = StatsEngine.artistKey(n)
                if (k.isNotEmpty()) {
                    artistNameMap.putIfAbsent(k, n)
                    artistMs[k] = (artistMs[k] ?: 0L) + l.ms
                }
            }
            for (p in plays) {
                val n = StatsEngine.primaryArtist(p.artist)
                val k = StatsEngine.artistKey(n)
                if (k.isNotEmpty()) {
                    artistNameMap.putIfAbsent(k, n)
                    artistPlays[k] = (artistPlays[k] ?: 0) + 1
                    if (!p.tracked) artistMs[k] = (artistMs[k] ?: 0L) + StatsEngine.estimateMs(p)
                }
            }
            val topArtists = artistPlays.entries
                .map { (k, cnt) -> TopArtist(artistNameMap[k] ?: k, artistMs[k] ?: 0L, cnt) }
                .sortedWith(compareByDescending<TopArtist> { it.plays }.thenByDescending { it.ms })
                .take(5)

            val hours = period.hours.copyOf(24)
            val peakHour = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0L } ?: 21
            val lateNightPct = (RepriseMath.lateNightShare(hours) * 100f).toInt().coerceIn(0, 100)
            val (weekendMs, weekdayMs) = RepriseMath.weekendSplit(period.dayTotals)
            val weekSum = weekendMs + weekdayMs
            val weekendPct = if (weekSum > 0L) ((weekendMs * 100L) / weekSum).toInt().coerceIn(0, 100) else 0

            val byDow = HashMap<DayOfWeek, Long>()
            var h1Ms = 0L
            var h2Ms = 0L
            val byMonth = HashMap<YearMonth, Long>()
            for ((dayKey, ms) in period.dayTotals) {
                if (ms <= 0L) continue
                val d = Days.date(dayKey)
                byDow[d.dayOfWeek] = (byDow[d.dayOfWeek] ?: 0L) + ms
                val ym = YearMonth.from(d)
                byMonth[ym] = (byMonth[ym] ?: 0L) + ms
                if (d.monthValue <= 6) h1Ms += ms else h2Ms += ms
            }
            val dowOrder = listOf(
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY
            )
            val dowTotals = dowOrder.map { byDow[it] ?: 0L }
            val loudestEntry = byDow.maxByOrNull { it.value }
            val peakMonthEntry = byMonth.maxByOrNull { it.value }
            val quietMonthEntry = byMonth.filter { it.value > 0L }.minByOrNull { it.value }

            val activeDays = period.dayTotals.filterValues { it > 0L }.keys.sorted()
            var bestStreak = 0
            var curStreak = 0
            var prevDate: LocalDate? = null
            for (k in activeDays) {
                val d = Days.date(k)
                curStreak = if (prevDate != null && ChronoUnit.DAYS.between(prevDate, d) == 1L) curStreak + 1 else 1
                if (curStreak > bestStreak) bestStreak = curStreak
                prevDate = d
            }

            val fromMs = Days.startMs(period.fromDay, zone)
            val toMs = Days.startMs(period.toDay, zone) + 86_400_000L
            val inRangeLog = log.filter { it.ts in fromMs until toMs }
            val driftEvents = inRangeLog.count { it.source == "drift" || it.source == "fermata" }
            val driftShare = if (plays.isNotEmpty()) ((driftEvents * 100f) / plays.size).toInt().coerceIn(0, 100) else 0
            val fermataHits = RepriseMath.fermataHits(log, fromMs, toMs)

            val completed = plays.count { it.listenedMs >= 45_000L }
            val finishRate = if (plays.isNotEmpty()) ((completed * 100f) / plays.size).toInt().coerceIn(0, 100) else 100

            val topId = topSongs.firstOrNull()?.trackId
            val topSongPeakMonth = if (topId != null) {
                plays.filter { it.trackId == topId }
                    .groupBy { YearMonth.from(Instant.ofEpochMilli(it.playedAt).atZone(zone).toLocalDate()) }
                    .maxByOrNull { it.value.size }?.key
            } else null

            val topArtistName = topArtists.firstOrNull()?.name
            val topArtistDays = if (topArtistName != null) {
                plays.filter { it.artist.equals(topArtistName, ignoreCase = true) }
                    .map { Days.keyOf(it.playedAt, zone) }.toSet().size
            } else 0

            val obsession = topSongs.drop(1).lastOrNull { it.plays >= 3 } ?: topSongs.lastOrNull()
            val (sonicTitle, sonicSubtitle) = derivePersona(peakHour, finishRate, driftShare, stats.artists)

            return YearReprise2026Data(
                totalMs = totalMs,
                totalMinutes = totalMinutes,
                totalPlays = plays.size.coerceAtLeast(stats.songs),
                uniqueSongs = plays.map { it.trackId }.toSet().size.coerceAtLeast(topSongs.size),
                uniqueArtists = stats.artists.coerceAtLeast(topArtists.size),
                activeDaysCount = activeDays.size,
                firstSong = firstSong,
                topSongs = topSongs,
                topArtists = topArtists,
                hours = hours,
                peakHour = peakHour,
                lateNightPct = lateNightPct,
                weekendPct = weekendPct,
                dowTotals = dowTotals,
                loudestDay = loudestEntry?.key,
                loudestDayMs = loudestEntry?.value ?: 0L,
                peakMonth = peakMonthEntry?.key,
                peakMonthMs = peakMonthEntry?.value ?: 0L,
                quietestMonth = quietMonthEntry?.key,
                quietestMonthMs = quietMonthEntry?.value ?: 0L,
                h1Ms = h1Ms,
                h2Ms = h2Ms,
                longestStreakDays = bestStreak,
                fermataPicksCount = driftEvents,
                fermataTopHit = fermataHits.firstOrNull(),
                driftSharePct = driftShare,
                finishRatePct = finishRate,
                likedSongsCount = likedSongsCount,
                lyricsViewsEstimate = (plays.size / 6).coerceAtLeast(if (topLyricLine != null) 1 else 0),
                lyricQuote = topLyricLine,
                oneWeekObsession = obsession,
                funComparison = RepriseMath.funComparison(totalMs),
                sonicTitle = sonicTitle,
                sonicSubtitle = sonicSubtitle,
                topSongPeakMonth = topSongPeakMonth,
                topArtistStreakDays = topArtistDays,
                repeatOnePeak = RepriseMath.onRepeat(plays),
                skippedButKept = RepriseMath.skippedButKept(log, fromMs, toMs, plays.map { it.trackId }.toSet())
            )
        }

        private fun derivePersona(hour: Int, finishRate: Int, driftPct: Int, artists: Int): Pair<String, String> = when {
            hour in 0..4 || hour >= 22 -> "Midnight Loyalist" to "3am you runs this whole library."
            driftPct >= 30 -> "Signal Explorer" to "You let Fermata take the wheel and it paid off."
            finishRate >= 80 -> "Deep Listener" to "Rarely a skip — you actually hear songs out."
            artists >= 40 -> "Sound Collector" to "Commitment issues? Maybe. Good taste? Definitely."
            else -> "Repeat Architect" to "When a song hits, you build an entire season around it."
        }
    }
}

/**
 * All 26 slides in fixed order for "Your 2026 Reprised", grouped into 4 Acts.
 * Zero dead slides: missing stats show witty fallback copy so every user gets all 26.
 */
object YearReprise2026Slides {

    enum class Act(val title: String) {
        THE_START("The Start"),
        SHAPE_OF_YEAR("The Shape of Your Year"),
        THE_COUNTDOWN("The Countdown"),
        WHO_YOU_ARE("Who You Are")
    }

    enum class SlideKind(
        val act: Act,
        val durationMs: Long,
        val shareable: Boolean = false,
        val isReveal: Boolean = false
    ) {
        EMBLEM_INTRO(Act.THE_START, 4_200L),
        FIRST_NOTE(Act.THE_START, 5_800L),
        TOTAL_MINUTES(Act.THE_START, 5_800L),
        PLAYS_AND_TRACKS(Act.THE_START, 5_000L),
        LISTENING_CLOCK(Act.THE_START, 6_200L),
        LOUDEST_DAY(Act.THE_START, 5_800L),

        PEAK_MONTH(Act.SHAPE_OF_YEAR, 5_600L),
        QUIETEST_MONTH(Act.SHAPE_OF_YEAR, 5_400L),
        LONGEST_STREAK(Act.SHAPE_OF_YEAR, 5_400L),
        FERMATA_DRIFT(Act.SHAPE_OF_YEAR, 5_600L),
        FINISH_RATE(Act.SHAPE_OF_YEAR, 5_400L),
        HEARTS_GIVEN(Act.SHAPE_OF_YEAR, 4_600L),
        LYRICS_MOMENTS(Act.SHAPE_OF_YEAR, 4_600L),
        LYRIC_STUCK(Act.SHAPE_OF_YEAR, 6_400L, shareable = true),

        SONGS_5_4(Act.THE_COUNTDOWN, 6_600L),
        SONGS_3_2(Act.THE_COUNTDOWN, 6_600L),
        TOP_SONG_TEASER(Act.THE_COUNTDOWN, 5_200L),
        TOP_SONG_REVEAL(Act.THE_COUNTDOWN, 7_800L, shareable = true, isReveal = true),
        TOP_5_SONGS(Act.THE_COUNTDOWN, 14_500L, shareable = true),
        ARTISTS_EXPLORED(Act.THE_COUNTDOWN, 5_400L),
        TOP_ARTIST_TEASER(Act.THE_COUNTDOWN, 5_200L),
        TOP_ARTIST_REVEAL(Act.THE_COUNTDOWN, 7_800L, shareable = true, isReveal = true),
        TOP_5_ARTISTS(Act.THE_COUNTDOWN, 8_200L, shareable = true),

        SONIC_IDENTITY(Act.WHO_YOU_ARE, 6_400L, shareable = true),
        MIXTAPE_SAVE(Act.WHO_YOU_ARE, 6_400L),
        SUMMARY_POSTER(Act.WHO_YOU_ARE, 9_500L, shareable = true)
    }

    @Suppress("UNUSED_PARAMETER")
    fun plan(data: YearReprise2026Data): List<SlideKind> = SlideKind.values().toList()

    fun monthLabel(ym: YearMonth?): String =
        ym?.month?.getDisplayName(TextStyle.FULL, Locale.ENGLISH) ?: "2026"

    fun dayLabel(dow: DayOfWeek?): String =
        dow?.getDisplayName(TextStyle.FULL, Locale.ENGLISH) ?: "Weekend"
}
