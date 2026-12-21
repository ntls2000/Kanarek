package com.kanarek.widget

import android.content.Context
import android.appwidget.AppWidgetManager
import android.os.SystemClock
import com.kanarek.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.kanarek.data.NewsItem
import com.kanarek.data.readBytesCapped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Network image work belongs to the refresh worker, never the launcher adapter. */
internal object WidgetImageLoader {
    private const val MAX_IMAGE_PX = 400
    private const val MAX_IMAGE_BYTES = 3 * 1024 * 1024
    private const val IMAGE_TIMEOUT_MS = 6_000
    private const val MAX_URLS = 72
    private const val PARALLEL = 6

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = mutableSetOf<Int>()
    private val attempts = android.util.LruCache<String, Long>(256)

    // The launcher can rebind long after the worker ran, or after disk eviction.
    // Retry missing backgrounds out of band and refresh the collection once per batch.
    fun repair(context: Context, id: Int, articles: List<NewsItem>) {
        if (articles.isEmpty() || id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        if (!synchronized(running) { running.add(id) }) return
        val app = context.applicationContext
        scope.launch {
            try {
                delay(250)
                val missing = articles.mapNotNull { it.imageUrl }.distinct().take(12).filter { url ->
                    val last = attempts.get("$id:$url")
                    (last == null || SystemClock.elapsedRealtime() - last >= 120_000L) &&
                        WidgetImageCache.get(app, url) == null
                }
                for (batch in missing.chunked(4)) {
                    val results = batch.map { url ->
                        async(Dispatchers.IO) {
                            attempts.put("$id:$url", SystemClock.elapsedRealtime())
                            loadBitmap(app, url) != null
                        }
                    }.awaitAll()
                    if (results.any { it } && NewsWidgetStore(app).config(id) != null) {
                        runCatching {
                            AppWidgetManager.getInstance(app).notifyAppWidgetViewDataChanged(id, R.id.news_flipper)
                        }
                    }
                }
            } finally {
                synchronized(running) { running.remove(id) }
            }
        }
    }

    suspend fun prefetch(context: Context, items: List<NewsItem>) = coroutineScope {
        val urls = items.flatMap { item ->
            listOfNotNull(item.imageUrl, faviconUrl(item.link))
        }.distinct().take(MAX_URLS)
        urls.chunked(PARALLEL).forEach { batch ->
            batch.map { url ->
                async(Dispatchers.IO) { loadBitmap(context, url) }
            }.awaitAll()
        }
    }

    fun faviconUrl(link: String): String? {
        val host = runCatching { URI(link).host?.removePrefix("www.") }.getOrNull()
        return if (host.isNullOrBlank()) null else "https://icons.duckduckgo.com/ip3/$host.ico"
    }

    private fun loadBitmap(context: Context, url: String): Bitmap? {
        WidgetImageCache.get(context, url)?.let { return it }
        return runCatching {
            val connection =
                (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = IMAGE_TIMEOUT_MS
                    readTimeout = IMAGE_TIMEOUT_MS
                    instanceFollowRedirects = true
                }
            try {
                if (connection.responseCode !in 200..299) return null
                val bytes = connection.inputStream.use { it.readBytesCapped(MAX_IMAGE_BYTES) }
                decodeScaled(bytes, MAX_IMAGE_PX)
                    ?.also { WidgetImageCache.put(context, url, it) }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    private fun decodeScaled(
        bytes: ByteArray,
        maxPx: Int,
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        var width = bounds.outWidth
        var height = bounds.outHeight
        while (width / 2 >= maxPx || height / 2 >= maxPx) {
            width /= 2
            height /= 2
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }


}
