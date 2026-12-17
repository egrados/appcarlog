package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.AlertConfig
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.KmAlert
import com.egrados.carlog.domain.model.PlanSpec
import com.egrados.carlog.domain.model.Reference
import com.egrados.carlog.domain.model.TimeInterval
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DueCalculatorTest {

    private val today = LocalDate.of(2026, 9, 21)
    private val kmPlan = PlanSpec(intervalKm = 5_000, interval = null, rule = null)
    private val alert500 = AlertConfig(KmAlert.Remaining(500), daysBefore = 15)

    // --- Por kilometraje (sección 15.2) ---

    @Test
    fun `faltan 2500 km cuando el actual es 127500 y la ultima vez fue a 125000`() {
        val r = DueCalculator.calculate(kmPlan, Reference(125_000, null), 127_500, today, alert500)
        assertEquals(130_000, r.nextKm)
        assertEquals(2_500, r.remainingKm)
        assertEquals(DueStatus.OK, r.status)
    }

    @Test
    fun `proximo cuando faltan exactamente 500 km`() {
        val r = DueCalculator.calculate(kmPlan, Reference(125_000, null), 129_500, today, alert500)
        assertEquals(500, r.remainingKm)
        assertEquals(DueStatus.UPCOMING, r.status)
    }

    @Test
    fun `sigue OK cuando faltan 501 km`() {
        val r = DueCalculator.calculate(kmPlan, Reference(125_000, null), 129_499, today, alert500)
        assertEquals(DueStatus.OK, r.status)
    }

    @Test
    fun `pendiente cuando el kilometraje actual supera al programado`() {
        val r = DueCalculator.calculate(kmPlan, Reference(125_000, null), 130_500, today, alert500)
        assertEquals(-500, r.remainingKm)
        assertEquals(DueStatus.OVERDUE, r.status)
    }

    @Test
    fun `pendiente cuando se alcanza exactamente el kilometraje programado`() {
        val r = DueCalculator.calculate(kmPlan, Reference(125_000, null), 130_000, today, alert500)
        assertEquals(DueStatus.OVERDUE, r.status)
    }

    @Test
    fun `el proximo se recalcula con el kilometraje real de la ultima intervencion`() {
        val r = DueCalculator.calculate(kmPlan, Reference(130_200, null), 130_250, today, alert500)
        assertEquals(135_200, r.nextKm)
        assertEquals(DueStatus.OK, r.status)
    }

    @Test
    fun `alerta por porcentaje del intervalo`() {
        val percent90 = AlertConfig(KmAlert.Percent(90), daysBefore = 15)
        // Ultima vez 125000, intervalo 5000: el 90% se alcanza a los 129500.
        val antes = DueCalculator.calculate(kmPlan, Reference(125_000, null), 129_499, today, percent90)
        val justo = DueCalculator.calculate(kmPlan, Reference(125_000, null), 129_500, today, percent90)
        assertEquals(DueStatus.OK, antes.status)
        assertEquals(DueStatus.UPCOMING, justo.status)
    }

    // --- Por tiempo (sección 15.3) ---

    @Test
    fun `por tiempo calcula la fecha y los dias restantes`() {
        val plan = PlanSpec(null, TimeInterval(6, IntervalUnit.MONTHS), null)
        val r = DueCalculator.calculate(plan, Reference(null, LocalDate.of(2026, 6, 10)), null, today, alert500)
        assertEquals(LocalDate.of(2026, 12, 10), r.nextDate)
        assertEquals(80L, r.remainingDays)
        assertEquals(DueStatus.OK, r.status)
    }

    @Test
    fun `por tiempo es proximo dentro del umbral de dias`() {
        val plan = PlanSpec(null, TimeInterval(6, IntervalUnit.MONTHS), null)
        val r = DueCalculator.calculate(plan, Reference(null, LocalDate.of(2026, 3, 30)), null, today, alert500)
        // Vence el 30/09/2026: faltan 9 dias, dentro del umbral de 15.
        assertEquals(9L, r.remainingDays)
        assertEquals(DueStatus.UPCOMING, r.status)
    }

    @Test
    fun `por tiempo esta pendiente el dia del vencimiento`() {
        val plan = PlanSpec(null, TimeInterval(6, IntervalUnit.MONTHS), null)
        val r = DueCalculator.calculate(plan, Reference(null, LocalDate.of(2026, 3, 21)), null, today, alert500)
        assertEquals(0L, r.remainingDays)
        assertEquals(DueStatus.OVERDUE, r.status)
    }

    @Test
    fun `intervalo en dias`() {
        val plan = PlanSpec(null, TimeInterval(90, IntervalUnit.DAYS), null)
        val r = DueCalculator.calculate(plan, Reference(null, LocalDate.of(2026, 9, 1)), null, today, alert500)
        assertEquals(LocalDate.of(2026, 11, 30), r.nextDate)
    }

    @Test
    fun `sumar meses usa el ultimo dia del mes cuando el dia no existe`() {
        val interval = TimeInterval(1, IntervalUnit.MONTHS)
        assertEquals(LocalDate.of(2026, 2, 28), DueCalculator.addInterval(LocalDate.of(2026, 1, 31), interval))
        assertEquals(LocalDate.of(2028, 2, 29), DueCalculator.addInterval(LocalDate.of(2028, 1, 31), interval))
    }

    // --- Lo que ocurra primero (sección 15.4) ---

    private val firstPlan = PlanSpec(5_000, TimeInterval(6, IntervalUnit.MONTHS), IntervalRule.FIRST)

    @Test
    fun `ejemplo de la especificacion, lo que ocurra primero esta OK`() {
        val ref = Reference(125_000, LocalDate.of(2026, 6, 10))
        val r = DueCalculator.calculate(firstPlan, ref, 127_500, today, alert500)
        assertEquals(130_000, r.nextKm)
        assertEquals(2_500, r.remainingKm)
        assertEquals(LocalDate.of(2026, 12, 10), r.nextDate)
        assertEquals(80L, r.remainingDays)
        assertEquals(DueStatus.OK, r.status)
    }

    @Test
    fun `lo que ocurra primero toma el criterio mas urgente, el kilometraje`() {
        val ref = Reference(125_000, LocalDate.of(2026, 6, 10))
        val r = DueCalculator.calculate(firstPlan, ref, 130_100, today, alert500)
        assertEquals(DueStatus.OVERDUE, r.status)
    }

    @Test
    fun `lo que ocurra primero toma el criterio mas urgente, el tiempo`() {
        val ref = Reference(125_000, LocalDate.of(2026, 3, 10))
        val r = DueCalculator.calculate(firstPlan, ref, 125_100, today, alert500)
        // Por tiempo vencio el 10/09/2026; por km faltan 4900.
        assertEquals(DueStatus.OVERDUE, r.status)
    }

    @Test
    fun `con regla KM se ignora el intervalo de tiempo`() {
        val plan = PlanSpec(5_000, TimeInterval(6, IntervalUnit.MONTHS), IntervalRule.KM)
        val ref = Reference(125_000, LocalDate.of(2020, 1, 1))
        val r = DueCalculator.calculate(plan, ref, 126_000, today, alert500)
        assertNull(r.nextDate)
        assertEquals(DueStatus.OK, r.status)
    }

    @Test
    fun `con regla TIME se ignora el intervalo de kilometraje`() {
        val plan = PlanSpec(5_000, TimeInterval(6, IntervalUnit.MONTHS), IntervalRule.TIME)
        val ref = Reference(100_000, LocalDate.of(2026, 6, 10))
        val r = DueCalculator.calculate(plan, ref, 200_000, today, alert500)
        assertNull(r.nextKm)
        assertEquals(DueStatus.OK, r.status)
    }

    @Test
    fun `si solo se conoce un criterio se usa ese`() {
        // Referencia solo con fecha: el criterio de km no se puede calcular.
        val ref = Reference(null, LocalDate.of(2026, 3, 21))
        val r = DueCalculator.calculate(firstPlan, ref, 127_500, today, alert500)
        assertNull(r.nextKm)
        assertEquals(DueStatus.OVERDUE, r.status)
    }

    // --- Sin datos / no periodica (sección 15.1 y 15.6) ---

    @Test
    fun `sin referencia el estado es sin datos`() {
        val r = DueCalculator.calculate(kmPlan, null, 127_500, today, alert500)
        assertEquals(DueStatus.NO_DATA, r.status)
        assertNull(r.nextKm)
    }

    @Test
    fun `sin kilometraje actual muestra el proximo pero queda sin datos`() {
        val r = DueCalculator.calculate(kmPlan, Reference(125_000, null), null, today, alert500)
        assertEquals(130_000, r.nextKm)
        assertNull(r.remainingKm)
        assertEquals(DueStatus.NO_DATA, r.status)
    }

    @Test
    fun `sin intervalo la actividad no es periodica y no genera estado`() {
        val plan = PlanSpec(null, null, null)
        val r = DueCalculator.calculate(plan, Reference(125_000, null), 300_000, today, alert500)
        assertEquals(DueStatus.NOT_PERIODIC, r.status)
    }

    @Test
    fun `intervalos en cero se consideran no periodicos`() {
        val plan = PlanSpec(0, TimeInterval(0, IntervalUnit.MONTHS), null)
        val r = DueCalculator.calculate(plan, Reference(125_000, null), 300_000, today, alert500)
        assertEquals(DueStatus.NOT_PERIODIC, r.status)
    }

    // --- Referencia: ultima ejecucion o punto de partida (sección 15.1 y 8) ---

    @Test
    fun `la ultima ejecucion reemplaza al punto de partida`() {
        val baseline = Reference(120_000, LocalDate.of(2025, 1, 1))
        val executions = listOf(Reference(125_000, LocalDate.of(2026, 6, 10)))
        assertEquals(executions[0], DueCalculator.latestReference(executions, baseline))
    }

    @Test
    fun `sin ejecuciones se usa el punto de partida`() {
        val baseline = Reference(120_000, LocalDate.of(2025, 1, 1))
        assertEquals(baseline, DueCalculator.latestReference(emptyList(), baseline))
    }

    @Test
    fun `sin ejecuciones ni punto de partida no hay referencia`() {
        assertNull(DueCalculator.latestReference(emptyList(), null))
        assertNull(DueCalculator.latestReference(emptyList(), Reference(null, null)))
    }

    @Test
    fun `registrar una ejecucion anterior no cambia la referencia`() {
        val reciente = Reference(130_000, LocalDate.of(2026, 9, 1))
        val antigua = Reference(110_000, LocalDate.of(2025, 3, 1))
        assertEquals(reciente, DueCalculator.latestReference(listOf(antigua, reciente), null))
        assertEquals(reciente, DueCalculator.latestReference(listOf(reciente, antigua), null))
    }

    @Test
    fun `con la misma fecha gana el mayor kilometraje`() {
        val a = Reference(130_000, LocalDate.of(2026, 9, 1))
        val b = Reference(130_400, LocalDate.of(2026, 9, 1))
        assertEquals(b, DueCalculator.latestReference(listOf(a, b), null))
    }
}
