package com.example.data.remote

import kotlinx.coroutines.CancellationException

/**
 * Like [runCatching], but always rethrows [CancellationException] so structured
 * coroutine cancellation is never swallowed as a domain/network failure.
 */
suspend inline fun <T> runSuspendCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (ce: CancellationException) {
    throw ce
} catch (t: Throwable) {
    Result.failure(t)
}
