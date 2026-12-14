package com.kex.pocket.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deduplicates concurrent identical network fetches (single-flight) and offloads
 * JSON cache serialization/deserialization off the Main thread.
 */
@Singleton
class SingleFlightStore @Inject constructor(
    val json: Json
) {
    private val mutex = Mutex()
    private val inFlight = mutableMapOf<String, CompletableDeferred<Any?>>()

    @Suppress("UNCHECKED_CAST")
    suspend fun <T> fetch(key: String, block: suspend () -> T): T {
        val (deferred, isLeader) = mutex.withLock {
            val existing = inFlight[key]
            if (existing != null) {
                existing to false
            } else {
                val created = CompletableDeferred<Any?>()
                inFlight[key] = created
                created to true
            }
        }

        if (!isLeader) {
            return deferred.await() as T
        }

        return try {
            val result = block()
            deferred.complete(result)
            result
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            throw t
        } finally {
            mutex.withLock {
                if (inFlight[key] === deferred) {
                    inFlight.remove(key)
                }
            }
        }
    }

    suspend inline fun <reified T> encodeOffMain(value: T): String =
        withContext(Dispatchers.Default) { json.encodeToString(value) }

    suspend inline fun <reified T> decodeOffMain(payload: String): T? =
        withContext(Dispatchers.Default) {
            runCatching { json.decodeFromString<T>(payload) }.getOrNull()
        }
}
