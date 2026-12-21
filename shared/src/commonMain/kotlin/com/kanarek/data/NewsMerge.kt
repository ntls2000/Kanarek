package com.kanarek.data

/**
 * Pure merge helpers for the combined news list. No platform dependencies, so it is
 * shared between Android and future iOS clients and tested from commonTest.
 */
object NewsMerge {
    /**
     * Keep at most [cap] items per source (case-insensitive), so one high-volume
     * feed (a news wire, a chatty status feed) can't crowd everything else out of a
     * recency-sorted merge. Items with a blank source are never capped — each is
     * treated as its own source. The result is sorted newest-first; a [cap] of 0
     * (or less) returns the input sorted but otherwise untouched.
     */
    fun capPerSource(items: List<NewsItem>, cap: Int): List<NewsItem> {
        val sorted = items.sortedByDescending { it.publishedAtMillis ?: 0L }
        if (cap <= 0) return sorted
        val counts = HashMap<String, Int>()
        val out = ArrayList<NewsItem>(sorted.size)
        for (item in sorted) {
            val key = item.source.trim().lowercase()
            if (key.isEmpty()) {
                out.add(item)
                continue
            }
            val n = counts[key] ?: 0
            if (n < cap) {
                counts[key] = n + 1
                out.add(item)
            }
        }
        return out
    }

    /**
     * Alternate selected feed buckets, preserving the newest-first order INSIDE
     * each bucket. The first round gives each nonempty feed one unique article
     * before another feed gets a second turn. This operates on feed identity
     * (the caller's buckets), not on unreliable RSS channel names.
     *
     * Duplicate article links are skipped without wasting a turn. A positive
     * [cap] applies to each feed; zero means unlimited. No timestamps are changed.
     */
    fun balanceFeeds(
        feeds: List<List<NewsItem>>,
        cap: Int,
        limit: Int,
    ): List<NewsItem> {
        if (limit <= 0) return emptyList()
        val queues =
            feeds
                .map { items ->
                    items
                        .filter { it.link.isNotBlank() }
                        .sortedByDescending { it.publishedAtMillis ?: 0L }
                        .distinctBy { it.link.trim() }
                }
                .filter { it.isNotEmpty() }
                .sortedByDescending { it.first().publishedAtMillis ?: 0L }
        val positions = IntArray(queues.size)
        val counts = IntArray(queues.size)
        val seen = HashSet<String>()
        val out = ArrayList<NewsItem>()
        while (out.size < limit) {
            var added = false
            for (index in queues.indices) {
                if (cap > 0 && counts[index] >= cap) continue
                val queue = queues[index]
                while (positions[index] < queue.size) {
                    val item = queue[positions[index]++]
                    if (!seen.add(item.link.trim())) continue
                    out.add(item)
                    counts[index]++
                    added = true
                    break
                }
                if (out.size == limit) return out
            }
            if (!added) break
        }
        return out
    }
}
