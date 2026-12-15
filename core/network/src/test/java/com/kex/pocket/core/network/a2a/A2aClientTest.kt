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
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Les réponses ci-dessous reprennent la forme exacte que produit `A2aServerController` de
 * Kex-anHarness (A2A v1.0) : `result.task` pour SendMessage, `StreamResponse` à un seul champ,
 * états `TASK_STATE_*`, rôle `ROLE_AGENT`, parties sans `kind`. Des fixtures écrites d'après les
 * hypothèses du client laissaient la CI verte alors que rien ne passait contre le vrai serveur.
 */
class A2aClientTest {

    private lateinit var server: MockWebServer
    private lateinit var runtimeContext: RuntimeNetworkContext
    private lateinit var client: A2aClient
    private val rpcRequests = CopyOnWriteArrayList<RecordedRequest>()
    private var agentCardBody: String? = null
    private var rpcResponse: MockResponse = MockResponse().setResponseCode(500)

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/.well-known/agent-card.json" -> agentCardBody
                    ?.let { MockResponse().setHeader("Content-Type", "application/json").setBody(it) }
                    ?: MockResponse().setResponseCode(404)

                "/api/agent/a2a/v1" -> {
                    rpcRequests += request
                    rpcResponse
                }

                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()

        runtimeContext = RuntimeNetworkContext().apply {
            environment = KexEnvironment.PROD_EU_WEST
            tenantId = "payments-eu"
            accessToken = "kex-api-key"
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

    private fun jsonRpc(body: String) =
        MockResponse().setHeader("Content-Type", "application/json").setBody(body)

    @Test
    fun `fetchAgentCard reads the v1_0 agent card and its JSON-RPC interface`() = runTest {
        agentCardBody = kexAgentCard(server.url("/").toString().trimEnd('/'))

        val card = client.fetchAgentCard().getOrThrow()
        assertEquals("Kex Agent AI", card.name)
        assertEquals(1, card.skills.size)
        assertTrue(card.capabilities.streaming)
        assertEquals(server.url("/api/agent/a2a/v1").toString(), card.jsonRpcEndpoint())

        val recorded = server.takeRequest()
        assertEquals("/.well-known/agent-card.json", recorded.path)
        assertEquals("Bearer kex-api-key", recorded.getHeader("Authorization"))
    }

    @Test
    fun `a loopback endpoint in the card is rebased on the configured origin`() {
        val rebased = A2aClient.rebaseLoopback(
            "http://localhost:8081/api/agent/a2a/v1",
            "https://kex.example.org/"
        )
        assertEquals("https://kex.example.org/api/agent/a2a/v1", rebased)
        assertEquals(
            "https://a2a.example.org/api/agent/a2a/v1",
            A2aClient.rebaseLoopback("https://a2a.example.org/api/agent/a2a/v1", "https://kex.example.org/")
        )
    }

    @Test
    fun `sendMessage uses SendMessage v1_0 and unwraps result task`() = runTest {
        rpcResponse = jsonRpc(
            """
            {"jsonrpc":"2.0","id":"1","result":{"task":{
              "id":"task-42","contextId":"conv-7",
              "status":{"state":"TASK_STATE_COMPLETED","timestamp":"2026-12-15T10:00:00Z",
                "message":{"messageId":"m-1","role":"ROLE_AGENT",
                  "parts":[{"text":"Lag résorbé","mediaType":"text/markdown"}]}},
              "artifacts":[]}}}
            """.trimIndent()
        )

        val task = client.sendMessage(
            prompt = "Vérifie payments-v2",
            contextId = "conv-7",
            idempotencyKey = "idem-a2a-1"
        ).getOrThrow()
        assertEquals("task-42", task.id)
        assertEquals("conv-7", task.contextId)
        assertEquals(A2aTaskState.COMPLETED, task.status.state)
        assertEquals("Lag résorbé", task.status.message?.parts?.first()?.text)

        val req = rpcRequests.single()
        assertEquals("1.0", req.getHeader("A2A-Version"))
        val body = req.body.readUtf8()
        assertTrue(body.contains("\"method\":\"SendMessage\""))
        assertTrue(body.contains("\"role\":\"ROLE_USER\""))
        assertTrue(body.contains("\"messageId\""))
        assertTrue(!body.contains("\"kind\""))
    }

    @Test
    fun `cancelTask sends CancelTask`() = runTest {
        rpcResponse = jsonRpc(
            """{"jsonrpc":"2.0","id":"1","result":{"id":"task-42","status":{"state":"TASK_STATE_CANCELED"},"artifacts":[]}}"""
        )

        val result = client.cancelTask("task-42")
        assertEquals(A2aTaskState.CANCELED, result.getOrThrow().status.state)
        assertTrue(rpcRequests.single().body.readUtf8().contains("\"method\":\"CancelTask\""))
    }

    @Test
    fun `streamMessage parses v1_0 StreamResponse on the main endpoint`() = runTest {
        val task = """{"jsonrpc":"2.0","id":"1","result":{"task":{"id":"t-9","contextId":"c-1",""" +
            """"status":{"state":"TASK_STATE_WORKING","timestamp":"2026-12-15T10:00:00Z"}}}}"""
        val artifact = """{"jsonrpc":"2.0","id":"1","result":{"artifactUpdate":{"taskId":"t-9","contextId":"c-1",""" +
            """"artifact":{"artifactId":"art-t-9","name":"response","parts":[{"text":"Lag 18k","mediaType":"text/markdown"}]},""" +
            """"append":false,"lastChunk":false}}}"""
        val done = """{"jsonrpc":"2.0","id":"1","result":{"statusUpdate":{"taskId":"t-9","contextId":"c-1",""" +
            """"status":{"state":"TASK_STATE_COMPLETED","timestamp":"2026-12-15T10:00:02Z"}}}}"""
        rpcResponse = MockResponse()
            .setHeader("Content-Type", "text/event-stream")
            .setBody("data:$task\n\ndata:$artifact\n\ndata:$done\n\n")

        val events = client.streamMessage(prompt = "Analyse lag").toList()
        assertEquals(3, events.size)
        assertEquals("t-9", (events[0] as A2aStreamEvent.TaskSnapshot).task.id)
        assertEquals("Lag 18k", (events[1] as A2aStreamEvent.ArtifactUpdate).event.artifact.parts.first().text)
        val finalEvent = events[2] as A2aStreamEvent.StatusUpdate
        assertEquals(A2aTaskState.COMPLETED, finalEvent.event.status.state)
        assertTrue(finalEvent.event.final)

        val req = rpcRequests.single()
        assertEquals("text/event-stream", req.getHeader("Accept"))
        assertTrue(req.body.readUtf8().contains("\"method\":\"SendStreamingMessage\""))
    }

    @Test
    fun `streamMessage surfaces a JSON-RPC error answered as JSON`() = runTest {
        rpcResponse = jsonRpc(
            """{"jsonrpc":"2.0","id":"1","error":{"code":-32602,"message":"'message.role' doit valoir ROLE_USER"}}"""
        )

        val events = client.streamMessage(prompt = "x").toList()
        val error = events.single() as A2aStreamEvent.Error
        assertEquals(-32602, error.code)
        assertTrue(error.message.contains("ROLE_USER"))
    }

    @Test
    fun `getTask surfaces JSON-RPC errors as failure Result`() = runTest {
        rpcResponse = jsonRpc(
            """{"jsonrpc":"2.0","id":"1","error":{"code":-32001,"message":"Tâche A2A introuvable : missing-task"}}"""
        )

        val result = client.getTask("missing-task")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("introuvable") == true)
        assertTrue(rpcRequests.single().body.readUtf8().contains("\"method\":\"GetTask\""))
    }

    private fun kexAgentCard(publicBaseUrl: String) = """
        {
          "name": "Kex Agent AI",
          "description": "Agent SRE",
          "version": "0.44.0",
          "supportedInterfaces": [
            {"url": "$publicBaseUrl/api/agent/a2a/v1", "protocolBinding": "JSONRPC", "protocolVersion": "1.0"}
          ],
          "capabilities": {"streaming": true, "pushNotifications": false, "extendedAgentCard": false},
          "skills": [{"id": "kafka", "name": "Kafka SRE", "description": "Diagnostic", "tags": ["kafka"]}],
          "defaultInputModes": ["text/plain"],
          "defaultOutputModes": ["text/markdown"],
          "securitySchemes": {"bearer": {"httpAuthSecurityScheme": {"scheme": "Bearer"}}},
          "securityRequirements": [{"schemes": {"bearer": {"list": []}}}]
        }
    """.trimIndent()
}
