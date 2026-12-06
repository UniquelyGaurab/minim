package com.minim.music.data.aux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class AuxLinesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun bundledAndRootAuxLinesJsonHaveAll12BucketsWith50PlusLines() {
        val assetFile = findRepoFile("app/src/main/assets/aux_lines.json")
        val rootFile = findRepoFile("aux/aux_lines.json")
        assertTrue("app/src/main/assets/aux_lines.json missing", assetFile.exists())
        assertTrue("aux/aux_lines.json missing", rootFile.exists())
        assertEquals(rootFile.readText(), assetFile.readText())

        val parsed = AuxLinesFile.parse(assetFile.readText())
        assertNotNull(parsed)
        parsed!!
        assertTrue(parsed.version >= 1)
        assertEquals("en", parsed.language)

        for (bucket in AuxBucket.entries) {
            val lines = parsed.linesFor(bucket)
            assertTrue("Bucket ${bucket.jsonKey} should have >= 50 lines, had ${lines.size}", lines.size >= 50)
            lines.forEach { line ->
                assertFalse("SSML break tag found in ${bucket.jsonKey}: $line", line.contains("<break"))
            }
        }
    }

    @Test
    fun formatterSubstitutesPlaceholdersAndFallbacks() {
        val template = "{song} by {artist} — {play_count} plays, top: {top_artist}, streak: {streak_days}, {time_vibe}"
        val filled = AuxLineFormatter.format(
            template,
            AuxPlaceholderContext(
                song = "Ranjha",
                artist = "Jasleen Royal",
                playCount = 14,
                topArtist = "Arijit Singh",
                streakDays = 9,
                hour24 = 23
            )
        )
        assertEquals("Ranjha by Jasleen Royal — 14 plays, top: Arijit Singh, streak: 9, late night", filled)

        val fallback = AuxLineFormatter.format(template, AuxPlaceholderContext(hour24 = 8))
        assertEquals("this track by this artist — a few plays, top: this artist, streak: 1, morning", fallback)
    }

    @Test
    fun pickerSkipsRecentlyUsedIdsUntilExhausted() {
        val file = AuxLinesFile(
            version = 1,
            language = "en",
            buckets = mapOf(
                AuxBucket.OPEN_GREETINGS to listOf("Line A", "Line B", "Line C")
            )
        )
        val recent = setOf("open_greetings:0", "open_greetings:1")
        val picked = AuxLineFormatter.pick(
            file = file,
            bucket = AuxBucket.OPEN_GREETINGS,
            ctx = AuxPlaceholderContext(),
            recentIds = recent,
            random = Random(42)
        )
        assertNotNull(picked)
        assertEquals("open_greetings:2", picked!!.id)
        assertEquals("Line C", picked.text)
    }

    @Test
    fun storeAcceptsNewerVersionAndRejectsOlderVersion() {
        val dir = tmp.newFolder("aux_store")
        val store = AuxLinesStore(dir)
        val v2 = """{"version":2,"language":"en","buckets":{"open_greetings":["Hi v2"]}}"""
        val v1 = """{"version":1,"language":"en","buckets":{"open_greetings":["Hi v1"]}}"""

        val savedV2 = store.saveIfValid(v2, etag = "\"v2\"", currentVersion = 1)
        assertNotNull(savedV2)
        assertEquals(2, savedV2!!.version)
        assertEquals("\"v2\"", store.savedEtag())

        val rejectedV1 = store.saveIfValid(v1, etag = "\"v1\"", currentVersion = 2)
        assertNull(rejectedV1)
        assertEquals(2, store.loadCached()!!.version)
    }

    private fun findRepoFile(relative: String): File {
        var dir: File? = File(".").absoluteFile
        repeat(5) {
            if (dir != null) {
                val candidate = File(dir, relative)
                if (candidate.exists()) return candidate
                dir = dir!!.parentFile
            }
        }
        return File(relative)
    }
}
