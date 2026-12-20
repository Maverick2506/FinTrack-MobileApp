package com.example.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

object WidgetUpdater {

    suspend fun updateAllWidgets(context: Context) {
        val appContext = context.applicationContext
        runCatching { FinTrackOverviewWidget().updateAll(appContext) }
        runCatching { FinTrackSafeToSpendWidget().updateAll(appContext) }
    }
}
