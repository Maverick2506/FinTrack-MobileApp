package com.example.data

import android.content.Context
import com.example.domain.PaymentNotificationParser
import com.example.domain.PaymentParseOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.abs

@Serializable
enum class PaymentPromptStatus {
    PENDING,
    RECORDED,
    DISMISSED
}

@Serializable
data class PendingPaymentPrompt(
    val id: String = UUID.randomUUID().toString(),
    val sourcePackage: String,
    val notificationKey: String? = null,
    val arrivedAtMillis: Long,
    val amount: Double? = null,
    val originalForeignAmount: String? = null,
    val merchant: String? = null,
    val cardHint: String? = null,
    val cardLast4: String? = null,
    val rawText: String,
    val isIncomplete: Boolean = false,
    val status: PaymentPromptStatus = PaymentPromptStatus.PENDING
)

data class PaymentPromptIngestResult(
    val updatedItems: List<PendingPaymentPrompt>,
    val resultingPrompt: PendingPaymentPrompt?,
    val shouldNotify: Boolean,
    val mergedIntoExisting: Boolean = false,
    val ignoredAsUpdate: Boolean = false,
    val shouldSilentlyUpdateNotification: Boolean = false
)

/**
 * Pure Kotlin queue & deduplication engine for pending payment prompts.
 * - Same notification key alone never drops a payment (wallet apps reuse keys).
 *   Treats as an update ONLY when the key matches, arrival is within 2 minutes,
 *   and amount & merchant match or were missing before; fills in missing fields.
 * - Merges the same amount from different apps within 3 minutes, including items
 *   already recorded or ignored, without asking again.
 * - Keeps two separate payments of the same amount from the same app.
 * - Removes items older than 30 days.
 */
object PaymentPromptQueueEngine {

    const val SAME_KEY_UPDATE_WINDOW_MS: Long = 2L * 60L * 1000L
    const val CROSS_APP_MERGE_WINDOW_MS: Long = 3L * 60L * 1000L
    const val RETENTION_MS: Long = 30L * 24L * 60L * 60L * 1000L

    fun pruneExpired(
        items: List<PendingPaymentPrompt>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<PendingPaymentPrompt> {
        return items.filter { nowMillis - it.arrivedAtMillis <= RETENTION_MS }
    }

    fun ingest(
        existingItems: List<PendingPaymentPrompt>,
        candidate: PendingPaymentPrompt,
        nowMillis: Long = candidate.arrivedAtMillis
    ): PaymentPromptIngestResult {
        val activeItems = pruneExpired(existingItems, nowMillis)

        // 1. Check for a quick update to the same notification key (within 2 minutes,
        //    and amount & merchant match or were missing before).
        val key = candidate.notificationKey?.trim()?.takeIf { it.isNotEmpty() }
        if (key != null) {
            val updateIndex = activeItems.indexOfFirst { existing ->
                existing.sourcePackage.equals(candidate.sourcePackage, ignoreCase = true) &&
                    existing.notificationKey == key &&
                    abs(existing.arrivedAtMillis - candidate.arrivedAtMillis) <= SAME_KEY_UPDATE_WINDOW_MS &&
                    isSameKeyUpdateCompatible(existing, candidate)
            }
            if (updateIndex >= 0) {
                val existing = activeItems[updateIndex]
                val merged = mergeMissingFields(existing, candidate)
                val updated = activeItems.toMutableList().apply { set(updateIndex, merged) }
                return PaymentPromptIngestResult(
                    updatedItems = updated,
                    resultingPrompt = merged,
                    shouldNotify = false,
                    ignoredAsUpdate = true,
                    shouldSilentlyUpdateNotification = existing.status == PaymentPromptStatus.PENDING && merged != existing
                )
            }
        }

        // 2. Merge the same amount from DIFFERENT apps within 3 minutes — including items
        //    already recorded or ignored, without asking again.
        if (candidate.amount != null && candidate.amount > 0.0) {
            val mergeIndex = activeItems.indexOfFirst { existing ->
                !existing.sourcePackage.equals(candidate.sourcePackage, ignoreCase = true) &&
                    existing.amount != null &&
                    abs(existing.amount - candidate.amount) < 0.005 &&
                    abs(existing.arrivedAtMillis - candidate.arrivedAtMillis) <= CROSS_APP_MERGE_WINDOW_MS
            }
            if (mergeIndex >= 0) {
                val existing = activeItems[mergeIndex]
                val merged = if (existing.status == PaymentPromptStatus.PENDING) {
                    mergeMissingFields(existing, candidate)
                } else {
                    existing
                }
                val updated = activeItems.toMutableList().apply { set(mergeIndex, merged) }
                return PaymentPromptIngestResult(
                    updatedItems = updated,
                    resultingPrompt = merged,
                    shouldNotify = false,
                    mergedIntoExisting = true,
                    shouldSilentlyUpdateNotification = existing.status == PaymentPromptStatus.PENDING && merged != existing
                )
            }
        }

        // 3. Keep as a distinct new pending payment (including reused keys with a different payment
        //    or two separate payments of the same amount from the same app).
        val updated = listOf(candidate) + activeItems
        return PaymentPromptIngestResult(
            updatedItems = updated,
            resultingPrompt = candidate,
            shouldNotify = true
        )
    }

    private fun isSameKeyUpdateCompatible(
        existing: PendingPaymentPrompt,
        candidate: PendingPaymentPrompt
    ): Boolean {
        val amountCompatible = when {
            existing.amount == null && existing.originalForeignAmount.isNullOrBlank() -> true
            existing.amount != null && candidate.amount != null -> abs(existing.amount - candidate.amount) < 0.005
            existing.amount != null && candidate.amount == null -> candidate.originalForeignAmount.isNullOrBlank()
            existing.amount == null && candidate.amount == null -> {
                existing.originalForeignAmount.isNullOrBlank() ||
                    candidate.originalForeignAmount.isNullOrBlank() ||
                    existing.originalForeignAmount.equals(candidate.originalForeignAmount, ignoreCase = true)
            }
            else -> false
        }
        if (!amountCompatible) return false

        val existingMerchant = existing.merchant?.trim()?.takeIf { it.isNotEmpty() }
        val candidateMerchant = candidate.merchant?.trim()?.takeIf { it.isNotEmpty() }
        val merchantCompatible = when {
            existingMerchant == null -> true
            candidateMerchant == null -> true
            else -> existingMerchant.equals(candidateMerchant, ignoreCase = true)
        }
        return merchantCompatible
    }

    private fun mergeMissingFields(
        existing: PendingPaymentPrompt,
        candidate: PendingPaymentPrompt
    ): PendingPaymentPrompt {
        val mergedAmount = existing.amount ?: candidate.amount
        val mergedForeign = existing.originalForeignAmount?.takeIf { it.isNotBlank() }
            ?: candidate.originalForeignAmount?.takeIf { it.isNotBlank() }
        val mergedMerchant = existing.merchant?.trim()?.takeIf { it.isNotEmpty() }
            ?: candidate.merchant?.trim()?.takeIf { it.isNotEmpty() }
        val mergedCardLast4 = existing.cardLast4?.trim()?.takeIf { it.isNotEmpty() }
            ?: candidate.cardLast4?.trim()?.takeIf { it.isNotEmpty() }
        val existingCardName = PaymentNotificationParser.extractDisplayCardName(existing.cardHint)
        val candidateCardName = PaymentNotificationParser.extractDisplayCardName(candidate.cardHint)
        val bestCardName = when {
            existingCardName == null -> candidateCardName
            candidateCardName == null -> existingCardName
            candidateCardName.length > existingCardName.length -> candidateCardName
            else -> existingCardName
        }
        val mergedCardHint = PaymentNotificationParser.formatCombinedCardHint(bestCardName, mergedCardLast4)
            ?: existing.cardHint?.takeIf { it.isNotBlank() }
            ?: candidate.cardHint?.takeIf { it.isNotBlank() }
        val mergedRaw = if (candidate.rawText.length > existing.rawText.length) {
            candidate.rawText
        } else {
            existing.rawText
        }
        return existing.copy(
            amount = mergedAmount,
            originalForeignAmount = mergedForeign,
            merchant = mergedMerchant,
            cardHint = mergedCardHint,
            cardLast4 = mergedCardLast4,
            rawText = mergedRaw,
            isIncomplete = mergedAmount == null || mergedMerchant.isNullOrBlank() || !mergedForeign.isNullOrBlank()
        )
    }
}

/**
 * Coordinates single-flight recording of a pending payment prompt so rapid double taps
 * or retries use the pending prompt's UUID as clientRef and never save twice.
 * Marks a prompt recorded ONLY after the save succeeds or is queued.
 */
class PaymentPromptRecordCoordinator {
    private val inFlightIds = mutableSetOf<String>()

    @Synchronized
    fun tryBeginRecord(prompt: PendingPaymentPrompt): String? {
        if (prompt.status != PaymentPromptStatus.PENDING) return null
        if (!inFlightIds.add(prompt.id)) return null
        return prompt.id
    }

    @Synchronized
    fun onRecordCommitted(promptId: String, markRecorded: (String) -> Unit) {
        inFlightIds.remove(promptId)
        markRecorded(promptId)
    }

    @Synchronized
    fun onRecordFailed(promptId: String) {
        inFlightIds.remove(promptId)
    }

    @Synchronized
    fun isInFlight(promptId: String): Boolean = promptId in inFlightIds
}

@Serializable
internal data class PaymentPromptPersistedState(
    val enabled: Boolean = false,
    val enabledPackages: List<String> = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES.toList(),
    val observedPackages: List<String> = emptyList(),
    val observedApps: List<ObservedAppRecord> = emptyList(),
    val items: List<PendingPaymentPrompt> = emptyList(),
    val cardMappings: Map<String, String> = emptyMap()
)

/**
 * Local-only SharedPreferences store for pending payment prompts, enabled packages,
 * observed sender package names with last-seen times (package names only), and remembered card mappings.
 * Explicitly excluded from Android Auto Backup and Device Transfer in backup_rules.xml
 * and data_extraction_rules.xml. Never logs any notification text.
 */
class PaymentPromptStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()
    private val _state = MutableStateFlow(loadStateLocked())
    val state: StateFlow<PaymentPromptStoreSnapshot> = _state.asStateFlow()

    fun reloadFromDisk(): PaymentPromptStoreSnapshot = synchronized(lock) {
        val loaded = loadStateLocked()
        _state.value = loaded
        loaded
    }

    fun snapshot(): PaymentPromptStoreSnapshot = _state.value

    fun setEnabled(enabled: Boolean) = synchronized(lock) {
        val current = loadStateLocked()
        saveStateLocked(current.copy(enabled = enabled))
    }

    fun setPackageEnabled(packageName: String, enabled: Boolean) = synchronized(lock) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        val current = loadStateLocked()
        val updated = if (enabled) {
            if (current.enabledPackages.any { it.equals(clean, ignoreCase = true) }) {
                current.enabledPackages
            } else {
                current.enabledPackages + clean
            }
        } else {
            current.enabledPackages
                .filterNot { it.equals(clean, ignoreCase = true) }
                .toSet()
        }
        saveStateLocked(current.copy(enabledPackages = updated))
    }

    fun addEnabledPackage(packageName: String) {
        setPackageEnabled(packageName, enabled = true)
    }

    fun removeEnabledPackage(packageName: String) {
        setPackageEnabled(packageName, enabled = false)
    }

    /**
     * Records ONLY the package name and last-seen time of an app that sent a notification
     * (never notification text or metadata). Throttled to write at most once per hour per app.
     * Returns true if storage was updated.
     */
    fun recordObservedPackage(
        packageName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = synchronized(lock) {
        val current = _state.value
        val result = ObservedAppsEngine.recordObserved(
            existingApps = current.observedApps,
            enabledPackages = current.enabledPackages,
            packageName = packageName,
            nowMillis = nowMillis
        )
        if (!result.shouldPersist) return false
        saveStateLocked(current.copy(observedApps = result.updatedApps))
        true
    }

    /**
     * Removes seen apps that are turned off without modifying enabled apps, pending prompts,
     * card choices, or the main on/off setting.
     */
    fun clearDisabledObservedPackages() = synchronized(lock) {
        val current = loadStateLocked()
        val kept = ObservedAppsEngine.clearDisabled(
            existingApps = current.observedApps,
            enabledPackages = current.enabledPackages
        )
        saveStateLocked(current.copy(observedApps = kept))
    }

    fun ingestParsed(
        sourcePackage: String,
        parsed: PaymentParseOutcome.Parsed,
        notificationKey: String? = null,
        arrivedAtMillis: Long = System.currentTimeMillis(),
        nowMillis: Long = System.currentTimeMillis()
    ): PaymentPromptIngestResult = synchronized(lock) {
        val current = loadStateLocked()
        val candidate = PendingPaymentPrompt(
            id = UUID.randomUUID().toString(),
            sourcePackage = sourcePackage,
            notificationKey = notificationKey,
            arrivedAtMillis = arrivedAtMillis,
            amount = parsed.amount,
            originalForeignAmount = parsed.originalForeignAmount,
            merchant = parsed.merchant,
            cardHint = parsed.cardHint,
            cardLast4 = parsed.cardLast4,
            rawText = parsed.rawText,
            isIncomplete = parsed.isIncomplete,
            status = PaymentPromptStatus.PENDING
        )
        val result = PaymentPromptQueueEngine.ingest(
            existingItems = current.allItems,
            candidate = candidate,
            nowMillis = nowMillis
        )
        saveStateLocked(current.copy(allItems = result.updatedItems))
        result
    }

    fun markRecorded(promptId: String) = synchronized(lock) {
        updateStatusLocked(promptId, PaymentPromptStatus.RECORDED)
    }

    fun markDismissed(promptId: String) = synchronized(lock) {
        updateStatusLocked(promptId, PaymentPromptStatus.DISMISSED)
    }

    fun dismissAllPending() = synchronized(lock) {
        val current = loadStateLocked()
        val updated = current.allItems.map { item ->
            if (item.status == PaymentPromptStatus.PENDING) {
                item.copy(status = PaymentPromptStatus.DISMISSED)
            } else {
                item
            }
        }
        saveStateLocked(current.copy(allItems = updated))
    }

    fun rememberCardMapping(cardHint: String?, cardLast4: String?, accountId: String) = synchronized(lock) {
        val cleanAccountId = accountId.trim()
        if (cleanAccountId.isEmpty()) return
        val current = loadStateLocked()
        val next = PaymentNotificationParser.updateRememberedCardMappings(
            existingMappings = current.cardMappings,
            cardHint = cardHint,
            cardLast4 = cardLast4,
            accountId = cleanAccountId
        )
        saveStateLocked(current.copy(cardMappings = next))
    }

    fun findPendingById(promptId: String): PendingPaymentPrompt? = synchronized(lock) {
        val current = loadStateLocked()
        current.pendingItems.firstOrNull { it.id == promptId }
    }

    private fun updateStatusLocked(promptId: String, status: PaymentPromptStatus) {
        val current = loadStateLocked()
        val updated = current.allItems.map { item ->
            if (item.id == promptId) item.copy(status = status) else item
        }
        saveStateLocked(current.copy(allItems = updated))
    }

    private fun loadStateLocked(nowMillis: Long = System.currentTimeMillis()): PaymentPromptStoreSnapshot {
        val raw = prefs.getString(KEY_STATE_JSON, null)
        val (snapshot, needsPruneWrite) = decodePersistedStateWithStatus(raw, nowMillis)
        if (needsPruneWrite) {
            writeSnapshotLocked(snapshot)
        }
        return snapshot
    }

    private fun saveStateLocked(snapshot: PaymentPromptStoreSnapshot) {
        val pruned = PaymentPromptQueueEngine.pruneExpired(snapshot.allItems)
        val clean = snapshot.copy(allItems = pruned)
        writeSnapshotLocked(clean)
        _state.value = clean
    }

    private fun writeSnapshotLocked(snapshot: PaymentPromptStoreSnapshot) {
        val encoded = encodePersistedState(snapshot) ?: return
        prefs.edit().putString(KEY_STATE_JSON, encoded).apply()
    }

    companion object {
        const val PREFS_NAME = "fintrack_payment_prompts_v1"
        const val SOURCE_SHARED_OR_PASTED = "manual.shared.payment_prompt"
        const val SOURCE_TEST_PROMPT = PaymentNotificationParser.PKG_GOOGLE_WALLET
        private const val KEY_STATE_JSON = "payment_prompts_state_json"

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        internal fun decodePersistedState(
            rawJson: String?,
            nowMillis: Long = System.currentTimeMillis()
        ): PaymentPromptStoreSnapshot = decodePersistedStateWithStatus(rawJson, nowMillis).first

        private fun decodePersistedStateWithStatus(
            rawJson: String?,
            nowMillis: Long
        ): Pair<PaymentPromptStoreSnapshot, Boolean> {
            val persisted = if (rawJson.isNullOrBlank()) {
                PaymentPromptPersistedState()
            } else {
                runCatching { json.decodeFromString<PaymentPromptPersistedState>(rawJson) }
                    .getOrElse { PaymentPromptPersistedState() }
            }
            val pruned = PaymentPromptQueueEngine.pruneExpired(persisted.items, nowMillis)
            val migratedObserved = ObservedAppsEngine.migrateLegacyObservedPackages(
                observedApps = persisted.observedApps,
                legacyObservedPackages = persisted.observedPackages
            )
            val snapshot = PaymentPromptStoreSnapshot(
                enabled = persisted.enabled,
                enabledPackages = persisted.enabledPackages.toSet(),
                observedApps = migratedObserved,
                allItems = pruned,
                cardMappings = persisted.cardMappings
            )
            return snapshot to (pruned.size != persisted.items.size)
        }

        internal fun encodePersistedState(snapshot: PaymentPromptStoreSnapshot): String? {
            val payload = PaymentPromptPersistedState(
                enabled = snapshot.enabled,
                enabledPackages = snapshot.enabledPackages.toList(),
                observedPackages = emptyList(),
                observedApps = snapshot.observedApps,
                items = snapshot.allItems,
                cardMappings = snapshot.cardMappings
            )
            return runCatching { json.encodeToString(PaymentPromptPersistedState.serializer(), payload) }
                .getOrNull()
        }

        @Volatile
        private var instance: PaymentPromptStore? = null

        fun getInstance(context: Context): PaymentPromptStore {
            return instance ?: synchronized(this) {
                instance ?: PaymentPromptStore(context.applicationContext).also { instance = it }
            }
        }
    }
}

data class PaymentPromptStoreSnapshot(
    val enabled: Boolean = false,
    val enabledPackages: Set<String> = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES,
    val observedApps: List<ObservedAppRecord> = emptyList(),
    val allItems: List<PendingPaymentPrompt> = emptyList(),
    val cardMappings: Map<String, String> = emptyMap()
) {
    val observedPackages: Set<String>
        get() = observedApps.map { it.packageName }.toSet()

    val pendingItems: List<PendingPaymentPrompt>
        get() = allItems
            .filter { it.status == PaymentPromptStatus.PENDING }
            .sortedByDescending { it.arrivedAtMillis }
}
