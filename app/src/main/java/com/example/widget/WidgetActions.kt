package com.example.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.example.data.remote.SecureAuthStore

/**
 * Toggles the widget-only "Hide amounts" privacy preference and immediately refreshes both widgets.
 */
class ToggleWidgetHideAmountsAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val store = WidgetSnapshotStore.getInstance(context)
        store.toggleHideAmounts()
        WidgetUpdater.updateAllWidgets(context)
    }
}

/**
 * Triggers a read-only background refresh from the Overview widget's Refresh button.
 * Delegates network calls to WorkManager so BroadcastReceiver timeouts are never hit.
 */
class RefreshOverviewWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val authStore = SecureAuthStore(context.applicationContext)
        if (authStore.getToken().isNullOrBlank()) {
            WidgetUpdater.updateAllWidgets(context)
            return
        }
        WidgetRefreshWorker.triggerImmediateRefresh(context)
    }
}
