package com.kanarek.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.kanarek.player.PlayerActionAuth
import com.kanarek.player.PlayerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Private receiver for actions created by Kanarek's own widget PendingIntents.
 *
 * The AppWidgetProvider receivers must stay exported so the launcher can update them, but custom
 * refresh/playback actions do not need to be public. Keeping those actions on this unexported
 * receiver prevents other apps from refreshing the widget or controlling playback by sending a
 * matching broadcast directly. Playback commands are additionally authenticated before they
 * reach the exported MediaSessionService.
 */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            KanarekWidgetProvider.ACTION_REFRESH -> refreshNewsWidget(context, intent)
            KanarekWidgetProvider.ACTION_SHOW_PREVIOUS -> navigateNewsWidget(context, intent, forward = false)
            KanarekWidgetProvider.ACTION_SHOW_NEXT -> navigateNewsWidget(context, intent, forward = true)
            PlayerWidgetProvider.ACTION_TOGGLE -> startPlayer(context, PlayerService.ACTION_TOGGLE)
            PlayerWidgetProvider.ACTION_NEXT -> startPlayer(context, PlayerService.ACTION_NEXT)
            PlayerWidgetProvider.ACTION_PREV -> startPlayer(context, PlayerService.ACTION_PREV)
        }
    }

    private fun refreshNewsWidget(
        context: Context,
        intent: Intent,
    ) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        WidgetRefreshWorker.refreshNow(
            context = context,
            requestedWidgetIds = id.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }?.let(::intArrayOf),
        )
    }

    private fun navigateNewsWidget(
        context: Context,
        intent: Intent,
        forward: Boolean,
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = NewsWidgetStore(context)
                val config = store.config(id) ?: return@launch
                store.runIfCurrent(id, config) {
                    val updatedAt = store.sharedSnapshot()?.lastUpdatedMillis
                        ?: store.snapshot(id)?.lastUpdatedMillis
                    val views =
                        KanarekWidgetProvider().buildViews(
                            context = context,
                            appWidgetId = id,
                            config = config,
                            lastUpdatedMillis = updatedAt,
                            sizeClass =
                                newsWidgetSizeClass(
                                    options = manager.getAppWidgetOptions(id),
                                    orientation = context.resources.configuration.orientation,
                                ),
                            navigateForward = forward,
                        )
                    manager.updateAppWidget(id, views)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun startPlayer(
        context: Context,
        action: String,
    ) {
        val service =
            PlayerActionAuth.attach(
                context,
                Intent(context, PlayerService::class.java).setAction(action),
            )
        ContextCompat.startForegroundService(context, service)
    }
}
