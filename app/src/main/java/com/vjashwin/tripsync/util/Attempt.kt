package com.vjashwin.tripsync.util

import android.util.Log
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

/**
 * Runs [block] and returns its failure instead of throwing. A timeout is a failure; any other
 * cancellation still stops the caller.
 */
suspend fun <T> attempt(tag: String, action: String, block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: TimeoutCancellationException) {
    Result.failure(e)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.w(tag, "$action failed: ${e.javaClass.simpleName}")
    Result.failure(e)
}
