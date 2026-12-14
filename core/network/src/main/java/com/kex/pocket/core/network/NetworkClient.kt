package com.kex.pocket.core.network

import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.SseEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class KexBackendConfig(
    val apiBaseUrl: String,
    val a2aBaseUrl: String,
    val defaultTenantId: String = "tenant-default"
)

@Singleton
class RuntimeNetworkContext @Inject constructor() {
    @Volatile
    var environment: KexEnvironment = KexEnvironment.PROD_EU_WEST

    @Volatile
    var tenantId: String = "tenant-default"

    @Volatile
    var accessToken: String? = null
}

class EnvironmentHeaderInterceptor(
    private val environmentProvider: () -> KexEnvironment,
    private val tenantIdProvider: () -> String
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request().newBuilder()
            .header("X-Environment", environmentProvider().code)
            .header("X-Tenant-Id", tenantIdProvider())
            .build()
        return chain.proceed(req)
    }
}

class AuthTokenInterceptor(
    private val tokenProvider: () -> String?
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokenProvider()
        val builder = chain.request().newBuilder()
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        return chain.proceed(builder.build())
    }
}

class SensitiveDataRedactingLogger : Interceptor {
    private val sensitiveKeys = setOf("authorization", "x-api-key", "cookie", "set-cookie")

    fun redactHeader(name: String, value: String): String =
        if (name.lowercase() in sensitiveKeys) "<REDACTED>" else value

    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())
}

@Singleton
class SseEventClient @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    fun streamEvents(
        url: String,
        initialLastEventId: String? = null,
        onConnectionStateChanged: (ConnectionState) -> Unit = {}
    ): Flow<SseEvent> = callbackFlow {
        var lastEventId: String? = initialLastEventId
        var attempt = 0
        var activeSource: EventSource? = null
        var reconnectJob: Job? = null
        val factory = EventSources.createFactory(
            okHttpClient.newBuilder()
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .build()
        )

        fun connect() {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Accept", "text/event-stream")
            lastEventId?.let { reqBuilder.header("Last-Event-ID", it) }

            activeSource = factory.newEventSource(
                reqBuilder.build(),
                object : EventSourceListener() {
                    override fun onOpen(eventSource: EventSource, response: Response) {
                        attempt = 0
                        onConnectionStateChanged(ConnectionState.LIVE)
                    }

                    override fun onEvent(
                        eventSource: EventSource,
                        id: String?,
                        type: String?,
                        data: String
                    ) {
                        if (!id.isNullOrBlank()) {
                            lastEventId = id
                        }
                        trySend(
                            SseEvent(
                                id = id ?: "evt-${System.currentTimeMillis()}",
                                type = type ?: "message",
                                payload = data,
                                timestampEpochMs = System.currentTimeMillis()
                            )
                        )
                    }

                    override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                        onConnectionStateChanged(ConnectionState.RECONNECTING)
                        val currentAttempt = attempt
                        attempt = (attempt + 1).coerceAtMost(MAX_BACKOFF_ATTEMPT)
                        reconnectJob?.cancel()
                        reconnectJob = launch {
                            backoffDelayMs(currentAttempt)
                            if (isActive) {
                                connect()
                            }
                        }
                    }
                }
            )
        }

        connect()
        awaitClose {
            reconnectJob?.cancel()
            activeSource?.cancel()
            onConnectionStateChanged(ConnectionState.OFFLINE)
        }
    }

    suspend fun backoffDelayMs(attempt: Int): Long {
        val ms = (BASE_BACKOFF_MS shl attempt.coerceIn(0, MAX_BACKOFF_ATTEMPT)).coerceAtMost(MAX_BACKOFF_MS)
        delay(ms)
        return ms
    }

    companion object {
        private const val BASE_BACKOFF_MS = 1_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val MAX_BACKOFF_ATTEMPT = 5
    }
}
