package com.kex.pocket.core.network

import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ConnectionState
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class NetworkResilienceTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `IdempotentRetryInterceptor retries GET on 503 and POST with Idempotency-Key on 429`() {
        val client = OkHttpClient.Builder()
            .addInterceptor(IdempotentRetryInterceptor(maxRetries = 2, baseDelayMs = 1L))
            .build()

        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok-get"))

        val getResp = client.newCall(Request.Builder().url(server.url("/overview")).get().build()).execute()
        assertEquals(200, getResp.code)
        assertEquals("ok-get", getResp.body?.string())
        assertEquals(2, server.requestCount)

        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "0"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok-post"))

        val postWithKey = Request.Builder()
            .url(server.url("/actions/1/approve"))
            .header("Idempotency-Key", "idem-123")
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        val postResp = client.newCall(postWithKey).execute()
        assertEquals(200, postResp.code)
        assertEquals(4, server.requestCount)

        server.enqueue(MockResponse().setResponseCode(503))
        val postWithoutKey = Request.Builder()
            .url(server.url("/unsafe"))
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        val noRetryResp = client.newCall(postWithoutKey).execute()
        assertEquals(503, noRetryResp.code)
        assertEquals(5, server.requestCount)
    }

    @Test
    fun `OAuthTokenAuthenticator refreshes once on 401 and avoids infinite loops`() {
        val runtimeContext = RuntimeNetworkContext().apply { accessToken = "expired-jwt" }
        val refreshCalls = AtomicInteger(0)
        val refresher = TokenRefresher {
            refreshCalls.incrementAndGet()
            "fresh-jwt"
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(AuthTokenInterceptor { runtimeContext.accessToken })
            .authenticator(OAuthTokenAuthenticator(runtimeContext, refresher))
            .build()

        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(200).setBody("authorized"))

        val resp = client.newCall(Request.Builder().url(server.url("/overview")).get().build()).execute()
        assertEquals(200, resp.code)
        assertEquals(1, refreshCalls.get())
        assertEquals("fresh-jwt", runtimeContext.accessToken)

        server.takeRequest()
        val retried = server.takeRequest()
        assertEquals("Bearer fresh-jwt", retried.getHeader("Authorization"))

        // Second 401 after retry must stop immediately
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(401))
        val terminal = client.newCall(Request.Builder().url(server.url("/denied")).get().build()).execute()
        assertEquals(401, terminal.code)
        assertEquals(2, refreshCalls.get())
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun `REST SnakeCase Json deserializes OpenAPI snake_case payloads`() {
        val restJson = Json {
            namingStrategy = JsonNamingStrategy.SnakeCase
            ignoreUnknownKeys = true
        }
        val payload = """
            {
              "proposed_at": "08:40",
              "approved_at": "08:42",
              "executed_at": "08:43",
              "verified_at": "08:45",
              "actor_name": "sre-op-01",
              "idempotency_key": "idem-901"
            }
        """.trimIndent()

        val steps = restJson.decodeFromString<ActionLifecycleSteps>(payload)
        assertEquals("08:40", steps.proposedAt)
        assertEquals("08:42", steps.approvedAt)
        assertEquals("sre-op-01", steps.actorName)
        assertEquals("idem-901", steps.idempotencyKey)
        assertTrue(steps.isVerified)
    }

    @Test
    fun `SseEventClient stops cleanly on terminal 401 without looping`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        val sseClient = SseEventClient(OkHttpClient())
        val states = mutableListOf<ConnectionState>()

        val events = sseClient.streamEvents(
            url = server.url("/mobile/v1/events").toString(),
            onConnectionStateChanged = { states.add(it) }
        ).toList()

        assertTrue(events.isEmpty())
        assertTrue(states.contains(ConnectionState.OFFLINE))
        assertEquals(1, server.requestCount)
    }
}
