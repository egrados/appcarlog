package com.egrados.carlog.data.repository

import com.egrados.carlog.data.local.dao.ExecutionRow
import com.egrados.carlog.data.local.dao.PlanItemWithActivity
import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.VehiclePlanItemEntity
import com.egrados.carlog.domain.model.AlertConfig
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.KmAlertType
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanStatusBuilderTest {

    private val today = LocalDate.of(2026, 9, 21)
    private val now = Instant.parse("2026-09-21T12:00:00Z")

    private fun activity(id: String, name: String) = ActivityEntity(
        id = id, userId = "u", name = name, description = null, isActive = true,
        defaultIntervalKm = null, defaultIntervalTime = null, defaultIntervalUnit = null,
        defaultRule = null, createdAt = now, updatedAt = now, deletedAt = null,
        syncState = SyncState.SYNCED,
    )

    private fun item(
        id: String,
        activityId: String,
        intervalKm: Int? = null,
        intervalTime: Int? = null,
        unit: IntervalUnit? = null,
        rule: IntervalRule? = null,
        baselineKm: Int? = null,
        baselineDate: LocalDate? = null,
        alertKmType: KmAlertType? = null,
        alertKmValue: Int? = null,
    ) = VehiclePlanItemEntity(
        id = id, userId = "u", vehicleId = "v", activityId = activityId,
        intervalKm = intervalKm, intervalTime = intervalTime, intervalUnit = unit, rule = rule,
        alertKmType = alertKmType, alertKmValue = alertKmValue, alertDaysBefore = null,
        isActive = true, baselineKm = baselineKm, baselineDate = baselineDate,
        createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.SYNCED,
    )

    private fun build(
        plan: List<PlanItemWithActivity>,
        executions: List<ExecutionRow> = emptyList(),
        currentKm: Int? = 130_250,
    ) = PlanStatusBuilder.build(plan, executions, currentKm, today, AlertConfig.DEFAULT)

    private val aceite = activity("a-aceite", "Cambio de aceite")
    private val aire = activity("a-aire", "Cambio de filtro de aire")
    private val pastillas = activity("a-pastillas", "Cambio de pastillas")

    @Test
    fun `ejemplo del mantenimiento parcial, lo no realizado conserva su estado`() {
        // Plan: aceite cada 5000 km y filtro de aire cada 10000 km; ambos hechos a 125000 km.
        val plan = listOf(
            PlanItemWithActivity(item("p1", aceite.id, 5_000, baselineKm = 125_000), aceite),
            PlanItemWithActivity(item("p2", aire.id, 10_000, baselineKm = 125_000), aire),
        )
        // Hoy (130250 km) el aceite paso su vencimiento. Se hace el aceite a 130250 km; el aire no.
        val executions = listOf(ExecutionRow(aceite.id, today, 130_250))

        val statuses = build(plan, executions)

        val byName = statuses.associateBy { it.activityName }
        // El aceite se reinicia: proximo a 135250 km.
        assertEquals(135_250, byName.getValue("Cambio de aceite").due.nextKm)
        assertEquals(DueStatus.OK, byName.getValue("Cambio de aceite").due.status)
        // El filtro de aire no se hizo: sigue calculado desde el punto de partida (135000).
        assertEquals(135_000, byName.getValue("Cambio de filtro de aire").due.nextKm)
        assertEquals(DueStatus.OK, byName.getValue("Cambio de filtro de aire").due.status)
    }

    @Test
    fun `una actividad no realizada y vencida sigue pendiente`() {
        val plan = listOf(PlanItemWithActivity(item("p1", aceite.id, 5_000, baselineKm = 120_000), aceite))
        val statuses = build(plan)
        assertEquals(DueStatus.OVERDUE, statuses.single().due.status)
    }

    @Test
    fun `una ejecucion registrada reemplaza al punto de partida`() {
        val plan = listOf(PlanItemWithActivity(item("p1", aceite.id, 5_000, baselineKm = 100_000), aceite))
        val executions = listOf(
            ExecutionRow(aceite.id, LocalDate.of(2026, 6, 10), 125_000),
            ExecutionRow(aceite.id, LocalDate.of(2025, 1, 10), 110_000),
        )
        val due = build(plan, executions, currentKm = 127_500).single().due
        assertEquals(130_000, due.nextKm)
        assertEquals(2_500, due.remainingKm)
    }

    @Test
    fun `una ejecucion de otra actividad no afecta el calculo`() {
        val plan = listOf(PlanItemWithActivity(item("p1", aceite.id, 5_000, baselineKm = 125_000), aceite))
        val executions = listOf(ExecutionRow(aire.id, today, 130_250))
        val due = build(plan, executions).single().due
        assertEquals(130_000, due.nextKm)
        assertEquals(DueStatus.OVERDUE, due.status)
    }

    @Test
    fun `sin punto de partida ni ejecuciones queda sin datos`() {
        val plan = listOf(PlanItemWithActivity(item("p1", aceite.id, 5_000), aceite))
        assertEquals(DueStatus.NO_DATA, build(plan).single().due.status)
    }

    @Test
    fun `una actividad sin intervalo no es periodica`() {
        val plan = listOf(PlanItemWithActivity(item("p1", pastillas.id), pastillas))
        assertEquals(DueStatus.NOT_PERIODIC, build(plan).single().due.status)
    }

    @Test
    fun `la alerta propia del elemento tiene prioridad sobre la de por defecto`() {
        // Con 129000 km faltan 1000: OK con el umbral por defecto (500 km), proximo con 20%.
        val base = item("p1", aceite.id, 5_000, baselineKm = 125_000)
        val conDefecto = build(listOf(PlanItemWithActivity(base, aceite)), currentKm = 129_000)
        val propia = base.copy(alertKmType = KmAlertType.PERCENT, alertKmValue = 80)
        val conPropia = build(listOf(PlanItemWithActivity(propia, aceite)), currentKm = 129_000)
        assertEquals(DueStatus.OK, conDefecto.single().due.status)
        assertEquals(DueStatus.UPCOMING, conPropia.single().due.status)
    }

    @Test
    fun `se omite el elemento cuya actividad aun no se descargo`() {
        val plan = listOf(PlanItemWithActivity(item("p1", aceite.id, 5_000, baselineKm = 125_000), null))
        assertTrue(build(plan).isEmpty())
    }

    @Test
    fun `se ordena por urgencia`() {
        val plan = listOf(
            PlanItemWithActivity(item("p1", aceite.id, 5_000, baselineKm = 128_000), aceite), // OK
            PlanItemWithActivity(item("p2", aire.id, 10_000, baselineKm = 120_000), aire), // vencido
            PlanItemWithActivity(item("p3", pastillas.id), pastillas), // no periodica
        )
        val orden = build(plan).map { it.activityName }
        assertEquals(
            listOf("Cambio de filtro de aire", "Cambio de aceite", "Cambio de pastillas"),
            orden,
        )
    }
}
