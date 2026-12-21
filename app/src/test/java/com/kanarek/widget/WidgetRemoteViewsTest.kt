package com.kanarek.widget

import android.app.Application
import android.graphics.Color
import android.widget.FrameLayout
import android.widget.RemoteViews
import com.kanarek.R
import com.kanarek.data.NewsItem
import com.kanarek.data.SettingsStore
import com.kanarek.data.Station
import com.kanarek.data.StationKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Guards the failure mode the launcher reports as "Can't add widget" / "Problem loading widget":
 * a RemoteViews tree that does not survive being built or inflated.
 *
 * Neither half is caught by anything else in the build. The compiler and lint see only the
 * builder calls, and an on-device smoke test of the *app* proves nothing, because the widget is
 * built in our process and inflated in the launcher's — `RemoteViews.apply` here is the same
 * call the launcher makes over there, and it rejects any view class not annotated `@RemoteView`,
 * any unresolvable resource, and any setter aimed at a missing id.
 *
 * Pinned to SDK 34 on purpose: the PendingIntent mutability rules these widgets depend on only
 * bite from API 31 up, so the test has to run well above the project's `minSdk` of 26.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetRemoteViewsTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun inflate(layoutId: Int): FrameLayout {
        val host = FrameLayout(app)
        RemoteViews(app.packageName, layoutId).apply(app, host)
        return host
    }

    private fun assertEveryWidgetLayoutInflates() {
        listOf(
            R.layout.widget,
            R.layout.widget_interval_5s,
            R.layout.widget_interval_30s,
            R.layout.widget_interval_60s,
            R.layout.widget_interval_300s,
            R.layout.widget_static,
            R.layout.widget_item_compact,
            R.layout.widget_item,
            R.layout.widget_item_expanded,
            R.layout.widget_loading,
            R.layout.player_widget_compact,
            R.layout.player_widget,
            R.layout.player_widget_expanded,
        ).forEach { layout ->
            val name = app.resources.getResourceEntryName(layout)
            assertNotNull(
                name,
                runCatching { inflate(layout) }.getOrElse { throw AssertionError(name, it) },
            )
        }
    }

    @Test
    fun `every widget layout inflates as RemoteViews`() {
        assertEveryWidgetLayoutInflates()
    }

    @Test
    @Config(sdk = [34], qualifiers = "night")
    fun `every widget layout inflates in night mode`() {
        assertEveryWidgetLayoutInflates()
    }

    @Test
    fun `widget surface is translucent`() {
        assertTrue(Color.alpha(app.getColor(R.color.widget_surface)) < 255)
    }

    @Test
    fun `news widget builds in every status, size and interval`() {
        val provider = KanarekWidgetProvider()
        (SettingsStore.INTERVAL_OPTIONS + SettingsStore.INTERVAL_OFF).forEach { interval ->
            val config =
                NewsWidgetConfig(
                    feeds = listOf("https://example.com/feed.xml"),
                    headlines = false,
                    intervalSeconds = interval,
                )
            WidgetSizeClass.entries.forEach { sizeClass ->
                listOf(null, 1_700_000_000_000L).forEach { updatedAt ->
                    assertNotNull(
                        provider.buildViews(
                            context = app,
                            appWidgetId = APP_WIDGET_ID,
                            config = config,
                            lastUpdatedMillis = updatedAt,
                            sizeClass = sizeClass,
                        ),
                    )
                }
            }
        }
    }

    @Test
    fun `widget appearance preferences persist independently`() {
        val store = NewsWidgetStore(app)
        val defaults = NewsWidgetConfig(
            feeds = listOf("https://example.com/feed.xml"),
            headlines = false,
            intervalSeconds = 15,
        )
        assertTrue(!defaults.showRefresh && !defaults.showUpdatedTime && defaults.showNavigation)
        try {
            store.saveConfig(APP_WIDGET_ID, defaults)
            assertEquals(defaults, store.config(APP_WIDGET_ID))
            val customized = defaults.copy(showRefresh = true, showUpdatedTime = true, showNavigation = false)
            store.saveConfig(APP_WIDGET_ID, customized)
            assertEquals(customized, store.config(APP_WIDGET_ID))
            val balanced = customized.copy(balancedSources = true, headlines = false)
            store.saveConfig(APP_WIDGET_ID, balanced)
            assertEquals(balanced, store.config(APP_WIDGET_ID))
            store.saveConfig(APP_WIDGET_ID, balanced.copy(balancedSources = false))
            assertEquals(customized, store.config(APP_WIDGET_ID))
        } finally {
            store.delete(APP_WIDGET_ID)
        }
    }

    @Test
    fun `last displayed news survives empty refresh but not feed changes`() {
        val store = NewsWidgetStore(app)
        val config = NewsWidgetConfig(listOf("https://example.com/feed.xml"), false, 15)
        val item = NewsItem(title = "Cached news", link = "https://example.com/article",
            summary = "Last good article", imageUrl = null, source = "Example", publishedAtMillis = null)
        val snapshot = NewsWidgetSnapshot(listOf(item), 1_700_000_000_000L)
        try {
            store.saveConfig(APP_WIDGET_ID, config)
            store.saveDisplaySnapshot(APP_WIDGET_ID, snapshot)
            assertEquals(snapshot, NewsWidgetStore(app).displaySnapshot(APP_WIDGET_ID))
            val factory = NewsRemoteViewsFactory(app, APP_WIDGET_ID)
            factory.onCreate()
            assertEquals(1, factory.getCount())
            assertNotNull(factory.getLoadingView())
            assertNotNull(factory.getViewAt(0))
            factory.onDestroy()
            store.saveDisplaySnapshot(APP_WIDGET_ID, NewsWidgetSnapshot(emptyList(), 1_700_000_001_000L))
            assertEquals(snapshot, store.displaySnapshot(APP_WIDGET_ID))
            store.saveConfig(APP_WIDGET_ID, config.copy(showRefresh = true))
            assertEquals(snapshot, store.displaySnapshot(APP_WIDGET_ID))
            store.saveConfig(APP_WIDGET_ID, config.copy(feeds = listOf("https://other.example/feed")))
            assertEquals(null, store.displaySnapshot(APP_WIDGET_ID))
        } finally {
            store.delete(APP_WIDGET_ID)
        }
    }

    @Test
    fun `news navigation builds a complete RemoteViews for both directions`() {
        val provider = KanarekWidgetProvider()
        (SettingsStore.INTERVAL_OPTIONS + SettingsStore.INTERVAL_OFF).forEach { interval ->
            val config = NewsWidgetConfig(
                feeds = listOf("https://example.com/feed.xml"),
                headlines = false,
                intervalSeconds = interval,
            )
            listOf(true, false).forEach { forward ->
                assertNotNull(provider.buildViews(
                    context = app,
                    appWidgetId = APP_WIDGET_ID,
                    config = config,
                    lastUpdatedMillis = 1_700_000_000_000L,
                    navigateForward = forward,
                ))
            }
        }
    }

    @Test
    fun `player widget builds and inflates in every state and size`() {
        val station =
            Station(
                id = "radio",
                name = "Radio Example",
                streamUrl = "https://example.com/live",
                groupTitle = "Music",
                kind = StationKind.RADIO,
            )
        val states =
            listOf(
                PlayerWidgetState(station = null, isPlaying = false),
                PlayerWidgetState(station = null, isPlaying = true),
                PlayerWidgetState(station = null, isPlaying = false, errorText = "boom"),
                PlayerWidgetState(
                    station = station,
                    isPlaying = true,
                    nowPlaying =
                        "Artist — A deliberately long track title for responsive rendering",
                ),
            )
        WidgetSizeClass.entries.forEach { sizeClass ->
            states.forEach { state ->
                val views =
                    PlayerWidgetProvider.buildViews(
                        context = app,
                        appWidgetId = APP_WIDGET_ID,
                        state = state,
                        sizeClass = sizeClass,
                    )
                assertNotNull(views.apply(app, FrameLayout(app)))
            }
        }
    }

    @Test
    fun `config activity cancels cleanly on an invalid widget id`() {
        val activity =
            Robolectric
                .buildActivity(NewsWidgetConfigActivity::class.java)
                .create()
                .get()
        assertTrue(activity.isFinishing)
    }

    private companion object {
        const val APP_WIDGET_ID = 42
    }
}
