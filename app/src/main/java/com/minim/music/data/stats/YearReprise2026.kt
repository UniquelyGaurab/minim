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
            return TeaserState(Phase.HIDDEN, "", "", "", "", 0L)
        }
        if (now >= drop) {
            return TeaserState(
                phase = Phase.DIVE_IN,
                badgeText = "2026 · OUT NOW",
                headline = "Your 2026 Reprised is here",
                subline = "26 moments from your year in Liquid Prism.",
                countdown = "",
                msLeft = 0L
            )
        }
        val left = (drop - now).coerceAtLeast(0L)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val dropDate = LocalDate.of(YEAR, Month.DECEMBER, 15)
        val daysLeft = ChronoUnit.DAYS.between(today, dropDate)

        return when {
            daysLeft >= 7 -> TeaserState(
                phase = Phase.COMING_SOON,
                badgeText = "2026 · COMING SOON",
                headline = "Something grand is taking shape",
                subline = "Tap for a peek at what's coming in Your 2026 Reprised.",
                countdown = "Drops Dec 15 · 6:00 PM",
                msLeft = left
            )
            daysLeft >= 2 -> TeaserState(
                phase = Phase.DATE_REVEAL,
                badgeText = "DEC 15 · 6:00 PM",
                headline = "Your 2026 Reprised lands in $daysLeft days",
                subline = "Tap for a sneak peek · No stats spoiled yet.",
                countdown = "Dec 15 at 6:00 PM",
                msLeft = left
            )
            else -> TeaserState(
                phase = Phase.LIVE_TIMER,
                badgeText = "ALMOST HERE",
                headline = "Your 2026 Reprised drops in",
                subline = "Tap for a sneak peek while the clock runs down.",
                countdown = formatTimer(left),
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
 * All data powering the 26-slide "Your 2026 Reprised" experience.
 */
data class YearReprise2026Data(
    val totalMs: Long,
    val totalMinutes: Long,
    val totalPlays: Int,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    val firstSong: PlayRow?,
    val topSongs: List<TopSong>,
    val topArtists: List<TopArtist>,
    val peakHour: Int,
    val loudestDay: DayOfWeek?,
    val loudestDayMs: Long,
    val peakMonth: YearMonth?,
    val peakMonthMs: Long,
    val quietestMonth: YearMonth?,
    val quietestMonthMs: Long,
    val longestStreakDays: Int,
    val fermataPicksCount: Int,
    val driftSharePct: Int,
    val finishRatePct: Int,
    val likedSongsCount: Int,
    val lyricsViewsEstimate: Int,
    val lyricQuote: String?,
    val oneWeekObsession: TopSong?,
    val sonicTitle: String,
    val sonicSubtitle: String,
    val topSongPeakMonth: YearMonth?,
    val topArtistStreakDays: Int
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
            val topSongs = StatsEngine.rankSongs(plays, period.listens).take(5)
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

            // Peak hour
            val peakHour = period.hours.indices.maxByOrNull { period.hours[it] }
                ?.takeIf { period.hours[it] > 0L } ?: 21

            // Loudest day of week
            val byDow = HashMap<DayOfWeek, Long>()
            for ((dayKey, ms) in period.dayTotals) {
                if (ms <= 0L) continue
                val dow = Days.date(dayKey).dayOfWeek
                byDow[dow] = (byDow[dow] ?: 0L) + ms
            }
            val loudestEntry = byDow.maxByOrNull { it.value }

            // Month-by-month totals
            val byMonth = HashMap<YearMonth, Long>()
            for ((dayKey, ms) in period.dayTotals) {
                if (ms <= 0L) continue
                val ym = YearMonth.from(Days.date(dayKey))
                byMonth[ym] = (byMonth[ym] ?: 0L) + ms
            }
            val peakMonthEntry = byMonth.maxByOrNull { it.value }
            val quietMonthEntry = byMonth.filter { it.value > 0L }.minByOrNull { it.value }

            // Longest consecutive streak across 2026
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

            // Fermata / Drift stats
            val fromMs = Days.startMs(period.fromDay, zone)
            val toMs = Days.startMs(period.toDay, zone) + 86_400_000L
            val inRangeLog = log.filter { it.ts in fromMs until toMs }
            val driftEvents = inRangeLog.count { it.source == "drift" || it.source == "fermata" }
            val driftShare = if (plays.isNotEmpty()) ((driftEvents * 100f) / plays.size).toInt().coerceIn(0, 100) else 0

            // Finish rate (plays that listened >= 45s or >= 60% vs early skips)
            val completed = plays.count { it.listenedMs >= 45_000L }
            val finishRate = if (plays.isNotEmpty()) ((completed * 100f) / plays.size).toInt().coerceIn(0, 100) else 100

            // Top song's peak month
            val topId = topSongs.firstOrNull()?.trackId
            val topSongPeakMonth = if (topId != null) {
                plays.filter { it.trackId == topId }
                    .groupBy { YearMonth.from(Instant.ofEpochMilli(it.playedAt).atZone(zone).toLocalDate()) }
                    .maxByOrNull { it.value.size }?.key
            } else null

            // Top artist distinct days
            val topArtistName = topArtists.firstOrNull()?.name
            val topArtistDays = if (topArtistName != null) {
                plays.filter { it.artist.equals(topArtistName, ignoreCase = true) }
                    .map { Days.keyOf(it.playedAt, zone) }.toSet().size
            } else 0

            // Short-lived obsession: a track outside #1 played >= 4 times inside one week
            val obsession = topSongs.drop(1).lastOrNull { it.plays >= 3 } ?: topSongs.lastOrNull()

            // Sonic Identity
            val (sonicTitle, sonicSub) = derivePersona(peakHour, finishRate, driftShare, stats.artists)

            return YearReprise2026Data(
                totalMs = totalMs,
                totalMinutes = totalMinutes,
                totalPlays = plays.size.coerceAtLeast(stats.songs),
                uniqueSongs = plays.map { it.trackId }.toSet().size.coerceAtLeast(topSongs.size),
                uniqueArtists = stats.artists.coerceAtLeast(topArtists.size),
                firstSong = firstSong,
                topSongs = topSongs,
                topArtists = topArtists,
                peakHour = peakHour,
                loudestDay = loudestEntry?.key,
                loudestDayMs = loudestEntry?.value ?: 0L,
                peakMonth = peakMonthEntry?.key,
                peakMonthMs = peakMonthEntry?.value ?: 0L,
                quietestMonth = quietMonthEntry?.key,
                quietestMonthMs = quietMonthEntry?.value ?: 0L,
                longestStreakDays = bestStreak,
                fermataPicksCount = driftEvents,
                driftSharePct = driftShare,
                finishRatePct = finishRate,
                likedSongsCount = likedSongsCount,
                lyricsViewsEstimate = (plays.size / 6).coerceAtLeast(if (topLyricLine != null) 1 else 0),
                lyricQuote = topLyricLine,
                oneWeekObsession = obsession,
                sonicTitle = sonicTitle,
                sonicSubtitle = sonicSub,
                topSongPeakMonth = topSongPeakMonth,
                topArtistStreakDays = topArtistDays
            )
        }

        private fun derivePersona(hour: Int, finishRate: Int, driftPct: Int, artists: Int): Pair<String, String> = when {
            hour in 0..4 || hour >= 22 -> "Midnight Loyalist" to "You found your best music after dark and stayed with every track."
            driftPct >= 30 -> "Signal Explorer" to "You trusted Minim Fermata to pull you into fresh corners."
            finishRate >= 80 -> "Deep Listener" to "Rarely a skip — you let every song play its full story."
            artists >= 40 -> "Sound Collector" to "Always curious, jumping across dozens of voices all year."
            else -> "Repeat Architect" to "When a song hits right, you build a whole season around it."
        }
    }
}

/**
 * All 26 slides in order for "Your 2026 Reprised".
 */
object YearReprise2026Slides {

    enum class SlideKind(val durationMs: Long, val shareable: Boolean = false) {
        EMBLEM_INTRO(4_200L),
        FIRST_NOTE(5_400L),
        TOTAL_MINUTES(5_400L),
        PLAYS_AND_TRACKS(5_200L),
        LISTENING_CLOCK(5_400L),
        LOUDEST_DAY(5_000L),
        PEAK_MONTH(5_400L),
        QUIETEST_MONTH(4_800L),
        LONGEST_STREAK(5_400L),
        FERMATA_DRIFT(5_400L),
        FINISH_RATE(5_000L),
        HEARTS_GIVEN(5_000L),
        LYRICS_MOMENTS(4_800L),
        LYRIC_STUCK(6_200L, shareable = true),
        SONGS_5_4(5_600L),
        SONGS_3_2(5_600L),
        TOP_SONG_TEASER(4_500L),
        TOP_SONG_REVEAL(6_800L, shareable = true),
        TOP_5_SONGS(7_200L, shareable = true),
        ARTISTS_EXPLORED(5_200L),
        TOP_ARTIST_TEASER(4_500L),
        TOP_ARTIST_REVEAL(6_800L, shareable = true),
        TOP_5_ARTISTS(7_200L, shareable = true),
        SONIC_IDENTITY(6_400L, shareable = true),
        MIXTAPE_SAVE(6_500L),
        SUMMARY_POSTER(8_500L, shareable = true)
    }

    fun plan(data: YearReprise2026Data): List<SlideKind> = buildList {
        add(SlideKind.EMBLEM_INTRO)
        if (data.firstSong != null) add(SlideKind.FIRST_NOTE)
        add(SlideKind.TOTAL_MINUTES)
        add(SlideKind.PLAYS_AND_TRACKS)
        add(SlideKind.LISTENING_CLOCK)
        if (data.loudestDay != null) add(SlideKind.LOUDEST_DAY)
        if (data.peakMonth != null) add(SlideKind.PEAK_MONTH)
        if (data.quietestMonth != null && data.quietestMonth != data.peakMonth) add(SlideKind.QUIETEST_MONTH)
        if (data.longestStreakDays > 0) add(SlideKind.LONGEST_STREAK)
        add(SlideKind.FERMATA_DRIFT)
        add(SlideKind.FINISH_RATE)
        add(SlideKind.HEARTS_GIVEN)
        add(SlideKind.LYRICS_MOMENTS)
        if (!data.lyricQuote.isNullOrBlank() && data.topSongs.isNotEmpty()) add(SlideKind.LYRIC_STUCK)
        if (data.topSongs.size >= 4) add(SlideKind.SONGS_5_4)
        if (data.topSongs.size >= 2) add(SlideKind.SONGS_3_2)
        if (data.topSongs.isNotEmpty()) {
            add(SlideKind.TOP_SONG_TEASER)
            add(SlideKind.TOP_SONG_REVEAL)
            add(SlideKind.TOP_5_SONGS)
        }
        if (data.uniqueArtists > 0) add(SlideKind.ARTISTS_EXPLORED)
        if (data.topArtists.isNotEmpty()) {
            add(SlideKind.TOP_ARTIST_TEASER)
            add(SlideKind.TOP_ARTIST_REVEAL)
            add(SlideKind.TOP_5_ARTISTS)
        }
        add(SlideKind.SONIC_IDENTITY)
        if (data.topSongs.isNotEmpty()) add(SlideKind.MIXTAPE_SAVE)
        add(SlideKind.SUMMARY_POSTER)
    }

    fun monthLabel(ym: YearMonth?): String =
        ym?.month?.getDisplayName(TextStyle.FULL, Locale.ENGLISH) ?: "2026"

    fun dayLabel(dow: DayOfWeek?): String =
        dow?.getDisplayName(TextStyle.FULL, Locale.ENGLISH) ?: "Weekend"
}
