package com.kex.pocket.core.network.a2a

import com.kex.pocket.core.network.KexBackendConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class A2aClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    @Named("sse") private val sseOkHttpClient: OkHttpClient,
    private val json: Json,
    private val config: KexBackendConfig
) {
    suspend fun fetchAgentCard(baseUrl: String = config.a2aBaseUrl): Result<A2aAgentCard> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${baseUrl.trimEnd('/')}/.well-known/agent.json"
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .header("Accept", "application/json")
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("AgentCard HTTP ${response.code}")
                    }
                    val body = response.body?.string()
                        ?: throw IOException("Empty AgentCard response")
                    json.decodeFromString<A2aAgentCard>(body)
                }
            }
        }

    suspend fun sendMessage(
        prompt: String,
        contextId: String? = null,
        taskId: String? = null,
        metadata: Map<String, String> = emptyMap(),
        idempotencyKey: String? = null,
        baseUrl: String = config.a2aBaseUrl
    ): Result<A2aTask> = executeTaskRpc(
        method = "message/send",
        params = buildMessageParams(prompt, contextId, taskId, metadata),
        idempotencyKey = idempotencyKey,
        baseUrl = baseUrl
    )

    suspend fun getTask(
        taskId: String,
        historyLength: Int = DEFAULT_HISTORY_LENGTH,
        baseUrl: String = config.a2aBaseUrl
    ): Result<A2aTask> = executeTaskRpc(
        method = "tasks/get",
        params = buildJsonObject {
            put("id", taskId)
            put("historyLength", historyLength)
        },
        baseUrl = baseUrl
    )

    suspend fun cancelTask(
        taskId: String,
        baseUrl: String = config.a2aBaseUrl
    ): Result<A2aTask> = executeTaskRpc(
        method = "tasks/cancel",
        params = buildJsonObject { put("id", taskId) },
        baseUrl = baseUrl
    )

    fun streamMessage(
        prompt: String,
        contextId: String? = null,
        taskId: String? = null,
        metadata: Map<String, String> = emptyMap(),
        idempotencyKey: String? = null,
        baseUrl: String = config.a2aBaseUrl
    ): Flow<A2aStreamEvent> = callbackFlow {
        val rpcRequest = A2aJsonRpcRequest(
            id = UUID.randomUUID().toString(),
            method = "message/stream",
            params = buildMessageParams(prompt, contextId, taskId, metadata)
        )
        val payload = json.encodeToString(rpcRequest)
        val requestBuilder = Request.Builder()
            .url(baseUrl)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "text/event-stream")
        if (!idempotencyKey.isNullOrBlank()) {
            requestBuilder.header("Idempotency-Key", idempotencyKey)
        }

        val factory = EventSources.createFactory(sseOkHttpClient)
        val source = factory.newEventSource(
            requestBuilder.build(),
            object : EventSourceListener() {
                override fun onEvent(
                    eventSource: EventSource,
                    id: String?,
                    type: String?,
                    data: String
                ) {
                    parseStreamPayload(data)?.let { event ->
                        trySend(event)
                        if (event is A2aStreamEvent.StatusUpdate && event.event.final) {
                            close()
                        }
                    }
                }

                override fun onClosed(eventSource: EventSource) {
                    close()
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    val code = response?.code ?: -1
                    val msg = t?.message ?: response?.message ?: "A2A stream error"
                    trySend(A2aStreamEvent.Error(code = code, message = msg))
                    close()
                }
            }
        )

        awaitClose { source.cancel() }
    }

    private suspend fun executeTaskRpc(
        method: String,
        params: JsonObject,
        idempotencyKey: String? = null,
        baseUrl: String
    ): Result<A2aTask> = withContext(Dispatchers.IO) {
        runCatching {
            val rpcRequest = A2aJsonRpcRequest(
                id = UUID.randomUUID().toString(),
                method = method,
                params = params
            )
            val requestBuilder = Request.Builder()
                .url(baseUrl)
                .post(json.encodeToString(rpcRequest).toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json")
            if (!idempotencyKey.isNullOrBlank()) {
                requestBuilder.header("Idempotency-Key", idempotencyKey)
            }

            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("A2A $method HTTP ${response.code}")
                }
                val body = response.body?.string() ?: throw IOException("Empty A2A response")
                val parsed = json.decodeFromString<A2aJsonRpcResponse<A2aTask>>(body)
                parsed.error?.let { err ->
                    throw IOException("A2A RPC error ${err.code}: ${err.message}")
                }
                parsed.result ?: throw IOException("Missing A2A task result for $method")
            }
        }
    }

    private fun buildMessageParams(
        prompt: String,
        contextId: String?,
        taskId: String?,
        metadata: Map<String, String>
    ): JsonObject = buildJsonObject {
        put(
            "message",
            buildJsonObject {
                put("role", "user")
                put("messageId", UUID.randomUUID().toString())
                contextId?.let { put("contextId", it) }
                taskId?.let { put("taskId", it) }
                put(
                    "parts",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("kind", "text")
                                put("text", prompt)
                            }
                        )
                    }
                )
            }
        )
        if (metadata.isNotEmpty()) {
            put(
                "metadata",
                buildJsonObject {
                    metadata.forEach { (k, v) -> put(k, JsonPrimitive(v)) }
                }
            )
        }
    }

    private fun parseStreamPayload(rawData: String): A2aStreamEvent? = runCatching {
        val root = json.parseToJsonElement(rawData).jsonObject
        val errorObj = root["error"]?.jsonObject
        if (errorObj != null) {
            return@runCatching A2aStreamEvent.Error(
                code = errorObj["code"]?.jsonPrimitive?.intOrNull ?: -1,
                message = errorObj["message"]?.jsonPrimitive?.content ?: "Unknown A2A error"
            )
        }
        val result = root["result"]?.jsonObject ?: root
        when {
            "artifact" in result -> A2aStreamEvent.ArtifactUpdate(
                json.decodeFromJsonElement<A2aTaskArtifactUpdateEvent>(result)
            )

            "status" in result && "taskId" in result -> A2aStreamEvent.StatusUpdate(
                json.decodeFromJsonElement<A2aTaskStatusUpdateEvent>(result)
            )

            "id" in result && "status" in result -> A2aStreamEvent.TaskSnapshot(
                json.decodeFromJsonElement<A2aTask>(result)
            )

            else -> null
        }
    }.getOrNull()

    companion object {
        private const val DEFAULT_HISTORY_LENGTH = 20
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
