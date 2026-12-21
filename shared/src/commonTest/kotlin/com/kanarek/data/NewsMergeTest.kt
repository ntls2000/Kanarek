package com.kanarek.data

import kotlin.test.Test
import kotlin.test.assertEquals

class NewsMergeTest {
    private fun item(source: String, ms: Long) =
        NewsItem(
            title = "$source@$ms",
            link = "https://example.com/$source/$ms",
            summary = "",
            imageUrl = null,
            source = source,
            publishedAtMillis = ms,
        )

    @Test
    fun capKeepsNewestPerSource() {
        val items =
            listOf(
                item("PAP", 100), item("PAP", 90), item("PAP", 80), item("PAP", 70),
                item("Reuters", 95), item("Reuters", 60),
            )
        val out = NewsMerge.capPerSource(items, 2)
        assertEquals(listOf(100L, 95L, 90L, 60L), out.map { it.publishedAtMillis })
    }

    @Test
    fun capZeroReturnsAllSortedByRecency() {
        val items = listOf(item("A", 1), item("B", 3), item("A", 2))
        val out = NewsMerge.capPerSource(items, 0)
        assertEquals(listOf(3L, 2L, 1L), out.map { it.publishedAtMillis })
    }

    @Test
    fun blankSourceItemsAreNeverCapped() {
        val items = listOf(item("", 5), item("", 4), item("", 3), item("PAP", 6), item("PAP", 2))
        val out = NewsMerge.capPerSource(items, 1)
        assertEquals(listOf(6L, 5L, 4L, 3L), out.map { it.publishedAtMillis })
    }

    @Test
    fun sourceMatchIsCaseInsensitive() {
        val items = listOf(item("PAP", 3), item("pap", 2), item("Pap", 1))
        val out = NewsMerge.capPerSource(items, 1)
        assertEquals(listOf(3L), out.map { it.publishedAtMillis })
    }

    @Test
    fun balancedRotationIncludesOlderTrackerBeforeMoreNews() {
        val news = (100L downTo 89L).map { item("News", it) }
        val regional = (88L downTo 77L).map { item("Regional", it) }
        val tracker = listOf(item("Tracker", 10), item("Tracker", 5))
        val out = NewsMerge.balanceFeeds(listOf(news, regional, tracker), cap = 0, limit = 12)
        assertEquals(listOf("News", "Regional", "Tracker", "News", "Regional", "Tracker"),
            out.take(6).map { it.source })
        assertEquals(listOf(10L, 5L), out.filter { it.source == "Tracker" }.map { it.publishedAtMillis })
        assertEquals(12, out.size)
    }

    @Test
    fun balanceUsesFeedBucketsAndSkipsDuplicateLinksWithoutLosingTurn() {
        val a = item("same title", 100)
        val b = item("same title", 20)
        val c = item("same title", 10)
        val more = item("same title", 90)
        val out = NewsMerge.balanceFeeds(
            listOf(listOf(a, more), listOf(a.copy(link = " ${a.link} "), b, c)),
            cap = 0,
            limit = 4,
        )
        assertEquals(listOf(a, b, more, c), out)
    }

    @Test
    fun balancedCapAndEmptyBucketsAreRespected() {
        val a = listOf(item("A", 4), item("A", 2), item("A", 1))
        val b = listOf(item("B", 3), item("B", 0))
        assertEquals(listOf(a[0], b[0], a[1], b[1]),
            NewsMerge.balanceFeeds(listOf(a, emptyList(), b), cap = 2, limit = 12))
        assertEquals(emptyList(), NewsMerge.balanceFeeds(listOf(a, b), cap = 0, limit = 0))
        assertEquals(emptyList(), NewsMerge.balanceFeeds(emptyList(), cap = 0, limit = 12))
    }

    @Test
    fun balancedModeSortsEachFeedAndHonorsDisplayLimit() {
        val a = listOf(item("A", 2), item("A", 4))
        val b = listOf(item("B", 1), item("B", 3))
        assertEquals(listOf(a[1], b[1], a[0]),
            NewsMerge.balanceFeeds(listOf(a, b), cap = 0, limit = 3))
    }
}
