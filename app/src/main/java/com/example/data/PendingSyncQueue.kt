package com.example.data

import android.content.Context
import android.util.Log
import com.example.data.remote.CreateExpenseRequest
import com.example.data.remote.CreatePaychequeRequest
import com.example.data.remote.FinTrackBackendSync
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable
data class PendingSyncItem(
    val clientRef: String,
    val kind: String, // "expense" or "income"
    val label: String,
    val amount: Double,
    val queuedAt: Long,
    val localTransactionId: String? = null,
    val applyBalanceEffect: Boolean = true,
    val expenseRequest: CreateExpenseRequest? = null,
    val incomeRequest: CreatePaychequeRequest? = null
)

data class QueueDrainReport(
    val synced: List<PendingSyncItem> = emptyList(),
    val permanentFailures: List<Pair<PendingSyncItem, String>> = emptyList(),
    val stoppedByTransientError: Boolean = false
)

/**
 * Persistent FIFO queue for new transactions/income saved while signed in without a connection.
 * Deduplicates by [PendingSyncItem.clientRef] and writes atomically to disk.
 */
class PendingSyncQueue internal constructor(
    private val storeFile: File
) {

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val _items = MutableStateFlow(loadFromDisk())
    val items: StateFlow<List<PendingSyncItem>> = _items.asStateFlow()

    fun snapshot(): List<PendingSyncItem> = _items.value

    fun enqueue(item: PendingSyncItem): Boolean {
        synchronized(lock) {
            val current = _items.value
            if (current.any { it.clientRef == item.clientRef }) {
                return false
            }
            val next = (current + item).sortedBy { it.queuedAt }
            writeAtomically(next)
            _items.value = next
            return true
        }
    }

    fun remove(clientRef: String): PendingSyncItem? {
        synchronized(lock) {
            val current = _items.value
            val removed = current.firstOrNull { it.clientRef == clientRef } ?: return null
            val next = current.filterNot { it.clientRef == clientRef }
            writeAtomically(next)
            _items.value = next
            return removed
        }
    }

    fun clear(): List<PendingSyncItem> {
        synchronized(lock) {
            val previous = _items.value
            if (previous.isEmpty()) return emptyList()
            writeAtomically(emptyList())
            _items.value = emptyList()
            return previous
        }
    }

    private fun loadFromDisk(): List<PendingSyncItem> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            val decoded = json.decodeFromString<List<PendingSyncItem>>(storeFile.readText())
            decoded
                .distinctBy { it.clientRef }
                .sortedBy { it.queuedAt }
        }.getOrElse { err ->
            Log.e("PendingSyncQueue", "Failed to load pending sync queue", err)
            emptyList()
        }
    }

    private fun writeAtomically(list: List<PendingSyncItem>) {
        runCatching {
            storeFile.parentFile?.mkdirs()
            val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
            tmp.writeText(json.encodeToString(list))
            try {
                Files.move(
                    tmp.toPath(),
                    storeFile.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tmp.toPath(),
                    storeFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
        }.onFailure { err ->
            Log.e("PendingSyncQueue", "Failed to persist pending sync queue", err)
        }
    }

    companion object {
        private const val FILE_NAME = "fintrack_pending_sync_queue_v1.json"

        @Volatile
        private var instance: PendingSyncQueue? = null

        fun getInstance(context: Context): PendingSyncQueue {
            return instance ?: synchronized(this) {
                instance ?: PendingSyncQueue(
                    File(context.applicationContext.filesDir, FILE_NAME)
                ).also { instance = it }
            }
        }
    }
}

/**
 * Coordinates draining [PendingSyncQueue] oldest-first with a single process-wide lock so
 * foreground lifecycle events, connectivity callbacks, and WorkManager never send concurrently.
 */
object PendingSyncCoordinator {
    private val drainMutex = Mutex()

    suspend fun drain(
        queue: PendingSyncQueue,
        backend: FinTrackBackendSync
    ): QueueDrainReport = drainMutex.withLock {
        val pending = queue.snapshot().sortedBy { it.queuedAt }
        if (pending.isEmpty()) return@withLock QueueDrainReport()

        val synced = mutableListOf<PendingSyncItem>()
        val permanentFailures = mutableListOf<Pair<PendingSyncItem, String>>()
        var stoppedByTransient = false

        for (item in pending) {
            val result = when (item.kind) {
                "income" -> {
                    val req = item.incomeRequest
                    if (req != null) backend.sendQueuedIncome(req)
                    else Result.failure(IllegalStateException("Missing queued income payload"))
                }
                else -> {
                    val req = item.expenseRequest
                    if (req != null) backend.sendQueuedExpense(req)
                    else Result.failure(IllegalStateException("Missing queued expense payload"))
                }
            }

            if (result.isSuccess) {
                queue.remove(item.clientRef)
                synced.add(item)
                continue
            }

            val err = result.exceptionOrNull()
            if (err is HttpException) {
                val code = err.code()
                if (code in 400..499 && code != 401 && code != 408 && code != 429) {
                    queue.remove(item.clientRef)
                    val serverMsg = backend.formatError(err).ifBlank { "HTTP $code" }
                    permanentFailures.add(
                        item to "Couldn't save \"${item.label}\" from the queue: $serverMsg"
                    )
                    continue
                }
                stoppedByTransient = true
                break
            } else {
                stoppedByTransient = true
                break
            }
        }

        QueueDrainReport(
            synced = synced,
            permanentFailures = permanentFailures,
            stoppedByTransientError = stoppedByTransient
        )
    }
}
