package com.kex.pocket.core.model

/**
 * Verdict de lag d'un groupe, tel que Kafka SQL Explorer le rend : l'app le traduit, elle ne le
 * recalcule jamais. Du plus grave au plus calme ; un verdict illisible vaut [UNKNOWN].
 */
enum class LagVerdict(val label: String) {
    STALLED("À l'arrêt"),
    BEHIND("En retard"),
    PARTIAL("Relevé partiel"),
    AHEAD("Offset hors du topic"),
    UNKNOWN("Non mesuré"),
    CAUGHT_UP("À jour")
}

/** @param records nombre de messages ; `null` quand le topic n'a pas pu être mesuré, ce qui n'est pas « vide » */
data class TopicSummary(
    val name: String,
    val partitions: Int,
    val records: Long? = null,
    val lastActivityEpochMs: Long? = null,
    val deadLetter: Boolean = false
)

/**
 * @param partialReason ce que le relevé n'a pas couvert, quand il s'est arrêté avant la fin
 * @param unavailable pourquoi la liste est vide ; sans ce motif elle se lirait « aucun topic »
 */
data class TopicCatalog(
    val topics: List<TopicSummary> = emptyList(),
    val readAtEpochMs: Long,
    val partialReason: String? = null,
    val unavailable: String? = null
)

data class GroupLag(
    val groupId: String,
    val verdict: LagVerdict,
    val recordLag: Long? = null,
    val lagMillis: Long? = null,
    val explanation: String? = null
)

data class TopicLag(
    val topic: String,
    val groups: List<GroupLag> = emptyList(),
    val partialReason: String? = null,
    val unavailable: String? = null
)

/** L'écart entre deux relevés du même groupe : deux points, pas une série. */
data class LagTrend(
    val lagChange: Long? = null,
    val producedPerSecond: Double? = null,
    val consumedPerSecond: Double? = null,
    val sinceEpochMs: Long? = null,
    val unavailable: String? = null
)
