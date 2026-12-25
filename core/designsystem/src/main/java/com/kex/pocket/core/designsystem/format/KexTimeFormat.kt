package com.kex.pocket.core.designsystem.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Durées et heures courtes, communes à tous les graphiques. */
object KexTimeFormat {

    private const val SECOND = 1_000L
    private const val MINUTE = 60 * SECOND
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR
    private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /** « 45 s », « 12 min », « 3 h 05 », « 2 j » : une seule unité tant qu'elle suffit. */
    fun duration(millis: Long): String {
        val ms = millis.coerceAtLeast(0)
        return when {
            ms < MINUTE -> "${ms / SECOND} s"
            ms < HOUR -> "${ms / MINUTE} min"
            ms < DAY -> {
                val minutes = ms % HOUR / MINUTE
                if (minutes == 0L) "${ms / HOUR} h" else "%d h %02d".format(ms / HOUR, minutes)
            }
            else -> "${ms / DAY} j"
        }
    }

    fun clock(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        CLOCK.withZone(zone).format(Instant.ofEpochMilli(epochMs))

    /** Un retard absent n'est pas un retard nul : l'écran ne doit pas dire « à l'heure » sans mesure. */
    fun delay(delayMillis: Long?): String = when {
        delayMillis == null -> "retard : —"
        delayMillis <= 0 -> "à l'heure"
        else -> "+${duration(delayMillis)}"
    }
}
