package com.nuvio.app.features.streams

import com.nuvio.app.features.watchprogress.WatchProgressClock

internal expect object ProviderHealthStorage {
    fun loadPayload(): String?
    fun savePayload(payload: String)
}

/**
 * Per-device provider score. A provider that finds nothing (or fails) for several different titles
 * in a row is probably blocked here (region / Cloudflare), so it moves to the back of the queue and
 * stops taking a first-batch slot. One success puts it straight back; a demotion also expires after
 * 3 days so blocked providers get re-tried.
 */
internal object ProviderHealth {
    /** Failures (errors, blocks, timeouts) add 2, empty answers add 1; demoted at this score. */
    private const val DEMOTE_AFTER_MISSES = 6
    private const val DEMOTION_TTL_MS = 3L * 24 * 60 * 60 * 1000
    private const val DEMOTED_PRIORITY_BONUS = 850

    private data class Entry(val misses: Int, val lastMissAt: Long, val lastTitle: String)

    private val entries: MutableMap<String, Entry> by lazy { load() }

    fun priorityPenalty(providerKey: String): Int {
        val e = entries[providerKey] ?: return 0
        val now = WatchProgressClock.nowEpochMs()
        return if (e.misses >= DEMOTE_AFTER_MISSES && now - e.lastMissAt < DEMOTION_TTL_MS) DEMOTED_PRIORITY_BONUS else 0
    }

    /** [titleKey] identifies the title/episode so repeated misses on one title only count once. */
    fun record(providerKey: String, titleKey: String, found: Boolean, failed: Boolean = false) {
        runCatching {
            val previous = entries[providerKey]
            val next = when {
                found -> null
                previous?.lastTitle == titleKey -> return
                else -> Entry((previous?.misses ?: 0) + if (failed) 2 else 1, WatchProgressClock.nowEpochMs(), titleKey)
            }
            if (next == null) { if (entries.remove(providerKey) == null) return } else entries[providerKey] = next
            ProviderHealthStorage.savePayload(
                entries.entries.joinToString("\n") { (k, v) -> "$k\t${v.misses}\t${v.lastMissAt}\t${v.lastTitle}" },
            )
        }
    }

    private fun load(): MutableMap<String, Entry> = runCatching {
        ProviderHealthStorage.loadPayload().orEmpty().lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 4) null
            else parts[0] to Entry(parts[1].toIntOrNull() ?: 0, parts[2].toLongOrNull() ?: 0L, parts[3])
        }.toMap(mutableMapOf())
    }.getOrDefault(mutableMapOf())
}
