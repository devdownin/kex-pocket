package com.kex.pocket.core.network.a2a

import com.kex.pocket.core.network.KexBackendConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Client A2A v1.0 de Kex-anHarness (binding JSON-RPC 2.0).
 *
 * `kexA2aBaseUrl` est la racine du serveur : la carte se lit sur
 * `{racine}/.well-known/agent-card.json`, et l'endpoint JSON-RPC est celui que la carte déclare
 * (`supportedInterfaces`, binding `JSONRPC`, version 1.x). Sans carte lisible, on retombe sur le
 * chemin de Kex-anHarness, `{racine}/api/agent/a2a/v1`. Le streaming passe par le même endpoint
 * (`SendStreamingMessage`), comme l'exige la v1.0.
 */
@Singleton
class A2aClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    @Named("sse") private val sseOkHttpClient: OkHttpClient,
    private val json: Json,
    private val config: KexBackendConfig
) {
    private val endpointLock = Mutex()

    // SendMessage est bloquant côté Kex-anHarness (pas de returnImmediately) : la réponse arrive
    // quand le modèle a fini. Les 30 s du client REST coupaient toute réponse un peu longue.
    private val unaryClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .callTimeout(UNARY_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(UNARY_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var resolvedEndpoint: Pair<String, String>? = null

    suspend fun fetchAgentCard(baseUrl: String = config.a2aBaseUrl): Result<A2aAgentCard> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(agentCardUrl(baseUrl))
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

    /**
     * L'endpoint JSON-RPC, résolu une fois par racine. Une carte qui annonce une adresse de bouclage
     * (le `public-base-url` par défaut du serveur est `http://localhost:8081`) ne désigne pas le
     * serveur vu du téléphone : on garde alors son chemin sur l'origine configurée.
     */
    suspend fun resolveRpcEndpoint(baseUrl: String = config.a2aBaseUrl): String {
        resolvedEndpoint?.takeIf { it.first == baseUrl }?.let { return it.second }
        return endpointLock.withLock {
            resolvedEndpoint?.takeIf { it.first == baseUrl }?.let { return@withLock it.second }
            val fromCard = fetchAgentCard(baseUrl).getOrNull()?.jsonRpcEndpoint()
            val endpoint = fromCard?.let { rebaseLoopback(it, baseUrl) } ?: defaultRpcUrl(baseUrl)
            resolvedEndpoint = baseUrl to endpoint
            endpoint
        }
    }

    suspend fun sendMessage(
        prompt: String,
        contextId: String? = null,
        taskId: String? = null,
        metadata: Map<String, String> = emptyMap(),
        idempotencyKey: String? = null,
        baseUrl: String = config.a2aBaseUrl
    ): Result<A2aTask> = runCatching {
        val response = executeRpc<A2aSendMessageResponse>(
            method = "SendMessage",
            params = buildMessageParams(prompt, contextId, taskId, metadata),
            idempotencyKey = idempotencyKey,
            baseUrl = baseUrl
        )
        response.task ?: response.message?.let { reply ->
            // Réponse directe sans tâche : on la présente comme une tâche terminée portant ce message.
            A2aTask(
                id = reply.taskId ?: reply.messageId ?: "msg-${UUID.randomUUID()}",
                contextId = reply.contextId,
                status = A2aTaskStatus(state = A2aTaskState.COMPLETED, message = reply)
            )
        } ?: throw IOException("Réponse SendMessage sans tâche ni message")
    }

    suspend fun getTask(
        taskId: String,
        historyLength: Int = DEFAULT_HISTORY_LENGTH,
        baseUrl: String = config.a2aBaseUrl
    ): Result<A2aTask> = runCatching {
        executeRpc<A2aTask>(
            method = "GetTask",
            params = buildJsonObject {
                put("id", taskId)
                put("historyLength", historyLength)
            },
            baseUrl = baseUrl
        )
    }

    suspend fun cancelTask(
        taskId: String,
        baseUrl: String = config.a2aBaseUrl
    ): Result<A2aTask> = runCatching {
        executeRpc<A2aTask>(
            method = "CancelTask",
            params = buildJsonObject { put("id", taskId) },
            baseUrl = baseUrl
        )
    }

    fun streamMessage(
        prompt: String,
        contextId: String? = null,
        taskId: String? = null,
        metadata: Map<String, String> = emptyMap(),
        idempotencyKey: String? = null,
        baseUrl: String = config.a2aBaseUrl
    ): Flow<A2aStreamEvent> = stream(
        method = "SendStreamingMessage",
        params = buildMessageParams(prompt, contextId, taskId, metadata),
        idempotencyKey = idempotencyKey,
        baseUrl = baseUrl
    )

    /** Reprend le flux d'une tâche en cours, après une coupure réseau par exemple. */
    fun subscribeToTask(
        taskId: String,
        baseUrl: String = config.a2aBaseUrl
    ): Flow<A2aStreamEvent> = stream(
        method = "SubscribeToTask",
        params = buildJsonObject { put("id", taskId) },
        idempotencyKey = null,
        baseUrl = baseUrl
    )

    private fun stream(
        method: String,
        params: JsonObject,
        idempotencyKey: String?,
        baseUrl: String
    ): Flow<A2aStreamEvent> = callbackFlow {
        val endpoint = resolveRpcEndpoint(baseUrl)
        val rpcRequest = A2aJsonRpcRequest(
            id = UUID.randomUUID().toString(),
            method = method,
            params = params
        )
        val requestBuilder = Request.Builder()
            .url(endpoint)
            .post(json.encodeToString(rpcRequest).toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "text/event-stream")
            .header(VERSION_HEADER, A2A_PROTOCOL_VERSION)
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
                        if (event.isTerminal()) {
                            close()
                        }
                    }
                }

                override fun onClosed(eventSource: EventSource) {
                    close()
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    // Une erreur de validation revient en JSON et non en SSE : on lit son message
                    // JSON-RPC plutôt que « content-type invalide ».
                    val rpcError = response?.let { readRpcError(it) }
                    trySend(
                        rpcError ?: A2aStreamEvent.Error(
                            code = response?.code ?: -1,
                            message = t?.message ?: response?.message ?: "A2A stream error"
                        )
                    )
                    close()
                }
            }
        )

        awaitClose { source.cancel() }
    }

    private suspend inline fun <reified T> executeRpc(
        method: String,
        params: JsonObject,
        idempotencyKey: String? = null,
        baseUrl: String
    ): T {
        val endpoint = resolveRpcEndpoint(baseUrl)
        return withContext(Dispatchers.IO) {
            val rpcRequest = A2aJsonRpcRequest(
                id = UUID.randomUUID().toString(),
                method = method,
                params = params
            )
            val requestBuilder = Request.Builder()
                .url(endpoint)
                .post(json.encodeToString(rpcRequest).toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json")
                .header(VERSION_HEADER, A2A_PROTOCOL_VERSION)
            if (!idempotencyKey.isNullOrBlank()) {
                requestBuilder.header("Idempotency-Key", idempotencyKey)
            }

            unaryClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("A2A $method HTTP ${response.code}")
                }
                val body = response.body?.string() ?: throw IOException("Empty A2A response")
                val parsed = json.decodeFromString<A2aJsonRpcResponse<T>>(body)
                parsed.error?.let { err ->
                    throw IOException("A2A RPC error ${err.code}: ${err.message}")
                }
                parsed.result ?: throw IOException("Missing A2A result for $method")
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
                put("role", A2aRole.USER)
                put("messageId", UUID.randomUUID().toString())
                contextId?.let { put("contextId", it) }
                taskId?.let { put("taskId", it) }
                put(
                    "parts",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("text", prompt)
                                put("mediaType", "text/plain")
                            }
                        )
                    }
                )
            }
        )
        put(
            "configuration",
            buildJsonObject {
                put("acceptedOutputModes", buildJsonArray { add(JsonPrimitive("text/markdown")) })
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

    internal fun parseStreamPayload(rawData: String): A2aStreamEvent? = runCatching {
        val root = json.parseToJsonElement(rawData).jsonObject
        root["error"]?.jsonObject?.let { errorObj ->
            return@runCatching A2aStreamEvent.Error(
                code = errorObj["code"]?.jsonPrimitive?.intOrNull ?: -1,
                message = errorObj["message"]?.jsonPrimitive?.content ?: "Unknown A2A error"
            )
        }
        val result = root["result"] ?: return@runCatching null
        val response = json.decodeFromJsonElement<A2aStreamResponse>(result)
        when {
            response.statusUpdate != null -> A2aStreamEvent.StatusUpdate(response.statusUpdate)
            response.artifactUpdate != null -> A2aStreamEvent.ArtifactUpdate(response.artifactUpdate)
            response.task != null -> A2aStreamEvent.TaskSnapshot(response.task)
            response.message != null -> A2aStreamEvent.MessageReply(response.message)
            else -> null
        }
    }.getOrNull()

    private fun readRpcError(response: Response): A2aStreamEvent.Error? = runCatching {
        val body = response.body?.string().orEmpty()
        val errorObj = json.parseToJsonElement(body).jsonObject["error"]?.jsonObject ?: return null
        A2aStreamEvent.Error(
            code = errorObj["code"]?.jsonPrimitive?.intOrNull ?: response.code,
            message = errorObj["message"]?.jsonPrimitive?.content ?: "A2A stream error"
        )
    }.getOrNull()

    private fun A2aStreamEvent.isTerminal(): Boolean = when (this) {
        is A2aStreamEvent.StatusUpdate -> event.final
        is A2aStreamEvent.TaskSnapshot -> task.status.state.terminal
        is A2aStreamEvent.MessageReply -> true
        is A2aStreamEvent.Error -> true
        is A2aStreamEvent.ArtifactUpdate -> false
    }

    companion object {
        const val VERSION_HEADER = "A2A-Version"
        const val AGENT_CARD_PATH = "/.well-known/agent-card.json"
        const val DEFAULT_RPC_PATH = "/api/agent/a2a/v1"
        private const val DEFAULT_HISTORY_LENGTH = 20
        private const val UNARY_TIMEOUT_SECONDS = 180L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "::1", "[::1]", "0.0.0.0")

        internal fun agentCardUrl(baseUrl: String): String = "${origin(baseUrl)}$AGENT_CARD_PATH"

        internal fun defaultRpcUrl(baseUrl: String): String = "${origin(baseUrl)}$DEFAULT_RPC_PATH"

        internal fun rebaseLoopback(cardEndpoint: String, baseUrl: String): String {
            val card = cardEndpoint.toHttpUrlOrNull() ?: return defaultRpcUrl(baseUrl)
            if (card.host !in LOOPBACK_HOSTS) return cardEndpoint
            val base = baseUrl.toHttpUrlOrNull() ?: return cardEndpoint
            if (base.host in LOOPBACK_HOSTS) return cardEndpoint
            return card.newBuilder().scheme(base.scheme).host(base.host).port(base.port).build().toString()
        }

        /** La racine de `baseUrl` sans barre finale ; un chemin de base éventuel est conservé. */
        private fun origin(baseUrl: String): String {
            val url: HttpUrl? = baseUrl.toHttpUrlOrNull()
            return (url?.toString() ?: baseUrl).trimEnd('/')
        }
    }
}
