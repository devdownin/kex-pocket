package com.kex.pocket.core.network.a2a

import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.EpistemicType
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.KexEnvironment
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class A2aEpistemicMapperTest {

    @Test
    fun `maps A2A task states to domain AgentState and InvestigationStatus`() {
        assertEquals(AgentState.INVESTIGATING, A2aEpistemicMapper.mapTaskStateToAgentState(A2aTaskState.WORKING))
        assertEquals(AgentState.WAITING_APPROVAL, A2aEpistemicMapper.mapTaskStateToAgentState(A2aTaskState.INPUT_REQUIRED))
        assertEquals(AgentState.ACTIVE, A2aEpistemicMapper.mapTaskStateToAgentState(A2aTaskState.COMPLETED))
        assertEquals(AgentState.ERROR, A2aEpistemicMapper.mapTaskStateToAgentState(A2aTaskState.FAILED))

        assertEquals(InvestigationStatus.QUEUED, A2aEpistemicMapper.mapTaskStateToInvestigationStatus(A2aTaskState.SUBMITTED))
        assertEquals(
            InvestigationStatus.WAITING_APPROVAL,
            A2aEpistemicMapper.mapTaskStateToInvestigationStatus(A2aTaskState.INPUT_REQUIRED)
        )
        assertEquals(InvestigationStatus.COMPLETED, A2aEpistemicMapper.mapTaskStateToInvestigationStatus(A2aTaskState.COMPLETED))
    }

    @Test
    fun `maps AgentCard skills to QuickPrompts and ContextBanner`() {
        val card = A2aAgentCard(
            name = "Kex-Core SRE",
            skills = listOf(
                A2aSkill(
                    id = "kafka-lag",
                    name = "Kafka Lag Diagnostic",
                    tags = listOf("kafka", "mcp-prometheus"),
                    examples = listOf("Diagnostique le lag Kafka sur payments-v2")
                )
            )
        )

        val prompts = A2aEpistemicMapper.mapAgentCardToQuickPrompts(card)
        assertEquals(1, prompts.size)
        assertEquals("Kafka Lag Diagnostic", prompts.first().label)
        assertEquals("Diagnostique le lag Kafka sur payments-v2", prompts.first().promptText)

        val banner = A2aEpistemicMapper.mapAgentCardToContextBanner(card, "INC-204", AgentState.INVESTIGATING)
        assertEquals("Kex-Core SRE", banner.title)
        assertEquals("INC-204", banner.entityId)
        assertTrue(banner.mcpTools.contains("mcp-prometheus"))
    }

    @Test
    fun `maps epistemic DataPart and INPUT_REQUIRED action CTA`() {
        val msg = A2aMessage(
            role = "agent",
            messageId = "msg-1",
            parts = listOf(
                A2aPart(kind = "text", text = "Diagnostic consolidé sur broker #3."),
                A2aPart(
                    kind = "data",
                    data = buildJsonObject {
                        put("epistemic_type", "RECOMMENDATION")
                        put("source", "mcp-kafka")
                        put("content", "Basculer la partition leader hors de broker-3.")
                        put("action_id", "ACT-901")
                        put("action_title", "Bascule Broker #3")
                    }
                )
            )
        )

        val mapped = A2aEpistemicMapper.mapA2aMessageToAgentMessage(
            message = msg,
            taskState = A2aTaskState.INPUT_REQUIRED
        )

        assertEquals("Diagnostic consolidé sur broker #3.", mapped.text)
        assertEquals(1, mapped.epistemicBlocks.size)
        assertEquals(EpistemicType.RECOMMENDATION, mapped.epistemicBlocks.first().type)
        assertNotNull(mapped.recommendationCta)
        assertEquals("ACT-901", mapped.recommendationCta?.actionId)
        assertEquals("A2A · Approbation requise", mapped.liveStatusLabel)
    }

    @Test
    fun `maps A2aTask artifacts into Investigation steps`() {
        val task = A2aTask(
            id = "task-inv-99",
            status = A2aTaskStatus(
                state = A2aTaskState.COMPLETED,
                message = A2aMessage(
                    role = "agent",
                    parts = listOf(A2aPart(kind = "text", text = "Cause racine confirmée."))
                )
            ),
            artifacts = listOf(
                A2aArtifact(
                    artifactId = "art-1",
                    name = "Collecte métriques Kafka",
                    parts = listOf(A2aPart(kind = "text", text = "Lag = 18420 msgs")),
                    metadata = buildJsonObject { put("mcp_tool", "prometheus") }
                )
            ),
            metadata = buildJsonObject {
                put("title", "Analyse lag payments-v2")
                put("incident_id", "INC-204")
            }
        )

        val inv = A2aEpistemicMapper.mapA2aTaskToInvestigation(task, KexEnvironment.PROD_EU_WEST, 1_000L)
        assertEquals("task-inv-99", inv.id)
        assertEquals(InvestigationStatus.COMPLETED, inv.status)
        assertEquals(100, inv.progressPercent)
        assertEquals(1, inv.steps.size)
        assertEquals("prometheus", inv.steps.first().mcpTool)
        assertEquals("INC-204", inv.linkedIncidentId)
    }
}
