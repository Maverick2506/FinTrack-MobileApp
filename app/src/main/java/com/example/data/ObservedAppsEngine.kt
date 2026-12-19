package com.example.data

import com.example.domain.PaymentNotificationParser
import kotlinx.serialization.Serializable

@Serializable
data class ObservedAppRecord(
    val packageName: String,
    val lastSeenMillis: Long = 0L
)

data class ObservedAppUpdateResult(
    val updatedApps: List<ObservedAppRecord>,
    val shouldPersist: Boolean
)

data class PaymentPromptAppCandidate(
    val packageName: String,
    val displayName: String,
    val lastSeenMillis: Long,
    val isGooglePlayServices: Boolean = false,
    val explanation: String? = null
)

/**
 * Pure Kotlin state engine for Payment prompts seen-app tracking, sorting, search,
 * 100-app retention (never dropping enabled apps), hourly write throttling, and Clear list.
 * Stores package names and last-seen timestamps only — never notification text.
 */
object ObservedAppsEngine {

    const val MAX_OBSERVED_APPS: Int = 100
    const val MIN_UPDATE_INTERVAL_MS: Long = 60L * 60L * 1000L

    const val GOOGLE_PLAY_SERVICES_EXPLANATION: String =
        "Off by default. Turn on only if Google Wallet alerts arrive through Google Play services on your device."

    val MAIN_BUILT_IN_PACKAGES: List<String> = listOf(
        PaymentNotificationParser.PKG_GOOGLE_WALLET,
        PaymentNotificationParser.PKG_SAMSUNG_PAY
    )

    fun defaultDisplayName(packageName: String): String {
        return when {
            packageName.equals(PaymentNotificationParser.PKG_GOOGLE_WALLET, ignoreCase = true) -> "Google Wallet"
            packageName.equals(PaymentNotificationParser.PKG_SAMSUNG_PAY, ignoreCase = true) -> "Samsung Wallet / Pay"
            packageName.equals(PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES, ignoreCase = true) -> "Google Play services"
            else -> packageName
        }
    }

    /**
     * Merges v22 [observedApps] with legacy v21 [legacyObservedPackages] (which had no timestamps).
     */
    fun migrateLegacyObservedPackages(
        observedApps: List<ObservedAppRecord>,
        legacyObservedPackages: List<String>
    ): List<ObservedAppRecord> {
        val byKey = linkedMapOf<String, ObservedAppRecord>()
        observedApps.forEach { rec ->
            val clean = rec.packageName.trim()
            if (clean.isEmpty()) return@forEach
            val key = clean.lowercase()
            val existing = byKey[key]
            if (existing == null || rec.lastSeenMillis > existing.lastSeenMillis) {
                byKey[key] = ObservedAppRecord(packageName = clean, lastSeenMillis = rec.lastSeenMillis.coerceAtLeast(0L))
            }
        }
        legacyObservedPackages.forEach { pkg ->
            val clean = pkg.trim()
            if (clean.isEmpty()) return@forEach
            val key = clean.lowercase()
            if (key !in byKey) {
                byKey[key] = ObservedAppRecord(packageName = clean, lastSeenMillis = 0L)
            }
        }
        return sortRecentFirst(byKey.values)
    }

    /**
     * Records a seen package name and updates its last-seen timestamp at most once per
     * [minUpdateIntervalMs] (default 1 hour) to avoid writing to storage on every notification.
     * Enforces [maxApps] (default 100) by dropping the oldest disabled apps — never an enabled app.
     */
    fun recordObserved(
        existingApps: List<ObservedAppRecord>,
        enabledPackages: Set<String>,
        packageName: String,
        nowMillis: Long,
        maxApps: Int = MAX_OBSERVED_APPS,
        minUpdateIntervalMs: Long = MIN_UPDATE_INTERVAL_MS
    ): ObservedAppUpdateResult {
        val clean = packageName.trim()
        if (clean.isEmpty()) {
            return ObservedAppUpdateResult(existingApps, shouldPersist = false)
        }

        val existingIndex = existingApps.indexOfFirst { it.packageName.equals(clean, ignoreCase = true) }
        if (existingIndex >= 0) {
            val existing = existingApps[existingIndex]
            if (existing.lastSeenMillis > 0L &&
                nowMillis >= existing.lastSeenMillis &&
                (nowMillis - existing.lastSeenMillis) < minUpdateIntervalMs
            ) {
                return ObservedAppUpdateResult(existingApps, shouldPersist = false)
            }
        }

        val updated = existingApps.toMutableList()
        if (existingIndex >= 0) {
            updated[existingIndex] = ObservedAppRecord(
                packageName = updated[existingIndex].packageName,
                lastSeenMillis = nowMillis
            )
        } else {
            updated.add(ObservedAppRecord(packageName = clean, lastSeenMillis = nowMillis))
        }

        val trimmed = enforceLimit(updated, enabledPackages, maxApps)
        return ObservedAppUpdateResult(updatedApps = trimmed, shouldPersist = true)
    }

    /**
     * Removes seen apps that are currently turned off, preserving all apps that are turned on.
     */
    fun clearDisabled(
        existingApps: List<ObservedAppRecord>,
        enabledPackages: Set<String>
    ): List<ObservedAppRecord> {
        val enabledKeys = enabledPackages.map { it.trim().lowercase() }.toSet()
        return sortRecentFirst(
            existingApps.filter { it.packageName.trim().lowercase() in enabledKeys }
        )
    }

    /**
     * Builds the compact main Settings list: Google Wallet, Samsung Wallet / Pay,
     * plus any other app that is currently turned on.
     */
    fun buildMainSectionPackages(
        enabledPackages: Set<String>,
        labelResolver: (String) -> String = ::defaultDisplayName
    ): List<String> {
        val builtInKeys = MAIN_BUILT_IN_PACKAGES.map { it.lowercase() }.toSet()
        val extraEnabled = enabledPackages
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase() !in builtInKeys }
            .distinctBy { it.lowercase() }
            .sortedWith(
                compareBy<String> { labelResolver(it).lowercase() }
                    .thenBy { it.lowercase() }
            )
        return MAIN_BUILT_IN_PACKAGES + extraEnabled
    }

    /**
     * Builds the "Add another app" picker list:
     * - Excludes Google Wallet, Samsung Wallet / Pay, and any app already turned on.
     * - Sorts seen apps by most recently seen first.
     * - Includes Google Play services with its explanation whenever it is turned off.
     */
    fun buildAddAppCandidates(
        observedApps: List<ObservedAppRecord>,
        enabledPackages: Set<String>,
        labelResolver: (String) -> String = ::defaultDisplayName
    ): List<PaymentPromptAppCandidate> {
        val excludedKeys = (MAIN_BUILT_IN_PACKAGES + enabledPackages)
            .map { it.trim().lowercase() }
            .toSet()
        val gmsKey = PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES.lowercase()

        val seenCandidates = observedApps
            .asSequence()
            .map { it.copy(packageName = it.packageName.trim()) }
            .filter { it.packageName.isNotEmpty() && it.packageName.lowercase() !in excludedKeys }
            .distinctBy { it.packageName.lowercase() }
            .map { record ->
                val isGms = record.packageName.lowercase() == gmsKey
                PaymentPromptAppCandidate(
                    packageName = record.packageName,
                    displayName = labelResolver(record.packageName),
                    lastSeenMillis = record.lastSeenMillis,
                    isGooglePlayServices = isGms,
                    explanation = if (isGms) GOOGLE_PLAY_SERVICES_EXPLANATION else null
                )
            }
            .sortedWith(
                compareByDescending<PaymentPromptAppCandidate> { it.lastSeenMillis }
                    .thenBy { it.displayName.lowercase() }
                    .thenBy { it.packageName.lowercase() }
            )
            .toMutableList()

        val gmsAlreadyInList = seenCandidates.any { it.isGooglePlayServices }
        if (gmsKey !in excludedKeys && !gmsAlreadyInList) {
            seenCandidates.add(
                PaymentPromptAppCandidate(
                    packageName = PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES,
                    displayName = labelResolver(PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES),
                    lastSeenMillis = -1L,
                    isGooglePlayServices = true,
                    explanation = GOOGLE_PLAY_SERVICES_EXPLANATION
                )
            )
        }

        return seenCandidates
    }

    /**
     * Filters candidates by app display name OR package name (case-insensitive),
     * preserving recent-first ordering.
     */
    fun filterCandidates(
        candidates: List<PaymentPromptAppCandidate>,
        query: String
    ): List<PaymentPromptAppCandidate> {
        val q = query.trim()
        if (q.isEmpty()) return candidates
        return candidates.filter { candidate ->
            candidate.displayName.contains(q, ignoreCase = true) ||
                candidate.packageName.contains(q, ignoreCase = true)
        }
    }

    private fun enforceLimit(
        apps: List<ObservedAppRecord>,
        enabledPackages: Set<String>,
        maxApps: Int
    ): List<ObservedAppRecord> {
        val deduped = apps
            .groupBy { it.packageName.trim().lowercase() }
            .values
            .map { group -> group.maxBy { it.lastSeenMillis } }

        if (deduped.size <= maxApps) {
            return sortRecentFirst(deduped)
        }

        val enabledKeys = enabledPackages.map { it.trim().lowercase() }.toSet()
        val (enabledRecords, disabledRecords) = deduped.partition {
            it.packageName.trim().lowercase() in enabledKeys
        }

        val remainingDisabledSlots = (maxApps - enabledRecords.size).coerceAtLeast(0)
        val keptDisabled = sortRecentFirst(disabledRecords).take(remainingDisabledSlots)
        return sortRecentFirst(enabledRecords + keptDisabled)
    }

    private fun sortRecentFirst(apps: Collection<ObservedAppRecord>): List<ObservedAppRecord> {
        return apps.sortedWith(
            compareByDescending<ObservedAppRecord> { it.lastSeenMillis }
                .thenBy { it.packageName.lowercase() }
        )
    }
}
