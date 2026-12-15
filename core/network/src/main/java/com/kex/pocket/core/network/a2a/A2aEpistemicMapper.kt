package com.kex.pocket.core.network.a2a

import com.kex.pocket.core.model.AgentContextBanner
import com.kex.pocket.core.model.AgentMessage
import com.kex.pocket.core.model.AgentRecommendationCta
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.EpistemicBlockData
import com.kex.pocket.core.model.EpistemicType
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.InvestigationStep
import com.kex.pocket.core.model.InvestigationStepState
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.QuickPrompt
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

object A2aEpistemicMapper {

    fun mapTaskStateToAgentState(state: A2aTaskState): AgentState = when (state) {
        A2aTaskState.SUBMITTED,
        A2aTaskState.WORKING -> AgentState.INVESTIGATING

        A2aTaskState.INPUT_REQUIRED,
        A2aTaskState.AUTH_REQUIRED -> AgentState.WAITING_APPROVAL
        A2aTaskState.COMPLETED -> AgentState.ACTIVE
        A2aTaskState.CANCELED -> AgentState.PAUSED
        A2aTaskState.FAILED,
        A2aTaskState.REJECTED,
        A2aTaskState.UNSPECIFIED -> AgentState.ERROR
    }

    fun mapTaskStateToInvestigationStatus(state: A2aTaskState): InvestigationStatus = when (state) {
        A2aTaskState.SUBMITTED -> InvestigationStatus.QUEUED
        A2aTaskState.WORKING -> InvestigationStatus.RUNNING
        A2aTaskState.INPUT_REQUIRED,
        A2aTaskState.AUTH_REQUIRED -> InvestigationStatus.WAITING_APPROVAL
        A2aTaskState.COMPLETED -> InvestigationStatus.COMPLETED
        A2aTaskState.FAILED,
        A2aTaskState.REJECTED -> InvestigationStatus.FAILED
        A2aTaskState.CANCELED,
        A2aTaskState.UNSPECIFIED -> InvestigationStatus.INTERRUPTED
    }

    fun mapAgentCardToQuickPrompts(card: A2aAgentCard): List<QuickPrompt> {
        val prompts = mutableListOf<QuickPrompt>()
        card.skills.forEach { skill ->
            val example = skill.examples.firstOrNull()
                ?: skill.description.ifBlank { "Analyser ${skill.name}" }
            prompts.add(
                QuickPrompt(
                    id = "a2a-${skill.id}",
                    label = skill.name,
                    promptText = example
                )
            )
        }
        return prompts
    }

    fun mapAgentCardToContextBanner(
        card: A2aAgentCard,
        entityId: String,
        state: AgentState
    ): AgentContextBanner = AgentContextBanner(
        entityId = entityId,
        title = card.name.ifBlank { "Kex-Core (A2A)" },
        agentState = state,
        activeSkill = card.skills.firstOrNull()?.name ?: "SRE Diagnostics",
        mcpTools = card.skills.flatMap { it.tags }.distinct().ifEmpty { listOf("a2a-jsonrpc", "mcp") }
    )

    fun mapA2aMessageToAgentMessage(
        message: A2aMessage,
        taskState: A2aTaskState? = null,
        senderFallback: String = "Kex-Core",
        timestampLabel: String = "À l'instant"
    ): AgentMessage {
        val textSegments = mutableListOf<String>()
        val epistemicBlocks = mutableListOf<EpistemicBlockData>()
        var cta: AgentRecommendationCta? = null

        message.parts.forEach { part ->
            // v1.0 : une partie se reconnaît au champ qu'elle porte (`text` ou `data`), plus à `kind`.
            part.text?.takeIf { it.isNotBlank() }?.let(textSegments::add)
            val data = part.data as? JsonObject ?: return@forEach
            parseEpistemicBlock(data)?.let(epistemicBlocks::add)
            if (cta == null) {
                cta = parseRecommendationCta(data, taskState)
            }
        }

        val liveStatus = when (taskState) {
            A2aTaskState.SUBMITTED -> "A2A · Soumis"
            A2aTaskState.WORKING -> "A2A · En cours"
            A2aTaskState.INPUT_REQUIRED -> "A2A · Approbation requise"
            A2aTaskState.AUTH_REQUIRED -> "A2A · Authentification requise"
            A2aTaskState.COMPLETED -> "A2A · Terminé"
            A2aTaskState.FAILED -> "A2A · Échec"
            A2aTaskState.REJECTED -> "A2A · Refusé"
            A2aTaskState.CANCELED -> "A2A · Interrompu"
            A2aTaskState.UNSPECIFIED,
            null -> null
        }

        return AgentMessage(
            id = message.messageId ?: "a2a-${UUID.randomUUID()}",
            isFromUser = A2aRole.isUser(message.role),
            senderLabel = if (A2aRole.isUser(message.role)) "@vous" else senderFallback,
            timestampLabel = timestampLabel,
            text = textSegments.joinToString("\n").ifBlank { null },
            epistemicBlocks = epistemicBlocks,
            recommendationCta = cta,
            liveStatusLabel = liveStatus
        )
    }

    fun mapA2aTaskToInvestigation(
        task: A2aTask,
        environment: KexEnvironment,
        nowEpochMs: Long
    ): Investigation {
        val status = mapTaskStateToInvestigationStatus(task.status.state)
        val steps = task.artifacts.mapIndexed { idx, artifact ->
            mapArtifactToStep(
                artifact = artifact,
                idx = idx,
                isLast = idx == task.artifacts.lastIndex,
                status = status
            )
        }
        val title = resolveInvestigationTitle(task)
        val conclusion = task.status.message?.parts?.firstNotNullOfOrNull { it.text }
            ?: task.artifacts.lastOrNull()?.parts?.firstNotNullOfOrNull { it.text }

        return Investigation(
            id = task.id,
            numericCode = "#${task.id.takeLast(6).uppercase()}",
            environment = environment,
            title = title,
            objective = task.metadata?.stringField("objective") ?: title,
            application = task.metadata?.stringField("application") ?: "kex-anharness",
            skillName = task.metadata?.stringField("skill_name") ?: "A2A Agent",
            status = status,
            startedAtLabel = task.status.timestamp ?: "À l'instant",
            durationLabel = if (status == InvestigationStatus.COMPLETED) "Terminé" else "En cours",
            progressPercent = resolveInvestigationProgress(status, steps.isEmpty()),
            mcpTools = steps.map { it.mcpTool }.distinct().ifEmpty { listOf("a2a") },
            steps = steps,
            conclusion = conclusion,
            linkedIncidentId = task.metadata?.stringField("incident_id"),
            linkedActionId = task.metadata?.stringField("action_id"),
            serverTimestampEpochMs = nowEpochMs,
            fetchedAtEpochMs = nowEpochMs
        )
    }

    private fun mapArtifactToStep(
        artifact: A2aArtifact,
        idx: Int,
        isLast: Boolean,
        status: InvestigationStatus
    ): InvestigationStep {
        val summary = artifact.parts.firstNotNullOfOrNull { it.text }
            ?: artifact.description
            ?: "Artefact A2A"
        val rawJson = artifact.parts.firstNotNullOfOrNull { it.data?.toString() } ?: summary
        val stepState = when {
            status == InvestigationStatus.FAILED && isLast -> InvestigationStepState.FAILED
            status == InvestigationStatus.RUNNING && isLast -> InvestigationStepState.RUNNING
            else -> InvestigationStepState.DONE
        }
        return InvestigationStep(
            id = artifact.artifactId,
            index = idx + 1,
            title = artifact.name ?: "Étape A2A #${idx + 1}",
            state = stepState,
            durationLabel = null,
            progressPercent = if (stepState == InvestigationStepState.DONE) 100 else null,
            mcpTool = artifact.metadata?.stringField("mcp_tool") ?: "a2a",
            summary = summary,
            rawOutput = rawJson
        )
    }

    private fun resolveInvestigationTitle(task: A2aTask): String =
        task.metadata?.stringField("title")
            ?: task.history.firstOrNull { A2aRole.isUser(it.role) }
                ?.parts?.firstNotNullOfOrNull { it.text }?.take(64)
            ?: "Investigation A2A #${task.id.take(8)}"

    private fun resolveInvestigationProgress(status: InvestigationStatus, noSteps: Boolean): Int? = when (status) {
        InvestigationStatus.COMPLETED -> 100
        InvestigationStatus.QUEUED -> 5
        InvestigationStatus.RUNNING -> if (noSteps) 25 else 70
        InvestigationStatus.WAITING_APPROVAL -> 90
        InvestigationStatus.FAILED,
        InvestigationStatus.INTERRUPTED -> null
    }

    private fun parseEpistemicBlock(data: JsonObject): EpistemicBlockData? {
        val rawType = data.stringField("epistemic_type") ?: data.stringField("type") ?: return null
        val type = EpistemicType.entries.firstOrNull { it.name.equals(rawType, ignoreCase = true) }
            ?: return null
        val content = data.stringField("content")
            ?: data.stringField("summary")
            ?: data.stringField("message")
            ?: return null
        return EpistemicBlockData(
            type = type,
            source = data.stringField("source"),
            content = content
        )
    }

    private fun parseRecommendationCta(
        data: JsonObject,
        taskState: A2aTaskState?
    ): AgentRecommendationCta? {
        val actionId = data.stringField("action_id") ?: return null
        val isApprovalPrompt = taskState == A2aTaskState.INPUT_REQUIRED ||
            data.stringField("epistemic_type").equals("RECOMMENDATION", ignoreCase = true)
        if (!isApprovalPrompt) return null
        return AgentRecommendationCta(
            actionId = actionId,
            title = data.stringField("action_title")
                ?: data.stringField("title")
                ?: "Action proposée ($actionId)",
            buttonLabel = data.stringField("button_label") ?: "Ouvrir la validation"
        )
    }

    private fun JsonObject.stringField(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
}
