package com.egrados.carlog.data.repository

import androidx.test.core.app.ApplicationProvider
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.FuelType
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.PlanField
import com.egrados.carlog.domain.model.PlanItemConfig
import com.egrados.carlog.domain.model.PlanSaveResult
import com.egrados.carlog.domain.model.TimeInterval
import com.egrados.carlog.domain.model.VehicleInput
import com.egrados.carlog.domain.model.VehicleSaveResult
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlanRepositoryTest {

    private lateinit var fx: RepositoryFixture
    private lateinit var vehicleId: String

    @Before
    fun setUp() = runBlocking {
        fx = RepositoryFixture(ApplicationProvider.getApplicationContext())
        vehicleId = (
            fx.vehicles.create(VehicleInput("ABC-123", "Hyundai", "Refine", 2015, FuelType.DIESEL, null, 130_250))
                as VehicleSaveResult.Saved
            ).id
        fx.activity("a-aceite", "Cambio de aceite", km = 5_000, months = 6, rule = IntervalRule.FIRST)
        fx.activity("a-aire", "Cambio de filtro de aire", km = 10_000, months = 12, rule = IntervalRule.FIRST)
        fx.activity("a-pastillas", "Cambio de pastillas")
        fx.activity("a-vieja", "Actividad desactivada", km = 1_000, isActive = false)
        fx.trigger.count = 0
    }

    @After
    fun tearDown() = fx.close()

    private suspend fun items() = fx.planStatus.observePlan(vehicleId).first()

    // --- Crear el plan desde los valores por defecto ---

    @Test
    fun `crear desde valores por defecto copia los intervalos de cada actividad`() = runBlocking {
        val created = fx.plan.createFromDefaults(vehicleId, setOf("a-aceite", "a-aire", "a-pastillas"), startFromToday = false)

        assertEquals(3, created)
        val byName = items().associateBy { it.activityName }
        val aceite = byName.getValue("Cambio de aceite").config
        assertEquals(5_000, aceite.intervalKm)
        assertEquals(TimeInterval(6, IntervalUnit.MONTHS), aceite.interval)
        assertEquals(IntervalRule.FIRST, aceite.rule)
        assertNull(byName.getValue("Cambio de pastillas").config.intervalKm)
        assertEquals(1, fx.trigger.count)
        // Sin punto de partida ni ejecuciones: sin datos; y la actividad sin intervalo no es periódica.
        assertEquals(DueStatus.NO_DATA, byName.getValue("Cambio de aceite").due.status)
        assertEquals(DueStatus.NOT_PERIODIC, byName.getValue("Cambio de pastillas").due.status)
    }

    @Test
    fun `empezar a contar desde hoy usa el kilometraje y la fecha actuales`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite"), startFromToday = true)

        val item = items().single()
        assertEquals(130_250, item.config.baselineKm)
        assertEquals(LocalDate.of(2026, 9, 21), item.config.baselineDate)
        assertEquals(DueStatus.OK, item.due.status)
        assertEquals(135_250, item.due.nextKm)
        assertEquals(LocalDate.of(2027, 3, 21), item.due.nextDate)
    }

    @Test
    fun `no se agregan actividades repetidas, inactivas ni desconocidas`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite"), startFromToday = false)

        val created = fx.plan.createFromDefaults(
            vehicleId, setOf("a-aceite", "a-vieja", "no-existe", "a-aire"), startFromToday = false,
        )

        assertEquals(1, created) // solo el filtro de aire
        assertEquals(setOf("Cambio de aceite", "Cambio de filtro de aire"), items().map { it.activityName }.toSet())
    }

    @Test
    fun `cambiar los valores por defecto de la actividad no altera un plan ya creado`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite"), startFromToday = false)

        fx.activity("a-aceite", "Cambio de aceite", km = 3_000, months = 3, rule = IntervalRule.KM)

        assertEquals(5_000, items().single().config.intervalKm)
    }

    @Test
    fun `sin actividades o con un vehiculo inexistente no se crea nada`() = runBlocking {
        assertEquals(0, fx.plan.createFromDefaults(vehicleId, emptySet(), startFromToday = false))
        assertEquals(0, fx.plan.createFromDefaults("no-existe", setOf("a-aceite"), startFromToday = false))
        assertEquals(0, fx.trigger.count)
    }

    // --- Agregar, editar y quitar ---

    @Test
    fun `agregar una actividad con su configuracion`() = runBlocking {
        val config = PlanItemConfig(
            intervalKm = 20_000, rule = IntervalRule.KM, baselineKm = 120_000,
            baselineDate = LocalDate.of(2026, 1, 10),
        )

        val result = fx.plan.addItem(vehicleId, "a-pastillas", config)

        val id = (result as PlanSaveResult.Saved).id
        val item = fx.plan.getItem(id)!!
        assertEquals("Cambio de pastillas", item.activityName)
        assertEquals(config, item.config)
        assertEquals(SyncState.PENDING, fx.db.vehiclePlanItemSyncDao().findByIds(listOf(id)).single().syncState)
        assertEquals(1, fx.trigger.count)
    }

    @Test
    fun `una actividad no puede estar dos veces en el plan`() = runBlocking {
        fx.plan.addItem(vehicleId, "a-aceite", PlanItemConfig(intervalKm = 5_000))

        assertEquals(PlanSaveResult.AlreadyInPlan, fx.plan.addItem(vehicleId, "a-aceite", PlanItemConfig(intervalKm = 6_000)))
        assertEquals(1, items().size)
    }

    @Test
    fun `una configuracion invalida se rechaza con todos sus errores`() = runBlocking {
        val result = fx.plan.addItem(
            vehicleId, "a-aceite",
            PlanItemConfig(intervalKm = 0, baselineKm = 999_999, baselineDate = LocalDate.of(2030, 1, 1)),
        )

        val errors = (result as PlanSaveResult.Invalid).errors
        assertEquals(FieldError.INVALID, errors.getValue(PlanField.INTERVAL_KM))
        assertEquals(FieldError.OUT_OF_RANGE, errors.getValue(PlanField.BASELINE_KM))
        assertEquals(FieldError.OUT_OF_RANGE, errors.getValue(PlanField.BASELINE_DATE))
        assertTrue(items().isEmpty())
        assertEquals(0, fx.trigger.count)
    }

    @Test
    fun `agregar con actividad o vehiculo inexistente informa que no existe`() = runBlocking {
        assertEquals(PlanSaveResult.NotFound, fx.plan.addItem(vehicleId, "no-existe", PlanItemConfig()))
        assertEquals(PlanSaveResult.NotFound, fx.plan.addItem("no-existe", "a-aceite", PlanItemConfig()))
    }

    @Test
    fun `editar cambia la configuracion y vuelve a pendiente`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite"), startFromToday = true)
        val id = items().single().planItemId
        val entity = fx.db.vehiclePlanItemSyncDao().findByIds(listOf(id)).single()
        fx.db.vehiclePlanItemSyncDao().upsertAll(listOf(entity.copy(syncState = SyncState.SYNCED)))
        fx.clock.advanceDays(1)

        val result = fx.plan.updateItem(id, PlanItemConfig(intervalKm = 7_500, rule = IntervalRule.KM, baselineKm = 130_000))

        assertEquals(PlanSaveResult.Saved(id), result)
        val edited = fx.plan.getItem(id)!!.config
        assertEquals(7_500, edited.intervalKm)
        assertNull(edited.interval)
        val stored = fx.db.vehiclePlanItemSyncDao().findByIds(listOf(id)).single()
        assertEquals(SyncState.PENDING, stored.syncState)
        assertEquals(entity.createdAt, stored.createdAt)
    }

    @Test
    fun `editar con datos invalidos no cambia nada`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite"), startFromToday = false)
        val id = items().single().planItemId

        val result = fx.plan.updateItem(id, PlanItemConfig(rule = IntervalRule.KM))

        assertEquals(
            FieldError.REQUIRED,
            (result as PlanSaveResult.Invalid).errors.getValue(PlanField.INTERVAL_KM),
        )
        assertEquals(5_000, fx.plan.getItem(id)!!.config.intervalKm)
        assertEquals(PlanSaveResult.NotFound, fx.plan.updateItem("no-existe", PlanItemConfig()))
    }

    @Test
    fun `quitar una actividad la saca del plan y vuelve a estar disponible`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite"), startFromToday = false)
        val id = items().single().planItemId
        assertTrue(fx.plan.observeAddableActivities(vehicleId).first().none { it.id == "a-aceite" })

        fx.plan.removeItem(id)

        assertTrue(items().isEmpty())
        assertNull(fx.plan.getItem(id))
        assertTrue(fx.plan.observeAddableActivities(vehicleId).first().any { it.id == "a-aceite" })
        assertNotNull(fx.db.vehiclePlanItemSyncDao().findByIds(listOf(id)).single().deletedAt) // borrado lógico
    }

    @Test
    fun `las actividades disponibles excluyen las del plan y las inactivas, ordenadas por nombre`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aire"), startFromToday = false)

        val names = fx.plan.observeAddableActivities(vehicleId).first().map { it.name }

        assertEquals(listOf("Cambio de aceite", "Cambio de pastillas"), names)
    }

    // --- Estados ---

    @Test
    fun `una actividad desactivada no cuenta en el dashboard pero sigue en el plan`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite", "a-aire"), startFromToday = true)
        val aceite = items().first { it.activityName == "Cambio de aceite" }

        fx.plan.updateItem(aceite.planItemId, aceite.config.copy(isActive = false))

        assertEquals(1, fx.planStatus.observeStatuses(vehicleId).first().size)
        val all = items()
        assertEquals(2, all.size)
        assertEquals(false, all.last().config.isActive) // las desactivadas van al final
        assertEquals("Cambio de aceite", all.last().activityName)
    }

    @Test
    fun `el estado cambia al actualizar el kilometraje`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite"), startFromToday = true)
        assertEquals(DueStatus.OK, items().single().due.status)

        fx.clock.advanceDays(10)
        fx.mileage.addReading(vehicleId, 134_800) // faltan 450 km: dentro del umbral de 500
        assertEquals(DueStatus.UPCOMING, items().single().due.status)

        fx.clock.advanceDays(1)
        fx.mileage.addReading(vehicleId, 135_300) // superó el vencimiento
        assertEquals(DueStatus.OVERDUE, items().single().due.status)
    }
}
