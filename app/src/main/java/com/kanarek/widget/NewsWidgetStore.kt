package com.kanarek.widget

import android.content.Context

/** Widget configuration, legacy snapshots, and the shared feed cache. */
internal class NewsWidgetStore(
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun config(appWidgetId: Int): NewsWidgetConfig? =
        synchronized(LOCK) {
            if (!preferences.getBoolean(key(appWidgetId, CONFIGURED), false)) {
                return@synchronized null
            }
            val feeds =
                preferences
                    .getString(key(appWidgetId, FEEDS), null)
                    .orEmpty()
                    .lineSequence()
                    .toList()
            NewsWidgetConfig(
                feeds = feeds,
                headlines = preferences.getBoolean(key(appWidgetId, HEADLINES), false),
                intervalSeconds =
                    preferences.getInt(
                        key(appWidgetId, INTERVAL),
                        com.kanarek.data.SettingsStore.DEFAULT_INTERVAL,
                    ),
                showRefresh = preferences.getBoolean(key(appWidgetId, SHOW_REFRESH), false),
                showUpdatedTime = preferences.getBoolean(key(appWidgetId, SHOW_UPDATED_TIME), false),
                showNavigation = preferences.getBoolean(key(appWidgetId, SHOW_NAVIGATION), true),
                balancedSources = preferences.getBoolean(key(appWidgetId, BALANCED_SOURCES), false),
            )
        }

    fun configOrMigrate(
        appWidgetId: Int,
        global: NewsWidgetConfig,
    ): NewsWidgetConfig =
        synchronized(LOCK) {
            val stored = config(appWidgetId)
            val migrated = NewsWidgetConfigs.migrate(stored, global)
            if (stored != migrated) saveConfig(appWidgetId, migrated)
            migrated
        }

    fun saveConfig(
        appWidgetId: Int,
        config: NewsWidgetConfig,
    ) {
        synchronized(LOCK) {
            val normalized = NewsWidgetConfigs.normalize(config, config.feeds)
            val previousFeeds =
                config(appWidgetId)
                    ?.let { NewsWidgetConfigs.normalize(it, normalized.feeds) }
                    ?.feeds
            preferences.edit()
                .apply {
                    if (previousFeeds != null && previousFeeds != normalized.feeds) {
                        remove(key(appWidgetId, SNAPSHOT))
                        remove(key(appWidgetId, DISPLAY_SNAPSHOT))
                    }
                }
                .putBoolean(key(appWidgetId, CONFIGURED), true)
                .putString(key(appWidgetId, FEEDS), normalized.feeds.joinToString("\n"))
                .putBoolean(key(appWidgetId, HEADLINES), normalized.headlines)
                .putInt(key(appWidgetId, INTERVAL), normalized.intervalSeconds)
                .putBoolean(key(appWidgetId, SHOW_REFRESH), normalized.showRefresh)
                .putBoolean(key(appWidgetId, SHOW_UPDATED_TIME), normalized.showUpdatedTime)
                .putBoolean(key(appWidgetId, SHOW_NAVIGATION), normalized.showNavigation)
                .putBoolean(key(appWidgetId, BALANCED_SOURCES), normalized.balancedSources)
                .commit()
        }
    }

    fun snapshot(appWidgetId: Int): NewsWidgetSnapshot? =
        synchronized(LOCK) {
            NewsWidgetSnapshotCodec.decode(
                preferences.getString(key(appWidgetId, SNAPSHOT), null),
            )
        }

    fun saveSnapshot(
        appWidgetId: Int,
        snapshot: NewsWidgetSnapshot,
    ) {
        synchronized(LOCK) {
            preferences
                .edit()
                .putString(key(appWidgetId, SNAPSHOT), NewsWidgetSnapshotCodec.encode(snapshot))
                .commit()
        }
    }

    /** Last non-empty deck, separate from legacy feed-migration data. */
    fun displaySnapshot(appWidgetId: Int): NewsWidgetSnapshot? =
        synchronized(LOCK) {
            NewsWidgetSnapshotCodec.decode(preferences.getString(key(appWidgetId, DISPLAY_SNAPSHOT), null))
        }

    fun saveDisplaySnapshot(appWidgetId: Int, snapshot: NewsWidgetSnapshot) {
        if (snapshot.items.isEmpty()) return
        synchronized(LOCK) {
            val encoded = NewsWidgetSnapshotCodec.encode(snapshot)
            if (preferences.getString(key(appWidgetId, DISPLAY_SNAPSHOT), null) != encoded) {
                preferences.edit().putString(key(appWidgetId, DISPLAY_SNAPSHOT), encoded).commit()
            }
        }
    }

    fun sharedSnapshot(): SharedNewsWidgetSnapshot? =
        synchronized(LOCK) {
            SharedNewsWidgetSnapshotCodec.decode(
                preferences.getString(SHARED_SNAPSHOT, null),
            )
        }

    fun saveSharedSnapshot(snapshot: SharedNewsWidgetSnapshot) {
        synchronized(LOCK) {
            preferences
                .edit()
                .putString(SHARED_SNAPSHOT, SharedNewsWidgetSnapshotCodec.encode(snapshot))
                .commit()
        }
    }

    fun clearSharedSnapshot() {
        synchronized(LOCK) {
            preferences.edit().remove(SHARED_SNAPSHOT).commit()
        }
    }

    /** Commits refresh output only while its input configuration is still current. */
    fun runIfCurrent(
        appWidgetId: Int,
        expected: NewsWidgetConfig,
        action: () -> Unit,
    ): Boolean =
        synchronized(LOCK) {
            if (config(appWidgetId) != expected) return@synchronized false
            action()
            true
        }

    fun delete(appWidgetId: Int) {
        synchronized(LOCK) {
            val prefix = "$appWidgetId."
            preferences
                .edit()
                .also { editor ->
                    preferences.all.keys.filter { it.startsWith(prefix) }.forEach(editor::remove)
                }.apply()
        }
    }

    private fun key(
        appWidgetId: Int,
        suffix: String,
    ): String = "$appWidgetId.$suffix"

    companion object {
        private const val PREFERENCES_NAME = "news_widgets"
        private const val SHARED_SNAPSHOT = "shared.snapshot"
        private const val CONFIGURED = "configured"
        private const val FEEDS = "feeds"
        private const val HEADLINES = "headlines"
        private const val INTERVAL = "interval"
        private const val SNAPSHOT = "snapshot"
        private const val DISPLAY_SNAPSHOT = "display_snapshot"
        private const val SHOW_REFRESH = "show_refresh"
        private const val SHOW_UPDATED_TIME = "show_updated_time"
        private const val SHOW_NAVIGATION = "show_navigation"
        private const val BALANCED_SOURCES = "balanced_sources"
        private val LOCK = Any()
    }
}
