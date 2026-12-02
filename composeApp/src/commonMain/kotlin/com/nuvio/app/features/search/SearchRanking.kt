package com.nuvio.app.features.search

import com.nuvio.app.features.home.MetaPreview

/** Rank relevant display titles without changing the IDs used to resolve streams. */
internal fun <T> rankSearchResults(
    items: List<T>,
    query: String,
    weight: (T) -> Double = { 0.0 },
    title: (T) -> String,
): List<T> {
    val wanted = normalizedSearchTitle(query)
    if (wanted.isEmpty()) return items
    val words = wanted.split(' ')
    val compactWanted = wanted.replace(" ", "")
    fun score(item: T): Int? {
        val candidate = normalizedSearchTitle(title(item))
        val tokens = candidate.split(' ')
        return when {
            candidate == wanted -> 0
            candidate.replace(" ", "") == wanted.replace(" ", "") -> 1
            candidate.startsWith("$wanted ") -> 2
            candidate.replace(" ", "").contains(compactWanted) -> 3
            words.all { it in tokens } -> 4
            candidate.contains(wanted) -> 5
            else -> null
        }
    }
    // Within a match tier, the title people mean (popular, widely rated) comes first.
    return items.mapNotNull { item -> score(item)?.let { it to item } }
        .sortedWith(compareBy<Pair<Int, T>> { it.first }.thenByDescending { weight(it.second) })
        .map { it.second }
}

internal fun MetaPreview.hasSearchArtwork(): Boolean =
    !poster.isNullOrBlank() || !banner.isNullOrBlank()

private fun normalizedSearchTitle(value: String): String = value.lowercase()
    .replace('&', ' ')
    .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
    .trim()

/** Popularity + vote weight for ranking ties (log-scaled so huge counts don't dominate). */
internal fun MetaPreview.searchWeight(): Double {
    val pop = popularity ?: 0.0
    val votes = (voteCount ?: 0).toDouble()
    val rating = imdbRating?.toDoubleOrNull() ?: 0.0
    return kotlin.math.ln(pop + 1.0) * 2.0 + kotlin.math.ln(votes + 1.0) + rating * 0.15
}

/** Match tier of one title for a query (0 = exact); null when it doesn't match. */
internal fun searchMatchTier(title: String, query: String): Int? {
    val ranked = rankSearchResults(listOf(title), query) { it }
    if (ranked.isEmpty()) return null
    val wanted = normalizedSearchTitle(query)
    val candidate = normalizedSearchTitle(title)
    return when {
        candidate == wanted -> 0
        candidate.replace(" ", "") == wanted.replace(" ", "") -> 1
        candidate.startsWith("$wanted ") -> 2
        else -> 3
    }
}
