package com.minim.music.data.aux

import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * V8 Aux remote lines sync:
 * - Loads bundled assets/aux_lines.json immediately for 100% offline first launch.
 * - Silently syncs updates once every 24h from GitHub raw (`aux/aux_lines.json`) using ETag.
 * - Editing `aux/aux_lines.json` on GitHub updates Aux's lines for everyone without an app release.
 */
class AuxLinesStore(
    private val dir: File,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    private val cacheFile = File(dir, "aux_lines.json")
    private val metaFile = File(dir, "aux_lines.meta")

    fun loadCached(): AuxLinesFile? {
        if (!cacheFile.exists()) return null
        return try {
            AuxLinesFile.parse(cacheFile.readText())
        } catch (_: Throwable) {
            null
        }
    }

    fun isSyncDue(): Boolean {
        val last = readMeta().lastFetchMs
        return nowMs() - last >= SYNC_INTERVAL_MS
    }

    fun saveIfValid(rawJson: String, etag: String?, currentVersion: Int): AuxLinesFile? {
        val parsed = AuxLinesFile.parse(rawJson) ?: return null
        if (parsed.version < currentVersion) return null
        dir.mkdirs()
        val tmp = File(dir, "aux_lines.json.tmp")
        tmp.writeText(rawJson)
        if (!tmp.renameTo(cacheFile)) {
            cacheFile.writeText(rawJson)
            tmp.delete()
        }
        writeMeta(nowMs(), etag)
        return parsed
    }

    fun touchLastAttempt(etag: String?) {
        dir.mkdirs()
        writeMeta(nowMs(), etag)
    }

    fun savedEtag(): String? = readMeta().etag

    private data class Meta(val lastFetchMs: Long, val etag: String?)

    private fun readMeta(): Meta {
        if (!metaFile.exists()) return Meta(0L, null)
        return try {
            val lines = metaFile.readLines()
            val ts = lines.getOrNull(0)?.trim()?.toLongOrNull() ?: 0L
            val etag = lines.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            Meta(ts, etag)
        } catch (_: Throwable) {
            Meta(0L, null)
        }
    }

    private fun writeMeta(ts: Long, etag: String?) {
        try {
            metaFile.writeText("$ts\n${etag.orEmpty()}")
        } catch (_: Throwable) {
            // Non-fatal
        }
    }

    companion object {
        const val MAX_BYTES = 256 * 1024L
        const val SYNC_INTERVAL_MS = 24L * 60L * 60L * 1000L
    }
}

object AuxLinesSync {

    const val URL = "https://raw.githubusercontent.com/UniquelyGaurab/minim/main/aux/aux_lines.json"
    const val SEED_ASSET = "aux_lines.json"

    private val running = AtomicBoolean(false)
    @Volatile
    var current: AuxLinesFile = AuxLinesFile.EMPTY
        internal set

    fun run(
        dir: File,
        okHttpClient: OkHttpClient,
        seed: () -> String? = { null },
        publish: (AuxLinesFile) -> Unit = { current = it }
    ) {
        if (!running.compareAndSet(false, true)) return
        try {
            val store = AuxLinesStore(dir)
            val cached = store.loadCached()
            val seeded = seed()?.let { AuxLinesFile.parse(it) }
            val starting = when {
                cached != null && seeded != null -> if (cached.version >= seeded.version) cached else seeded
                cached != null -> cached
                else -> seeded
            }
            if (starting != null) {
                current = starting
                publish(starting)
            }

            if (!store.isSyncDue()) return

            val client = okHttpClient.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .build()

            val etag = store.savedEtag()
            val request = Request.Builder()
                .url(URL)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "application/json, text/plain, */*")
                .apply { if (!etag.isNullOrBlank()) header("If-None-Match", etag) }
                .build()

            client.newCall(request).execute().use { response ->
                when {
                    response.code == 304 -> store.touchLastAttempt(etag)
                    response.isSuccessful -> {
                        val body = response.body ?: return
                        if (body.contentLength() > AuxLinesStore.MAX_BYTES) return
                        val source = body.source()
                        source.request(AuxLinesStore.MAX_BYTES + 1L)
                        if (source.buffer.size > AuxLinesStore.MAX_BYTES) return
                        val text = source.buffer.readUtf8()
                        val updated = store.saveIfValid(text, response.header("ETag"), current.version)
                        if (updated != null) {
                            current = updated
                            publish(updated)
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Aux lines sync is strictly non-fatal
        } finally {
            running.set(false)
        }
    }
}
