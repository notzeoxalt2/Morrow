package com.nuvio.app.features.streams

import com.nuvio.app.features.watchprogress.WatchProgressClock

internal expect object ProviderHealthStorage {
    fun loadPayload(): String?
    fun savePayload(payload: String)
}

/**
 * Per-device provider score. A provider that is *blocked* here (region, Cloudflare, refused
 * connections, HTTP errors) on several different titles in a row moves to the back of the queue
 * and stops taking a first-batch slot. "No streams for this title" and timeouts on a busy device
 * are normal and never count: counting them pushed good providers (Castle, HDHub4u, Bingr...) out
 * of the first batch, so they only showed up on a second try. One success puts a provider straight
 * back; a demotion also expires after 3 days so blocked providers get re-tried.
 */
internal object ProviderHealth {
    /** Blocked on this many different titles in a row: demoted. */
    private const val DEMOTE_AFTER_MISSES = 3
    private const val DEMOTION_TTL_MS = 3L * 24 * 60 * 60 * 1000
    private const val DEMOTED_PRIORITY_BONUS = 850

    /** Scores written by older builds counted empty answers and timeouts; they are discarded. */
    private const val PAYLOAD_VERSION = "v2"

    private data class Entry(val misses: Int, val lastMissAt: Long, val lastTitle: String)

    private val entries: MutableMap<String, Entry> by lazy { load() }

    fun priorityPenalty(providerKey: String): Int {
        val e = entries[providerKey] ?: return 0
        val now = WatchProgressClock.nowEpochMs()
        return if (e.misses >= DEMOTE_AFTER_MISSES && now - e.lastMissAt < DEMOTION_TTL_MS) DEMOTED_PRIORITY_BONUS else 0
    }

    /** [titleKey] identifies the title/episode so repeated misses on one title only count once. */
    fun record(providerKey: String, titleKey: String, found: Boolean, error: String? = null) {
        runCatching {
            val previous = entries[providerKey]
            val next = when {
                found -> null
                !looksBlocked(error) -> return
                previous?.lastTitle == titleKey -> return
                else -> Entry((previous?.misses ?: 0) + 1, WatchProgressClock.nowEpochMs(), titleKey)
            }
            if (next == null) { if (entries.remove(providerKey) == null) return } else entries[providerKey] = next
            ProviderHealthStorage.savePayload(
                PAYLOAD_VERSION + "\n" +
                    entries.entries.joinToString("\n") { (k, v) -> "$k\t${v.misses}\t${v.lastMissAt}\t${v.lastTitle}" },
            )
        }
    }

    /** Only errors that mean "this site doesn't work from here" count against a provider. */
    internal fun looksBlocked(error: String?): Boolean {
        val e = error?.lowercase()?.takeIf { it.isNotBlank() } ?: return false
        if (NOT_A_BLOCK.any { it in e }) return false
        return BLOCK_SIGNS.any { it in e }
    }

    private val NOT_A_BLOCK = listOf("no stream", "not found", "timed out", "timeout", "cancel", "paused")
    private val BLOCK_SIGNS = listOf(
        "403", "406", "429", "451", "502", "503", "520", "521", "522", "523", "525", "526",
        "forbidden", "cloudflare", "blocked", "captcha", "refused", "unknownhost", "unable to resolve",
        "ssl", "certificate", "handshake", "unreachable", "not available in your",
    )

    private fun load(): MutableMap<String, Entry> = runCatching {
        val lines = ProviderHealthStorage.loadPayload().orEmpty().lines()
        if (lines.firstOrNull()?.trim() != PAYLOAD_VERSION) return@runCatching mutableMapOf<String, Entry>()
        lines.drop(1).mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 4) null
            else parts[0] to Entry(parts[1].toIntOrNull() ?: 0, parts[2].toLongOrNull() ?: 0L, parts[3])
        }.toMap(mutableMapOf())
    }.getOrDefault(mutableMapOf())
}
