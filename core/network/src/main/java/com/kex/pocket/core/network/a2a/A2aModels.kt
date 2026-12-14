package com.kex.pocket.core.network.a2a

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class A2aAgentCard(
    val name: String,
    val description: String = "",
    val url: String = "",
    val version: String = "1.0.0",
    val capabilities: A2aCapabilities = A2aCapabilities(),
    val skills: List<A2aSkill> = emptyList()
)

@Serializable
data class A2aCapabilities(
    val streaming: Boolean = true,
    val pushNotifications: Boolean = false,
    val stateTransitionHistory: Boolean = true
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
    val id: String? = null,
    val result: T? = null,
    val error: A2aJsonRpcError? = null
)

@Serializable
data class A2aJsonRpcError(
    val code: Int,
    val message: String,
    val data: JsonElement? = null
)

@Serializable
enum class A2aTaskState {
    @SerialName("submitted")
    SUBMITTED,

    @SerialName("working")
    WORKING,

    @SerialName("input-required")
    INPUT_REQUIRED,

    @SerialName("completed")
    COMPLETED,

    @SerialName("canceled")
    CANCELED,

    @SerialName("failed")
    FAILED,

    @SerialName("unknown")
    UNKNOWN
}

@Serializable
data class A2aPart(
    val kind: String = "text",
    val text: String? = null,
    val data: JsonObject? = null,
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
    val state: A2aTaskState = A2aTaskState.UNKNOWN,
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

@Serializable
data class A2aTaskStatusUpdateEvent(
    val taskId: String,
    val contextId: String? = null,
    val status: A2aTaskStatus,
    val final: Boolean = false
)

@Serializable
data class A2aTaskArtifactUpdateEvent(
    val taskId: String,
    val contextId: String? = null,
    val artifact: A2aArtifact,
    val append: Boolean = false,
    val lastChunk: Boolean = false
)

sealed interface A2aStreamEvent {
    data class StatusUpdate(val event: A2aTaskStatusUpdateEvent) : A2aStreamEvent
    data class ArtifactUpdate(val event: A2aTaskArtifactUpdateEvent) : A2aStreamEvent
    data class TaskSnapshot(val task: A2aTask) : A2aStreamEvent
    data class Error(val code: Int, val message: String) : A2aStreamEvent
}
