package com.kex.pocket.core.network

import com.kex.pocket.core.model.LagVerdict
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixtures écrites d'après `KafkaTopics`, `KafkaTopicLag` et `KafkaReading` de Kex-anHarness. */
class KafkaMapperTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `un topic non mesuré n'est pas un topic vide`() {
        val catalog = KafkaMapper.toCatalog(
            json.decodeFromString(
                """
                {"topics":[
                  {"name":"orders","partitions":6,"records":{"value":42,"measured":true,"reason":null},
                   "lastActivityMs":{"value":1765800000000,"measured":true,"reason":null},"deadLetter":false},
                  {"name":"orders.dlq","partitions":1,"records":{"value":null,"measured":false,"reason":"illisible"},
                   "lastActivityMs":{"value":0,"measured":false,"reason":"illisible"},"deadLetter":true}],
                 "coverage":{"complete":true,"stopReason":"EXHAUSTED","notReached":[],"detail":null},
                 "warnings":[],"truncated":false,"unavailable":null}
                """
            ),
            nowEpochMs = 7L
        )

        assertEquals(listOf(42L, null), catalog.topics.map { it.records })
        assertEquals(listOf(1_765_800_000_000L, null), catalog.topics.map { it.lastActivityEpochMs })
        assertNull(catalog.partialReason)
        assertNull(catalog.unavailable)
    }

    @Test
    fun `une vue indisponible garde sa raison et un relevé partiel le dit`() {
        val unavailable = KafkaMapper.toCatalog(
            json.decodeFromString(
                """{"topics":[],"coverage":{"complete":false,"stopReason":"NOT_REPORTED","notReached":[],"detail":null},
                    "warnings":[],"truncated":false,"unavailable":"Aucune connexion MCP configurée"}"""
            ),
            nowEpochMs = 0L
        )
        assertEquals("Aucune connexion MCP configurée", unavailable.unavailable)
        assertNull(unavailable.partialReason)

        val partial = KafkaCoverageDto(complete = false, stopReason = "TIMEOUT", notReached = listOf("a", "b"))
        assertEquals(
            "Relevé partiel, non lus : a, b",
            KafkaMapper.toCatalog(KafkaTopicsDto(coverage = partial), nowEpochMs = 0L).partialReason
        )
    }

    @Test
    fun `le verdict vient du serveur et un verdict inconnu n'est jamais à jour`() {
        val lag = KafkaMapper.toTopicLag(
            json.decodeFromString(
                """
                {"topic":"orders","groups":[
                  {"groupId":"ok","state":"STABLE","recordLag":{"value":0,"measured":true},"lagMillis":{"value":0,"measured":true},
                   "partitionsWithoutCommit":0,"verdict":"CAUGHT_UP","explanation":null,"error":null},
                  {"groupId":"neuf","verdict":"VERDICT_FUTUR","recordLag":{"value":null,"measured":false,"reason":"x"}},
                  {"groupId":"bloque","verdict":"STALLED","recordLag":{"value":900,"measured":true},"error":"délai dépassé"}],
                 "groupsExamined":3,"groupsInCluster":5,"worstVerdict":"STALLED","coverage":null,"warnings":[],
                 "truncated":false,"unavailable":null}
                """
            )
        )

        assertEquals(listOf("bloque", "neuf", "ok"), lag.groups.map { it.groupId })
        assertEquals(listOf(LagVerdict.STALLED, LagVerdict.UNKNOWN, LagVerdict.CAUGHT_UP), lag.groups.map { it.verdict })
        assertEquals(listOf(900L, null, 0L), lag.groups.map { it.recordLag })
        assertEquals("Relevé impossible : délai dépassé", lag.groups.first().explanation)
        assertEquals("Groupes examinés : 3 sur 5.", lag.partialReason)
    }

    @Test
    fun `une tendance sans second relevé donne la raison plutôt qu'un lag stable`() {
        val first = KafkaMapper.toTrend(
            json.decodeFromString("""{"tool":"t","data":{"lagChange":{"value":null,"measured":false,"reason":"premier relevé"}}}""")
        )
        assertEquals("premier relevé", first.unavailable)

        val second = KafkaMapper.toTrend(
            json.decodeFromString(
                """{"data":{"lagChange":{"value":-12,"measured":true},"producerRecordsPerSecond":{"value":1.5,"measured":true},
                    "consumerRecordsPerSecond":{"value":null,"measured":false,"reason":"x"},"previousAtMs":{"value":99,"measured":true}}}"""
            )
        )
        assertNull(second.unavailable)
        assertEquals(-12L, second.lagChange)
        assertEquals(1.5, second.producedPerSecond!!, 0.0)
        assertNull(second.consumedPerSecond)
        assertEquals(99L, second.sinceEpochMs)
        assertTrue(KafkaMapper.toTrend(KafkaLagTrendDto()).unavailable != null)
    }
}
