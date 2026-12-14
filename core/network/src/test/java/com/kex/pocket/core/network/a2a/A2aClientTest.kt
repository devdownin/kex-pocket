package com.kex.pocket.core.network.a2a

import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.network.AuthTokenInterceptor
import com.kex.pocket.core.network.EnvironmentHeaderInterceptor
import com.kex.pocket.core.network.KexBackendConfig
import com.kex.pocket.core.network.RuntimeNetworkContext
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class A2aClientTest {

    private lateinit var server: MockWebServer
    private lateinit var runtimeContext: RuntimeNetworkContext
    private lateinit var client: A2aClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()

        runtimeContext = RuntimeNetworkContext().apply {
            environment = KexEnvironment.PROD_EU_WEST
            tenantId = "payments-eu"
            accessToken = "jwt-test-token"
        }

        val okHttp = OkHttpClient.Builder()
            .addInterceptor(EnvironmentHeaderInterceptor({ runtimeContext.environment }, { runtimeContext.tenantId }))
            .addInterceptor(AuthTokenInterceptor { runtimeContext.accessToken })
            .build()

        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            isLenient = true
        }

        val baseUrl = server.url("/").toString()
        client = A2aClient(
            okHttpClient = okHttp,
            sseOkHttpClient = okHttp,
            json = json,
            config = KexBackendConfig(apiBaseUrl = baseUrl, a2aBaseUrl = baseUrl)
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `fetchAgentCard parses well-known agent card`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "name": "Kex-anHarness Core",
                      "version": "1.2.0",
                      "capabilities": { "streaming": true },
                      "skills": [
                        { "id": "sre-kafka", "name": "Kafka SRE", "tags": ["kafka"] }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val result = client.fetchAgentCard()
        assertTrue(result.isSuccess)
        val card = result.getOrThrow()
        assertEquals("Kex-anHarness Core", card.name)
        assertEquals(1, card.skills.size)

        val recorded = server.takeRequest()
        assertEquals("/.well-known/agent.json", recorded.path)
        assertEquals("PROD-EU-WEST", recorded.getHeader("X-Environment"))
        assertEquals("payments-eu", recorded.getHeader("X-Tenant-Id"))
        assertEquals("Bearer jwt-test-token", recorded.getHeader("Authorization"))
    }

    @Test
    fun `sendMessage sends JSON-RPC 2_0 payload and decodes task`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "jsonrpc": "2.0",
                      "id": "1",
                      "result": {
                        "id": "task-42",
                        "status": {
                          "state": "input-required",
                          "message": {
                            "role": "agent",
                            "parts": [{ "kind": "text", "text": "Validation requise" }]
                          }
                        }
                      }
                    }
                    """.trimIndent()
                )
        )

        val result = client.sendMessage(
            prompt = "Vérifie payments-v2",
            contextId = "INC-204",
            idempotencyKey = "idem-a2a-1"
        )
        assertTrue(result.isSuccess)
        val task = result.getOrThrow()
        assertEquals("task-42", task.id)
        assertEquals(A2aTaskState.INPUT_REQUIRED, task.status.state)

        val req = server.takeRequest()
        assertEquals("idem-a2a-1", req.getHeader("Idempotency-Key"))
        val body = req.body.readUtf8()
        assertTrue(body.contains("\"method\":\"message/send\""))
        assertTrue(body.contains("payments-v2"))
    }

    @Test
    fun `cancelTask sends tasks_cancel JSON-RPC request`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"jsonrpc":"2.0","id":"1","result":{"id":"task-42","status":{"state":"canceled"}}}""")
        )

        val result = client.cancelTask("task-42")
        assertTrue(result.isSuccess)
        assertEquals(A2aTaskState.CANCELED, result.getOrThrow().status.state)
        assertTrue(server.takeRequest().body.readUtf8().contains("\"method\":\"tasks/cancel\""))
    }

    @Test
    fun `streamMessage parses SSE status and artifact updates`() = runTest {
        val workingJson = """{"jsonrpc":"2.0","id":"1","result":{"taskId":"t-9","status":{"state":"working"}}}"""
        val artifactJson =
            """{"jsonrpc":"2.0","id":"1","result":{"taskId":"t-9","artifact":""" +
                """{"artifactId":"a-1","name":"MCP","parts":[{"kind":"text","text":"Lag 18k"}]}}}"""
        val finalJson =
            """{"jsonrpc":"2.0","id":"1","result":{"taskId":"t-9","status":{"state":"completed"},"final":true}}"""
        val sseBody = "data: $workingJson\n\ndata: $artifactJson\n\ndata: $finalJson\n\n"
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(sseBody)
        )

        val events = client.streamMessage(prompt = "Analyse lag").toList()
        assertEquals(3, events.size)
        assertTrue(events[0] is A2aStreamEvent.StatusUpdate)
        assertTrue(events[1] is A2aStreamEvent.ArtifactUpdate)
        val finalEvent = events[2] as A2aStreamEvent.StatusUpdate
        assertEquals(A2aTaskState.COMPLETED, finalEvent.event.status.state)
        assertTrue(finalEvent.event.final)
    }

    @Test
    fun `getTask surfaces JSON-RPC errors as failure Result`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"jsonrpc":"2.0","id":"1","error":{"code":-32001,"message":"Task not found"}}""")
        )

        val result = client.getTask("missing-task")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Task not found") == true)
    }
}
