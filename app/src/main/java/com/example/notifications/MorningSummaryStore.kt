package com.example.notifications

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MorningSummaryData(
    val date: String,
    val title: String,
    val message: String,
    val priority: String = "default"
) {
    val isHighPriority: Boolean
        get() = priority.equals("high", ignoreCase = true)
}

/**
 * Private SharedPreferences store for the daily morning summary preference, last handled
 * Toronto date, and latest fetched summary payload. Never logs summary text.
 */
class MorningSummaryStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _enabled = MutableStateFlow(readEnabled())
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _latestSummary = MutableStateFlow(readLatestSummary())
    val latestSummary: StateFlow<MorningSummaryData?> = _latestSummary.asStateFlow()

    fun isEnabled(): Boolean {
        val value = readEnabled()
        if (_enabled.value != value) {
            _enabled.value = value
        }
        return value
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _enabled.value = enabled
    }

    fun getLastHandledDate(): String? =
        prefs.getString(KEY_LAST_HANDLED_DATE, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun setLastHandledDate(date: String) {
        prefs.edit().putString(KEY_LAST_HANDLED_DATE, date.trim()).apply()
    }

    fun getLatestSummary(): MorningSummaryData? {
        val value = readLatestSummary()
        if (_latestSummary.value != value) {
            _latestSummary.value = value
        }
        return value
    }

    fun saveLatestSummary(summary: MorningSummaryData) {
        prefs.edit()
            .putString(KEY_SUMMARY_DATE, summary.date)
            .putString(KEY_SUMMARY_TITLE, summary.title)
            .putString(KEY_SUMMARY_MESSAGE, summary.message)
            .putString(KEY_SUMMARY_PRIORITY, summary.priority)
            .apply()
        _latestSummary.value = summary
    }

    /**
     * Removes [KEY_LAST_HANDLED_DATE] and the latest stored summary while preserving the
     * user's [KEY_ENABLED] preference.
     */
    fun clear() {
        prefs.edit()
            .remove(KEY_LAST_HANDLED_DATE)
            .remove(KEY_SUMMARY_DATE)
            .remove(KEY_SUMMARY_TITLE)
            .remove(KEY_SUMMARY_MESSAGE)
            .remove(KEY_SUMMARY_PRIORITY)
            .apply()
        _latestSummary.value = null
    }

    fun reloadFromDisk() {
        _enabled.value = readEnabled()
        _latestSummary.value = readLatestSummary()
    }

    private fun readEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    private fun readLatestSummary(): MorningSummaryData? {
        val title = prefs.getString(KEY_SUMMARY_TITLE, null)?.takeIf { it.isNotBlank() } ?: return null
        val message = prefs.getString(KEY_SUMMARY_MESSAGE, null)?.takeIf { it.isNotBlank() } ?: return null
        val date = prefs.getString(KEY_SUMMARY_DATE, null).orEmpty()
        val priority = prefs.getString(KEY_SUMMARY_PRIORITY, null)?.takeIf { it.isNotBlank() } ?: "default"
        return MorningSummaryData(
            date = date,
            title = title,
            message = message,
            priority = priority
        )
    }

    companion object {
        private const val PREFS_NAME = "fintrack_morning_summary_v1"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LAST_HANDLED_DATE = "last_handled_date"
        private const val KEY_SUMMARY_DATE = "summary_date"
        private const val KEY_SUMMARY_TITLE = "summary_title"
        private const val KEY_SUMMARY_MESSAGE = "summary_message"
        private const val KEY_SUMMARY_PRIORITY = "summary_priority"

        @Volatile
        private var instance: MorningSummaryStore? = null

        fun getInstance(context: Context): MorningSummaryStore {
            return instance ?: synchronized(this) {
                instance ?: MorningSummaryStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
