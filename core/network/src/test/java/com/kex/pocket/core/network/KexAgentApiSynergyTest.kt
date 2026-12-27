package com.kex.pocket.core.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class KexAgentApiSynergyTest {

    private lateinit var server: MockWebServer
    private lateinit var runtimeContext: RuntimeNetworkContext
    private lateinit var api: KexAgentApi

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        runtimeContext = RuntimeNetworkContext()
        val client = OkHttpClient.Builder()
            .addInterceptor(DynamicBaseUrlInterceptor { runtimeContext.apiBaseUrlOverride })
            .addInterceptor(AuthTokenInterceptor { runtimeContext.accessToken })
            .build()
        api = Retrofit.Builder()
            .baseUrl("https://placeholder.kex.invalid/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(KexAgentApi::class.java)
        runtimeContext.apiBaseUrlOverride = server.url("/").toString()
        runtimeContext.accessToken = "test-bearer-token"
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun getWhoAmI_and_dynamicBaseUrlOverride_workTogether() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"name":"alice","tenant":"ops","roles":["OPERATOR","CHAT"],"features":{"proposals":true,"amis":false}}""")
        )

        val whoami = api.getWhoAmI()
        val recorded = server.takeRequest()

        assertEquals("/api/agent/whoami", recorded.path)
        assertEquals("Bearer test-bearer-token", recorded.getHeader("Authorization"))
        assertEquals("alice", whoami.name)
        assertEquals("ops", whoami.tenant)
        assertEquals(listOf("OPERATOR", "CHAT"), whoami.roles)
        assertTrue(whoami.features["proposals"] == true)
    }

    @Test
    fun approveDecision_and_proposals_forwardIdempotencyKeyHeader() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"id":"dec-1","status":"APPROVED"}""")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"id":"prop-1","componentId":"order-service","state":"APPROVED","revision":2}""")
        )

        api.approveDecision("dec-1", idempotencyKey = "idem-123")
        val decReq = server.takeRequest()
        assertEquals("/api/agent/supervision/decisions/dec-1/approve", decReq.path)
        assertEquals("idem-123", decReq.getHeader("Idempotency-Key"))

        val proposal = api.approveProposal("prop-1", idempotencyKey = "idem-456")
        val propReq = server.takeRequest()
        assertEquals("/api/agent/supervision/proposals/prop-1/approve", propReq.path)
        assertEquals("idem-456", propReq.getHeader("Idempotency-Key"))
        assertEquals("order-service", proposal.componentId)
        assertEquals("APPROVED", proposal.state)
    }
}
