package com.kex.pocket.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.kex.pocket.core.designsystem.components.MilestoneState
import com.kex.pocket.core.designsystem.components.ToolCallOutcome
import com.kex.pocket.core.designsystem.components.barFraction
import com.kex.pocket.core.designsystem.components.delaySegments
import com.kex.pocket.core.designsystem.components.expiryState
import com.kex.pocket.core.designsystem.components.laneSpan
import com.kex.pocket.core.designsystem.components.lifecycleMilestones
import com.kex.pocket.core.designsystem.components.outcome
import com.kex.pocket.core.designsystem.components.outcomeLabel
import com.kex.pocket.core.designsystem.components.percentLabel
import com.kex.pocket.core.designsystem.components.phaseTotals
import com.kex.pocket.core.designsystem.components.rateLabel
import com.kex.pocket.core.designsystem.components.riskLabel
import com.kex.pocket.core.designsystem.components.trendLabel
import com.kex.pocket.core.designsystem.format.KexTimeFormat
import com.kex.pocket.core.designsystem.theme.ArgosDarkColors
import com.kex.pocket.core.designsystem.theme.ArgosLightColors
import com.kex.pocket.core.designsystem.theme.DarkKexColors
import com.kex.pocket.core.designsystem.theme.KexColorTokens
import com.kex.pocket.core.designsystem.theme.LightKexColors
import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.HistoryPoint
import com.kex.pocket.core.model.InvestigationPhase
import com.kex.pocket.core.model.InvestigationPhaseKind
import com.kex.pocket.core.model.InvestigationStep
import com.kex.pocket.core.model.InvestigationStepState
import com.kex.pocket.core.model.LagTrend
import com.kex.pocket.core.model.ProcessState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

/** Ce que les graphiques affirment, vérifié sans les dessiner. */
class ChartLogicTest {

    private val minute = 60_000L
    private val hour = 60 * minute
    private val now = 100 * hour

    @Test
    fun `une alerte se place sur les 24 dernières heures`() {
        val span = laneSpan(now - 6 * hour, now, now)!!
        assertEquals(0.75f, span.start, 0.001f)
        assertEquals(1f, span.end, 0.001f)
        assertFalse(span.startsBefore)
        assertTrue(laneSpan(now - 30 * hour, now - hour, now)!!.startsBefore)
    }

    @Test
    fun `sans date ou hors fenêtre, aucune barre n'est dessinée`() {
        assertNull(laneSpan(null, now, now))
        assertNull(laneSpan(now - hour, null, now))
        assertNull(laneSpan(now - 40 * hour, now - 30 * hour, now))
    }

    @Test
    fun `l'échéance suit l'horloge et dit quand elle est passée`() {
        val proposed = now - 20 * minute
        val expires = now + 10 * minute
        assertEquals("10 min", expiryState(proposed, expires, now).label)
        assertEquals(1f / 3, expiryState(proposed, expires, now).remainingFraction!!, 0.001f)
        assertTrue(expiryState(proposed, expires, expires - minute).isUrgent)
        assertEquals("expirée", expiryState(proposed, expires, expires).label)
    }

    @Test
    fun `sans échéance, l'écran ne dit pas zéro seconde`() {
        val none = expiryState(now, null, now)
        assertEquals("sans échéance", none.label)
        assertNull(none.remainingFraction)
        assertFalse(none.isUrgent)
        assertNull(expiryState(null, now + hour, now).remainingFraction)
    }

    @Test
    fun `une valeur absente se dit, elle ne vaut pas zéro`() {
        assertEquals("non chiffrée", percentLabel(null))
        assertEquals("0 %", percentLabel(0))
        assertEquals("non déclaré", riskLabel(null, ActionRisk.HIGH))
        assertEquals("N2 modéré", riskLabel(2, ActionRisk.MODERATE))
        assertEquals("retard : —", KexTimeFormat.delay(null))
        assertEquals("à l'heure", KexTimeFormat.delay(0))
        assertEquals("+14 min", KexTimeFormat.delay(14 * minute))
    }

    @Test
    fun `les durées gardent une ou deux unités`() {
        val labels = listOf(45_000L, 12 * minute, 3 * hour, 3 * hour + 5 * minute, 49 * hour, -5L).map(KexTimeFormat::duration)
        assertEquals(listOf("45 s", "12 min", "3 h", "3 h 05", "2 j", "0 s"), labels)
        assertEquals("04:00", KexTimeFormat.clock(now, ZoneOffset.UTC))
    }

    @Test
    fun `un état visité deux fois cumule ses durées`() {
        fun phase(state: String, from: Long, to: Long?) =
            InvestigationPhase(state, state, InvestigationPhaseKind.WORK, now + from * minute, to?.let { now + it * minute })
        val totals = phaseTotals(listOf(phase("A", 0, 2), phase("B", 2, 3), phase("A", 3, null)), now + 10 * minute)

        assertEquals(listOf("A", "B"), totals.map { it.label })
        assertEquals(9 * minute, totals[0].millis)
        assertEquals(2, totals[0].visits)
    }

    @Test
    fun `réussir un appel n'est pas mesurer`() {
        fun step(state: InvestigationStepState, measured: Boolean?) =
            InvestigationStep("s", 1, "outil", state, null, null, "mcp", "", "{}", measured = measured)
        assertEquals(ToolCallOutcome.MEASURED, step(InvestigationStepState.DONE, true).outcome())
        assertEquals(ToolCallOutcome.NOT_MEASURED, step(InvestigationStepState.DONE, false).outcome())
        assertEquals(ToolCallOutcome.REFUSED, step(InvestigationStepState.REFUSED, false).outcome())
        assertEquals(ToolCallOutcome.UNKNOWN, step(InvestigationStepState.UNKNOWN, null).outcome())
        assertEquals("1 refusé", ToolCallOutcome.REFUSED.counted(1))
        assertEquals("3 réussis", ToolCallOutcome.MEASURED.counted(3))
    }

    @Test
    fun `les jalons d'une décision s'arrêtent où elle s'est arrêtée`() {
        fun states(lifecycle: ActionLifecycleSteps) = lifecycleMilestones(lifecycle).map { it.second }
        val done = MilestoneState.DONE
        val failed = MilestoneState.FAILED
        val notReached = MilestoneState.NOT_REACHED

        assertEquals(listOf(done, failed, notReached, notReached), states(ActionLifecycleSteps("t0", rejectedAt = "t1")))
        assertEquals(listOf(done, done, failed, notReached), states(ActionLifecycleSteps("t0", approvedAt = "t1", failedAt = "t2")))
        assertEquals(
            listOf(done, done, done, failed),
            states(ActionLifecycleSteps("t0", approvedAt = "t1", executedAt = "t2", failedAt = "t3"))
        )
    }

    @Test
    fun `un retard absent coupe la courbe au lieu de tomber à zéro`() {
        val points = listOf(10L, 20L, null, 30L).mapIndexed { index, delay ->
            HistoryPoint(atEpochMs = index.toLong(), state = ProcessState.OK, delayMillis = delay)
        }

        assertEquals(listOf(listOf(0, 1), listOf(3)), delaySegments(points).map { segment -> segment.map { it.index } })
        assertEquals(emptyList<Any>(), delaySegments(points.map { it.copy(delayMillis = null) }))
    }

    @Test
    fun `une valeur non mesurée n'a pas de barre et zéro en a une vide`() {
        assertEquals(null, barFraction(null, 10L))
        assertEquals(null, barFraction(0L, 0L))
        assertEquals(0f, barFraction(0L, 10L))
        assertEquals(0.5f, barFraction(5L, 10L))
    }

    @Test
    fun `la tendance dit le sens du lag ou qu'elle ne le connaît pas`() {
        assertEquals("Variation du lag non mesurée", trendLabel(LagTrend(producedPerSecond = 4.0)))
        assertEquals("Le lag a monté de 40", trendLabel(LagTrend(lagChange = 40)))
        assertEquals("Le lag a baissé de 40", trendLabel(LagTrend(lagChange = -40)))
        assertEquals("0,4/s", rateLabel(0.4))
        assertEquals("0/s", rateLabel(0.0))
    }

    @Test
    fun `une décision rejetée ou en échec ne se lit pas comme proposée ou approuvée`() {
        assertEquals("rejetée", outcomeLabel(ActionLifecycleSteps("t0", rejectedAt = "t1")))
        assertEquals("en échec", outcomeLabel(ActionLifecycleSteps("t0", approvedAt = "t1", failedAt = "t2")))
        assertEquals("exécutée", outcomeLabel(ActionLifecycleSteps("t0", approvedAt = "t1", executedAt = "t2")))
    }

    @Test
    fun `chaque couleur d'état reste lisible en texte dans les deux thèmes`() {
        listOf(DarkKexColors, LightKexColors, ArgosDarkColors, ArgosLightColors).forEach { colors ->
            colors.accents().forEach { (name, accent) ->
                val tint = accent.copy(alpha = 0.16f).compositeOver(colors.surface)
                mapOf("surface" to colors.surface, "fond" to colors.background, "teinte" to tint).forEach { (place, background) ->
                    assertReadable("$name sur $place, sombre=${colors.isDark}", accent, background)
                }
                assertReadable("texte sur aplat $name, sombre=${colors.isDark}", colors.onAccent, accent)
            }
            assertReadable("texte secondaire, sombre=${colors.isDark}", colors.onSurfaceSecondary, colors.surfaceElevated)
        }
    }

    private fun KexColorTokens.accents() = mapOf(
        "cyan" to cyan,
        "emerald" to emerald,
        "amber" to amber,
        "crimson" to crimson,
        "violet" to violet,
        "indigo" to indigo,
        "slate" to slate
    )

    private fun assertReadable(what: String, text: Color, background: Color) {
        val (light, dark) = listOf(text.luminance(), background.luminance()).sortedDescending()
        val contrast = (light + 0.05f) / (dark + 0.05f)
        assertTrue("$what : contraste $contrast", contrast >= 4.5f)
    }
}
