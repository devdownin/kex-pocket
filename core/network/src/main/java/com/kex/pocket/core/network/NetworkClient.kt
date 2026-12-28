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
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.io.IOException
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlin.random.Random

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

    /** URL serveur choisie à l'exécution ; prioritaire sur BuildConfig.KEX_API_BASE_URL quand renseignée. */
    @Volatile
    var apiBaseUrlOverride: String? = null

    /** Capacités montées déclarées par GET /api/agent/whoami. */
    @Volatile
    var mountedFeatures: Map<String, Boolean> = emptyMap()
}

fun interface TokenRefresher {
    fun refreshAccessToken(expiredToken: String?): String?
}

/** Réécrit schéma/hôte/port à la volée lorsqu'une URL Argos Supervisor est configurée à l'exécution. */
class DynamicBaseUrlInterceptor(
    private val overrideUrlProvider: () -> String?
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val rawOverride = overrideUrlProvider()?.trim()
        val parsed = if (rawOverride.isNullOrEmpty()) null else rawOverride.toHttpUrlOrNull()
        val request = if (parsed != null) {
            val rewritten = chain.request().url.newBuilder()
                .scheme(parsed.scheme)
                .host(parsed.host)
                .port(parsed.port)
                .build()
            chain.request().newBuilder().url(rewritten).build()
        } else {
            chain.request()
        }
        return chain.proceed(request)
    }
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

class OAuthTokenAuthenticator(
    private val runtimeContext: RuntimeNetworkContext,
    private val tokenRefresher: TokenRefresher
) : Authenticator {

    @Synchronized
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.request.header(AUTH_RETRY_HEADER) != null) {
            return null
        }
        val failedToken = response.request.header("Authorization")?.removePrefix("Bearer ")?.trim()
        val currentToken = runtimeContext.accessToken
        val nextToken = if (!currentToken.isNullOrBlank() && currentToken != failedToken) {
            currentToken
        } else {
            val refreshed = tokenRefresher.refreshAccessToken(failedToken) ?: return null
            runtimeContext.accessToken = refreshed
            refreshed
        }
        return response.request.newBuilder()
            .header("Authorization", "Bearer $nextToken")
            .header(AUTH_RETRY_HEADER, "1")
            .build()
    }

    companion object {
        private const val AUTH_RETRY_HEADER = "X-Auth-Retry"
    }
}

class IdempotentRetryInterceptor(
    private val maxRetries: Int = 2,
    private val baseDelayMs: Long = 300L
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val isEligible = request.method.equals("GET", ignoreCase = true) ||
            !request.header("Idempotency-Key").isNullOrBlank()
        if (!isEligible) {
            return chain.proceed(request)
        }

        var attempt = 0
        while (true) {
            try {
                val response = chain.proceed(request)
                if (response.code !in RETRYABLE_HTTP_CODES || attempt >= maxRetries) {
                    return response
                }
                val retryAfterMs = parseRetryAfterMs(response.header("Retry-After"))
                response.close()
                sleepBeforeRetry(attempt, retryAfterMs)
                attempt++
            } catch (io: IOException) {
                if (attempt >= maxRetries) throw io
                sleepBeforeRetry(attempt, null)
                attempt++
            }
        }
    }

    private fun parseRetryAfterMs(headerValue: String?): Long? {
        val seconds = headerValue?.trim()?.toLongOrNull() ?: return null
        return (seconds * 1_000L).coerceIn(0L, MAX_RETRY_AFTER_MS)
    }

    private fun sleepBeforeRetry(attempt: Int, retryAfterMs: Long?) {
        val delayMs = retryAfterMs ?: run {
            val ceiling = (baseDelayMs shl attempt.coerceIn(0, 4)).coerceAtMost(MAX_RETRY_AFTER_MS)
            if (ceiling <= 1L) ceiling else Random.nextLong(ceiling / 2, ceiling + 1)
        }
        if (delayMs > 0L) {
            Thread.sleep(delayMs)
        }
    }

    companion object {
        private const val MAX_RETRY_AFTER_MS = 10_000L
        private val RETRYABLE_HTTP_CODES = setOf(429, 502, 503, 504)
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
    @Named("sse") private val sseOkHttpClient: OkHttpClient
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
        val factory = EventSources.createFactory(sseOkHttpClient)

        lateinit var connect: () -> Unit

        fun scheduleReconnect() {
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

        connect = {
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

                    override fun onClosed(eventSource: EventSource) {
                        scheduleReconnect()
                    }

                    override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                        if (response?.code in TERMINAL_HTTP_CODES) {
                            onConnectionStateChanged(ConnectionState.OFFLINE)
                            close()
                            return
                        }
                        scheduleReconnect()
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
        val ceiling = (BASE_BACKOFF_MS shl attempt.coerceIn(0, MAX_BACKOFF_ATTEMPT)).coerceAtMost(MAX_BACKOFF_MS)
        val jittered = Random.nextLong(ceiling / 2, ceiling + 1)
        delay(jittered)
        return jittered
    }

    companion object {
        private const val BASE_BACKOFF_MS = 1_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private const val MAX_BACKOFF_ATTEMPT = 5
        private val TERMINAL_HTTP_CODES = setOf(401, 403, 404)
    }
}
