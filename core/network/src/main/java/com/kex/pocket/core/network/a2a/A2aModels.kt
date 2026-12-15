package com.kex.pocket.core.network.a2a

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Modèles du protocole A2A v1.0 (binding JSON-RPC 2.0), tels que Kex-anHarness les publie : noms de
 * champs camelCase du `a2a.proto` normatif, états `TASK_STATE_*`, rôles `ROLE_*`, parties sans `kind`.
 */
const val A2A_PROTOCOL_VERSION = "1.0"

@Serializable
data class A2aAgentCard(
    val name: String,
    val description: String = "",
    val version: String = "",
    val supportedInterfaces: List<A2aInterface> = emptyList(),
    val capabilities: A2aCapabilities = A2aCapabilities(),
    val skills: List<A2aSkill> = emptyList(),
    val defaultInputModes: List<String> = emptyList(),
    val defaultOutputModes: List<String> = emptyList()
) {
    /** L'interface JSON-RPC en version 1.x, comme la choisit le client A2A du serveur ; null sinon. */
    fun jsonRpcEndpoint(): String? = supportedInterfaces.firstOrNull {
        it.protocolBinding.equals("JSONRPC", ignoreCase = true) &&
            it.protocolVersion.startsWith("1.") &&
            it.url.isNotBlank()
    }?.url?.trim()
}

@Serializable
data class A2aInterface(
    val url: String = "",
    val protocolBinding: String = "",
    val protocolVersion: String = "",
    val tenant: String? = null
)

@Serializable
data class A2aCapabilities(
    val streaming: Boolean = false,
    val pushNotifications: Boolean = false,
    val extendedAgentCard: Boolean = false
)

@Serializable
data class A2aSkill(
    val id: String,
    val name: String,
    val description: String = "",
    val tags: List<String> = emptyList(),
    val examples: List<String> = emptyList()
)

@Serializable
data class A2aJsonRpcRequest(
    val jsonrpc: String = "2.0",
    val id: String,
    val method: String,
    val params: JsonElement
)

@Serializable
data class A2aJsonRpcResponse<T>(
    val jsonrpc: String = "2.0",
    val id: JsonElement? = null,
    val result: T? = null,
    val error: A2aJsonRpcError? = null
)

@Serializable
data class A2aJsonRpcError(
    val code: Int,
    val message: String,
    val data: JsonElement? = null
)

/**
 * États v1.0. Un état inconnu, absent ou d'une version antérieure se lit [UNSPECIFIED] au lieu
 * de faire échouer tout le décodage : une réponse illisible s'affichait « passerelle injoignable ».
 */
@Serializable(with = A2aTaskStateSerializer::class)
enum class A2aTaskState(val wire: String, val terminal: Boolean) {
    SUBMITTED("TASK_STATE_SUBMITTED", false),
    WORKING("TASK_STATE_WORKING", false),
    INPUT_REQUIRED("TASK_STATE_INPUT_REQUIRED", false),
    AUTH_REQUIRED("TASK_STATE_AUTH_REQUIRED", false),
    COMPLETED("TASK_STATE_COMPLETED", true),
    FAILED("TASK_STATE_FAILED", true),
    CANCELED("TASK_STATE_CANCELED", true),
    REJECTED("TASK_STATE_REJECTED", true),
    UNSPECIFIED("TASK_STATE_UNSPECIFIED", false);

    companion object {
        fun fromWire(raw: String?): A2aTaskState {
            if (raw.isNullOrBlank()) return UNSPECIFIED
            val normalized = raw.trim().uppercase().replace('-', '_')
                .let { if (it.startsWith("TASK_STATE_")) it else "TASK_STATE_$it" }
            return entries.firstOrNull { it.wire == normalized } ?: UNSPECIFIED
        }
    }
}

object A2aTaskStateSerializer : KSerializer<A2aTaskState> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("A2aTaskState", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: A2aTaskState) = encoder.encodeString(value.wire)

    override fun deserialize(decoder: Decoder): A2aTaskState = A2aTaskState.fromWire(decoder.decodeString())
}

object A2aRole {
    const val USER = "ROLE_USER"
    const val AGENT = "ROLE_AGENT"

    fun isUser(role: String?): Boolean =
        role.equals(USER, ignoreCase = true) || role.equals("user", ignoreCase = true)
}

/**
 * Une partie v1.0 : exactement l'un de `text`, `data`, `raw`, `url`. `data` peut être n'importe
 * quelle valeur JSON (une vue A2UI est une liste), d'où [JsonElement].
 */
@Serializable
data class A2aPart(
    val text: String? = null,
    val data: JsonElement? = null,
    val url: String? = null,
    val mediaType: String? = null,
    val metadata: JsonObject? = null
)

@Serializable
data class A2aMessage(
    val role: String,
    val parts: List<A2aPart> = emptyList(),
    val messageId: String? = null,
    val contextId: String? = null,
    val taskId: String? = null,
    val metadata: JsonObject? = null
)

@Serializable
data class A2aTaskStatus(
    val state: A2aTaskState = A2aTaskState.UNSPECIFIED,
    val message: A2aMessage? = null,
    val timestamp: String? = null
)

@Serializable
data class A2aArtifact(
    val artifactId: String,
    val name: String? = null,
    val description: String? = null,
    val parts: List<A2aPart> = emptyList(),
    val metadata: JsonObject? = null
)

@Serializable
data class A2aTask(
    val id: String,
    val contextId: String? = null,
    val status: A2aTaskStatus = A2aTaskStatus(),
    val artifacts: List<A2aArtifact> = emptyList(),
    val history: List<A2aMessage> = emptyList(),
    val metadata: JsonObject? = null
)

/** `SendMessageResponse` : une tâche ou, pour une réponse immédiate, un message. */
@Serializable
data class A2aSendMessageResponse(
    val task: A2aTask? = null,
    val message: A2aMessage? = null
)

@Serializable
data class A2aTaskStatusUpdateEvent(
    val taskId: String,
    val contextId: String? = null,
    val status: A2aTaskStatus
) {
    /** La v1.0 n'a plus de champ `final` : c'est l'état terminal qui clôt le flux. */
    val final: Boolean get() = status.state.terminal
}

@Serializable
data class A2aTaskArtifactUpdateEvent(
    val taskId: String,
    val contextId: String? = null,
    val artifact: A2aArtifact,
    val append: Boolean = false,
    val lastChunk: Boolean = false
)

/** `StreamResponse` v1.0 : un seul des quatre champs est présent. */
@Serializable
data class A2aStreamResponse(
    val task: A2aTask? = null,
    val message: A2aMessage? = null,
    val statusUpdate: A2aTaskStatusUpdateEvent? = null,
    val artifactUpdate: A2aTaskArtifactUpdateEvent? = null
)

sealed interface A2aStreamEvent {
    data class StatusUpdate(val event: A2aTaskStatusUpdateEvent) : A2aStreamEvent
    data class ArtifactUpdate(val event: A2aTaskArtifactUpdateEvent) : A2aStreamEvent
    data class TaskSnapshot(val task: A2aTask) : A2aStreamEvent
    data class MessageReply(val message: A2aMessage) : A2aStreamEvent
    data class Error(val code: Int, val message: String) : A2aStreamEvent
}
