package com.kanarek.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.kanarek.R
import com.kanarek.data.Headlines
import com.kanarek.data.NewsItem
import com.kanarek.data.NewsRepository
import com.kanarek.data.SettingsStore

class NewsRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        WidgetRefreshWorker.reconcile(applicationContext)
        return NewsRemoteViewsFactory(
            context = applicationContext,
            appWidgetId =
                intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID,
                ),
        )
    }
}

internal class NewsRemoteViewsFactory(
    private val context: Context,
    private val appWidgetId: Int,
) : RemoteViewsService.RemoteViewsFactory {
    private val settings = SettingsStore(context)
    private val widgetStore = NewsWidgetStore(context)
    private var items: List<NewsItem> = emptyList()
    private var sizeClass = WidgetSizeClass.REGULAR
    private var widthDp = DEFAULT_WIDGET_WIDTH_DP
    private var showNavigation = true

    override fun onCreate() {
        // A newly bound launcher may ask for a loading view before onDataSetChanged.
        // Restore the last displayed deck immediately, without HTTP or DataStore calls.
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
            val orientation = context.resources.configuration.orientation
            sizeClass = newsWidgetSizeClass(options, orientation)
            widthDp = options.widgetWidthDp(orientation)
            val config = widgetStore.config(appWidgetId)
            if (config != null) {
                val cached = itemsForWidget(
                    shared = widgetStore.sharedSnapshot(),
                    config = config,
                    legacy = widgetStore.snapshot(appWidgetId),
                    perSourceCap = 0,
                    limit = ITEM_CAP,
                )
                items = widgetStore.displaySnapshot(appWidgetId)?.items.orEmpty().ifEmpty { cached }
                showNavigation = config.showNavigation
            }
        }
    }

    override fun onDataSetChanged() {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            items = emptyList()
            return
        }
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
        val orientation = context.resources.configuration.orientation
        sizeClass = newsWidgetSizeClass(options = options, orientation = orientation)
        widthDp = options.widgetWidthDp(orientation)
        val config = widgetStore.config(appWidgetId) ?: widgetStore.configOrMigrate(appWidgetId,
            NewsWidgetConfig(
                feeds =
                    runCatching { settings.feedsBlocking() }
                        .getOrDefault(NewsRepository.DEFAULT_FEEDS),
                headlines =
                    runCatching { settings.headlinesModeBlocking() }
                        .getOrDefault(false),
                intervalSeconds =
                    runCatching { settings.intervalSecondsBlocking() }
                        .getOrDefault(SettingsStore.DEFAULT_INTERVAL),
            ))
        val base =
            itemsForWidget(
                shared = widgetStore.sharedSnapshot(),
                config = config,
                legacy = widgetStore.snapshot(appWidgetId),
                perSourceCap = runCatching { settings.perSourceCapBlocking() }.getOrDefault(0),
                limit = ITEM_CAP,
            )
        val nextItems =
            if (config.headlines && !config.balancedSources && base.isNotEmpty()) {
                val top = runCatching { settings.topSourcesBlocking() }.getOrDefault(emptySet())
                Headlines.headlines(base, topSources = top, limit = HEADLINES_CAP)
            } else {
                base
            }
        widgetStore.runIfCurrent(appWidgetId, config) {
            val fallback = widgetStore.displaySnapshot(appWidgetId)
            items = nextItems.ifEmpty { fallback?.items.orEmpty() }
            showNavigation = config.showNavigation
            WidgetImageLoader.repair(context, appWidgetId, items)
            if (nextItems.isNotEmpty()) {
                val timestamp = widgetStore.sharedSnapshot()?.lastUpdatedMillis
                    ?: widgetStore.snapshot(appWidgetId)?.lastUpdatedMillis
                    ?: System.currentTimeMillis()
                widgetStore.saveDisplaySnapshot(appWidgetId, NewsWidgetSnapshot(nextItems, timestamp))
            }
        }
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewTypeCount(): Int = WidgetSizeClass.entries.size

    override fun getItemId(position: Int): Long =
        items
            .getOrNull(position)
            ?.link
            ?.hashCode()
            ?.toLong() ?: position.toLong()

    override fun hasStableIds(): Boolean = true

    override fun getLoadingView(): RemoteViews =
        items.firstOrNull()?.let { buildCard(it, clickable = false) }
            ?: RemoteViews(context.packageName, R.layout.widget_loading)

    override fun getViewAt(position: Int): RemoteViews {
        val item = items.getOrNull(position) ?: return getLoadingView()
        return buildCard(item, clickable = true)
    }

    private fun buildCard(item: NewsItem, clickable: Boolean): RemoteViews {
        val layoutId = newsItemLayout(sizeClass)
        return RemoteViews(context.packageName, layoutId).apply {
            setTextViewText(R.id.item_title, item.title)
            setTextViewText(R.id.item_summary, item.summary)
            setTextViewText(R.id.item_source, item.source)
            val showSummary = sizeClass != WidgetSizeClass.COMPACT && item.summary.isNotBlank()
            setViewVisibility(R.id.item_summary, if (showSummary) View.VISIBLE else View.GONE)
            if (showNavigation) clearButtonLane(showSummary, item.summary)

            val bitmap = item.imageUrl?.let { WidgetImageCache.get(context, it) }
            if (bitmap != null) {
                setImageViewBitmap(R.id.item_image, bitmap)
                setViewVisibility(R.id.item_image, View.VISIBLE)
                setViewVisibility(R.id.item_scrim, View.VISIBLE)
            } else {
                if (clickable && !item.imageUrl.isNullOrBlank()) {
                    WidgetImageLoader.repair(context, appWidgetId, listOf(item) + items)
                }
                setViewVisibility(R.id.item_image, View.GONE)
                setViewVisibility(R.id.item_scrim, View.GONE)
            }

            val favicon = WidgetImageLoader.faviconUrl(item.link)?.let { WidgetImageCache.get(context, it) }
            if (favicon != null) {
                setImageViewBitmap(R.id.item_favicon, favicon)
            } else {
                setImageViewResource(R.id.item_favicon, R.drawable.ic_rss_fallback)
            }
            setViewVisibility(R.id.item_favicon, View.VISIBLE)

            if (clickable) {
                val fillIn = Intent().apply { data = Uri.parse(item.link) }
                setOnClickFillInIntent(R.id.item_root, fillIn)
                setOnClickFillInIntent(R.id.item_open, fillIn)
                setContentDescription(R.id.item_open, item.title)
            }
        }
    }

    /**
     * Regular/expanded chrome puts prev/next buttons in the bottom corners. Pad the text that can
     * reach their lane sideways instead of reserving height, which short widgets don't have:
     * the summary, plus the title when there is no summary or it fits on one line.
     */
    private fun RemoteViews.clearButtonLane(
        showSummary: Boolean,
        summary: String,
    ) {
        // Block padding and summary text size of widget_item.xml / widget_item_expanded.xml.
        val (blockPaddingDp, summarySp) =
            when (sizeClass) {
                WidgetSizeClass.COMPACT -> return
                WidgetSizeClass.REGULAR -> 14 to 12f
                WidgetSizeClass.EXPANDED -> 18 to 14f
            }
        val res = context.resources
        val density = res.displayMetrics.density
        val laneDp = res.getDimensionPixelSize(R.dimen.widget_button_lane) / density
        val sideDp = (laneDp - blockPaddingDp).coerceAtLeast(0f)
        val side = (sideDp * density).toInt()
        val summaryWidthPx = (widthDp - 2 * (blockPaddingDp + sideDp)) * density
        // Measure with the summary's real paint: a one-line summary leaves the title's last line
        // inside the lane too.
        val summaryPaint =
            TextPaint().apply {
                textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, summarySp, res.displayMetrics)
            }
        val oneLineSummary = summaryPaint.measureText(summary) <= summaryWidthPx
        if (showSummary) setViewPadding(R.id.item_summary, side, 0, side, 0)
        if (!showSummary || oneLineSummary) setViewPadding(R.id.item_title, side, 0, side, 0)
    }

    companion object {
        private const val ITEM_CAP = 12
        private const val HEADLINES_CAP = 6
    }
}
