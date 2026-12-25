package com.kex.pocket.data

import com.kex.pocket.core.model.GroupLag
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.LagTrend
import com.kex.pocket.core.model.LagVerdict
import com.kex.pocket.core.model.TopicCatalog
import com.kex.pocket.core.model.TopicLag
import com.kex.pocket.core.model.TopicSummary
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/** Topics de démonstration du flavor `mock`, cohérents avec les processus et les incidents simulés. */
@Singleton
class MockKafkaRepository @Inject constructor() : KafkaRepository {

    override suspend fun topics(environment: KexEnvironment): TopicCatalog {
        delay(READ_DELAY_MS)
        val now = System.currentTimeMillis()
        val topics = listOf(
            TopicSummary("payments-v2", 12, 12_418_902, now - 2 * SECOND_MS),
            TopicSummary("orders.created", 12, 8_204_311, now - SECOND_MS),
            TopicSummary("billing.invoices", 6, 1_962_040, now - 9 * SECOND_MS),
            TopicSummary("webhooks.outbound", 6, 744_128, now - 40 * SECOND_MS),
            TopicSummary("payments-v2.dlq", 3, 1_284, now - 6 * MINUTE_MS, deadLetter = true),
            TopicSummary("reporting.exports", 3, null, null)
        )
        return TopicCatalog(
            topics = if (environment == KexEnvironment.PROD_EU_WEST) topics else topics.filter { it.name.startsWith("orders") },
            readAtEpochMs = now
        )
    }

    override suspend fun topicLag(topic: String): TopicLag {
        delay(READ_DELAY_MS)
        return when (topic) {
            "payments-v2" -> TopicLag(
                topic = topic,
                groups = listOf(
                    GroupLag(
                        groupId = "payments-v2-cg",
                        verdict = LagVerdict.STALLED,
                        recordLag = 1_241_890,
                        lagMillis = 14 * MINUTE_MS,
                        explanation = "Des messages attendent et aucun membre n'est assigné."
                    ),
                    GroupLag("fraud-scoring", LagVerdict.BEHIND, 48_200, 40 * SECOND_MS),
                    GroupLag("payments-audit", LagVerdict.CAUGHT_UP, 0, 0)
                )
            )
            "reporting.exports" -> TopicLag(
                topic = topic,
                groups = listOf(GroupLag("reporting-loader", LagVerdict.UNKNOWN, explanation = "Offsets du groupe illisibles."))
            )
            "payments-v2.dlq" -> TopicLag(topic = topic)
            else -> TopicLag(topic = topic, groups = listOf(GroupLag("$topic-cg", LagVerdict.CAUGHT_UP, 0, 0)))
        }
    }

    override suspend fun lagTrend(topic: String, groupId: String): LagTrend {
        delay(READ_DELAY_MS)
        val since = System.currentTimeMillis() - 5 * MINUTE_MS
        return when (groupId) {
            "payments-v2-cg" -> LagTrend(lagChange = 312_000, producedPerSecond = 1_040.0, consumedPerSecond = 0.0, sinceEpochMs = since)
            "fraud-scoring" -> LagTrend(lagChange = -9_600, producedPerSecond = 1_040.0, consumedPerSecond = 1_072.0, sinceEpochMs = since)
            else -> LagTrend(unavailable = "Pas encore de second relevé à comparer.")
        }
    }

    private companion object {
        const val READ_DELAY_MS = 300L
        const val SECOND_MS = 1_000L
        const val MINUTE_MS = 60 * SECOND_MS
    }
}
