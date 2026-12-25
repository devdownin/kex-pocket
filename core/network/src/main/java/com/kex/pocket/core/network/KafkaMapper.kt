package com.kex.pocket.core.network

import com.kex.pocket.core.model.GroupLag
import com.kex.pocket.core.model.LagTrend
import com.kex.pocket.core.model.LagVerdict
import com.kex.pocket.core.model.TopicCatalog
import com.kex.pocket.core.model.TopicLag
import com.kex.pocket.core.model.TopicSummary
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * Traduit la vue Kafka du serveur. Une mesure absente reste `null`, un relevé partiel le dit, et le
 * verdict de lag vient de l'outil : rien n'est recalculé ici.
 */
object KafkaMapper {

    fun toCatalog(dto: KafkaTopicsDto, nowEpochMs: Long) = TopicCatalog(
        topics = dto.topics.map {
            TopicSummary(
                name = it.name,
                partitions = it.partitions,
                records = it.records.asLong(),
                lastActivityEpochMs = it.lastActivityMs.asLong(),
                deadLetter = it.deadLetter
            )
        },
        readAtEpochMs = nowEpochMs,
        partialReason = partialReason(dto.coverage, dto.truncated),
        unavailable = dto.unavailable
    )

    fun toTopicLag(dto: KafkaTopicLagDto): TopicLag {
        val skippedGroups = dto.groupsInCluster - dto.groupsExamined
        return TopicLag(
            topic = dto.topic,
            groups = dto.groups.map(::groupLag).sortedWith(compareBy({ it.verdict }, { -(it.recordLag ?: -1L) }, { it.groupId })),
            partialReason = partialReason(dto.coverage, dto.truncated)
                ?: "Groupes examinés : ${dto.groupsExamined} sur ${dto.groupsInCluster}.".takeIf { skippedGroups > 0 },
            unavailable = dto.unavailable
        )
    }

    fun toTrend(dto: KafkaLagTrendDto): LagTrend {
        val data = dto.data ?: return LagTrend(unavailable = dto.unavailable ?: "Aucune tendance rendue par le serveur.")
        val change = data.lagChange.asLong()
        val produced = data.producerRecordsPerSecond.asDouble()
        val consumed = data.consumerRecordsPerSecond.asDouble()
        if (change == null && produced == null && consumed == null) {
            return LagTrend(unavailable = data.lagChange?.reason ?: "Pas encore de second relevé à comparer.")
        }
        return LagTrend(
            lagChange = change,
            producedPerSecond = produced,
            consumedPerSecond = consumed,
            sinceEpochMs = data.previousAtMs.asLong()
        )
    }

    private fun groupLag(dto: KafkaGroupLagDto) = GroupLag(
        groupId = dto.groupId ?: "Groupe sans nom",
        verdict = LagVerdict.entries.firstOrNull { it.name == dto.verdict } ?: LagVerdict.UNKNOWN,
        recordLag = dto.recordLag.asLong(),
        lagMillis = dto.lagMillis.asLong(),
        explanation = dto.error?.let { "Relevé impossible : $it" } ?: dto.explanation
    )

    /** Une couverture non rendue n'est pas un relevé partiel : on n'en dit rien plutôt que d'alarmer. */
    private fun partialReason(coverage: KafkaCoverageDto?, truncated: Boolean): String? {
        val declared = coverage?.stopReason != null && coverage.stopReason != "NOT_REPORTED"
        return when {
            coverage != null && declared && !coverage.complete -> when {
                coverage.detail != null -> "Relevé partiel : ${coverage.detail}"
                coverage.notReached.isNotEmpty() -> "Relevé partiel, non lus : ${coverage.notReached.joinToString(limit = MAX_NAMED)}"
                else -> "Relevé partiel : il s'est arrêté avant la fin."
            }
            truncated -> "Liste tronquée par le serveur."
            else -> null
        }
    }

    private fun MeasuredDto?.asDouble(): Double? =
        this?.takeIf { it.measured }?.value?.let { (it as? JsonPrimitive)?.doubleOrNull }

    private fun MeasuredDto?.asLong(): Long? = asDouble()?.toLong()

    private const val MAX_NAMED = 3
}
