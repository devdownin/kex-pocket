package com.kex.pocket.data

import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.LagTrend
import com.kex.pocket.core.model.TopicCatalog
import com.kex.pocket.core.model.TopicLag
import com.kex.pocket.core.network.KafkaMapper
import com.kex.pocket.core.network.KexAgentApi
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/** La vue Kafka du serveur, relayée des outils MCP de Kafka SQL Explorer. */
@Singleton
class ProdKafkaRepository @Inject constructor(private val api: KexAgentApi) : KafkaRepository {

    override suspend fun topics(environment: KexEnvironment): TopicCatalog = read(
        onFailure = { TopicCatalog(readAtEpochMs = System.currentTimeMillis(), unavailable = it) }
    ) { KafkaMapper.toCatalog(api.getTopics(), System.currentTimeMillis()) }

    override suspend fun topicLag(topic: String): TopicLag = read(
        onFailure = { TopicLag(topic = topic, unavailable = it) }
    ) { KafkaMapper.toTopicLag(api.getTopicLag(topic)) }

    override suspend fun lagTrend(topic: String, groupId: String): LagTrend = read(
        onFailure = { LagTrend(unavailable = it) }
    ) { KafkaMapper.toTrend(api.getLagTrend(topic, groupId)) }

    private suspend fun <T> read(onFailure: (String) -> T, block: suspend () -> T): T =
        runCatching { block() }.getOrElse { error ->
            if (error is CancellationException) throw error
            onFailure(error.unavailableReason(missing = "Ce serveur n'expose pas la vue Kafka."))
        }
}
