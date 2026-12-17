package com.egrados.carlog.data.repository

import androidx.test.core.app.ApplicationProvider
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.cost
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.FuelType
import com.egrados.carlog.domain.model.MaintenanceField
import com.egrados.carlog.domain.model.MaintenanceImageResult
import com.egrados.carlog.domain.model.MaintenanceInput
import com.egrados.carlog.domain.model.MaintenanceSaveResult
import com.egrados.carlog.domain.model.MaintenanceType
import com.egrados.carlog.domain.model.MileageSource
import com.egrados.carlog.domain.model.PartInput
import com.egrados.carlog.domain.model.VehicleInput
import com.egrados.carlog.domain.model.VehicleSaveResult
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class MaintenanceRepositoryTest {

    private lateinit var fx: RepositoryFixture
    private lateinit var vehicleId: String
    private val today = LocalDate.of(2026, 9, 21)

    @Before
    fun setUp() = runBlocking {
        fx = RepositoryFixture(ApplicationProvider.getApplicationContext())
        vehicleId = (
            fx.vehicles.create(VehicleInput("ABC-123", "Hyundai", "Refine", 2015, FuelType.DIESEL, null, 130_250))
                as VehicleSaveResult.Saved
            ).id
        fx.activity("a-aceite", "Cambio de aceite", km = 5_000)
        fx.activity("a-filtro", "Cambio de filtro de aceite", km = 5_000)
        fx.activity("a-aire", "Cambio de filtro de aire", km = 10_000)
        fx.service("s5", "Servicio 5,000 km", MaintenanceType.PREVENTIVE, listOf("a-aceite", "a-filtro", "a-aire"))
        fx.trigger.count = 0
    }

    @After
    fun tearDown() = fx.close()

    // --- Plantilla del servicio ---

    @Test
    fun `la plantilla del servicio respeta el orden configurado`() = runBlocking {
        val names = fx.maintenance.getTemplateActivities("s5").map { it.name }
        assertEquals(listOf("Cambio de aceite", "Cambio de filtro de aceite", "Cambio de filtro de aire"), names)
    }

    @Test
    fun `los servicios se filtran por tipo y excluyen los inactivos`() = runBlocking {
        fx.service("s-correctivo", "Cambio de batería", MaintenanceType.CORRECTIVE, emptyList())

        assertEquals(setOf("Servicio 5,000 km"), fx.maintenance.getServices(MaintenanceType.PREVENTIVE).map { it.name }.toSet())
        assertEquals(setOf("Cambio de batería"), fx.maintenance.getServices(MaintenanceType.CORRECTIVE).map { it.name }.toSet())
    }

    // --- Registrar un preventivo (Caso 1 de la especificación) ---

    @Test
    fun `registrar un preventivo guarda solo las actividades marcadas y genera la lectura de kilometraje`() = runBlocking {
        val input = MaintenanceInput(
            type = MaintenanceType.PREVENTIVE,
            serviceId = "s5",
            date = today,
            km = 135_250,
            placeName = "Lubricentro ABC",
            district = "Comas",
            // Del servicio se marcaron aceite y filtro; el filtro de aire NO se realizó.
            activityIds = setOf("a-aceite", "a-filtro"),
            laborCostCents = 10_000,
            partsCostCents = 18_000,
            otherCostCents = 2_000,
        )

        val result = fx.maintenance.add(vehicleId, input)

        val id = (result as MaintenanceSaveResult.Saved).id
        val saved = fx.db.maintenanceDao().getById(id)!!
        assertEquals(MaintenanceType.PREVENTIVE, saved.type)
        assertEquals("s5", saved.serviceId)
        assertEquals(135_250, saved.km)
        assertEquals("Lubricentro ABC", saved.placeName)
        assertEquals(30_000L, saved.cost().totalCents)
        assertEquals(SyncState.PENDING, saved.syncState)

        val doneActivities = fx.db.maintenanceDao().getActivities(id).map { it.activityId }.toSet()
        assertEquals(setOf("a-aceite", "a-filtro"), doneActivities) // el filtro de aire no se marcó

        val reading = fx.db.mileageDao().getReadings(vehicleId).single { it.maintenanceId == id }
        assertEquals(135_250, reading.km)
        assertEquals(MileageSource.MAINTENANCE, reading.source)
        assertEquals(1, fx.trigger.count)
    }

    @Test
    fun `registrar recalcula automaticamente los vencimientos del plan`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite"), startFromToday = true)
        assertEquals(DueStatus.OK, fx.planStatus.observeStatuses(vehicleId).first().single().due.status)

        fx.clock.advanceDays(1)
        // Un correctivo que no toca el cambio de aceite: no reinicia su vencimiento, solo sube el kilometraje.
        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.CORRECTIVE, serviceId = null, date = LocalDate.of(2026, 9, 22),
                km = 135_300, reason = "Cambio de batería",
            ),
        )

        // 135,300 supera el vencimiento del aceite (130,250 + 5,000), sin ningún paso manual extra.
        assertEquals(DueStatus.OVERDUE, fx.planStatus.observeStatuses(vehicleId).first().single().due.status)
    }

    // --- Registrar un correctivo (Caso 2 de la especificación) ---

    @Test
    fun `un correctivo no requiere servicio pero si motivo`() = runBlocking {
        val input = MaintenanceInput(
            type = MaintenanceType.CORRECTIVE, serviceId = null, date = today, km = 130_800,
            reason = "Falla del alternador", workDone = "Cambio de alternador",
            laborCostCents = 15_000, partsCostCents = 50_000,
        )

        val result = fx.maintenance.add(vehicleId, input)

        val id = (result as MaintenanceSaveResult.Saved).id
        val saved = fx.db.maintenanceDao().getById(id)!!
        assertNull(saved.serviceId)
        assertEquals("Falla del alternador", saved.reason)
        assertEquals("Cambio de alternador", saved.workDone)
    }

    @Test
    fun `un correctivo sin motivo se rechaza y no guarda nada`() = runBlocking {
        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.CORRECTIVE, serviceId = null, date = today, km = 130_800),
        )

        val errors = (result as MaintenanceSaveResult.Invalid).errors
        assertEquals(FieldError.REQUIRED, errors.getValue(MaintenanceField.REASON))
        assertTrue(fx.maintenance.observeByVehicle(vehicleId).first().isEmpty())
        assertEquals(0, fx.trigger.count)
    }

    // --- Vehículo inexistente ---

    @Test
    fun `un vehiculo inexistente informa que no existe`() = runBlocking {
        val result = fx.maintenance.add(
            "no-existe",
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 100),
        )
        assertEquals(MaintenanceSaveResult.NotFound, result)
    }

    // --- Validación cronológica del kilometraje (comparte regla con el historial manual) ---

    @Test
    fun `el kilometraje respeta la cronologia de lecturas`() = runBlocking {
        fx.clock.advanceDays(20) // el "hoy" de las pruebas pasa a ser posterior a todas las fechas usadas
        fx.mileage.addReading(vehicleId, 135_000, date = LocalDate.of(2026, 10, 1))

        val tooLow = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = LocalDate.of(2026, 9, 25), km = 129_000),
        )
        assertEquals(MaintenanceSaveResult.KmTooLow(130_250), tooLow)

        val tooHigh = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = LocalDate.of(2026, 9, 25), km = 140_000),
        )
        assertEquals(MaintenanceSaveResult.KmTooHigh(135_000), tooHigh)

        // Entre ambas lecturas es válido, y al ser un valor histórico no cambia el kilometraje actual.
        val ok = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = LocalDate.of(2026, 9, 25), km = 132_000),
        )
        assertTrue(ok is MaintenanceSaveResult.Saved)
        assertEquals(135_000, fx.db.mileageDao().currentKm(vehicleId))
    }

    // --- Repuestos: se reutiliza uno existente por nombre o se crea uno nuevo ---

    @Test
    fun `los repuestos se reutilizan por nombre (sin distinguir mayusculas) o se crean`() = runBlocking {
        fx.part("p-filtro", "Filtro de aceite")

        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300,
                parts = listOf(
                    PartInput(name = "filtro de aceite", quantity = 1.0, unitPriceCents = 2_500), // reutiliza (minúsculas)
                    PartInput(name = "Bujía NGK", quantity = 4.0, unitPriceCents = 1_500, brandUsed = "NGK"),
                ),
            ),
        )

        val id = (result as MaintenanceSaveResult.Saved).id
        val allParts = fx.db.partDao().getActive()
        assertEquals(2, allParts.size) // no se duplicó "Filtro de aceite"
        val bujia = allParts.single { it.name == "Bujía NGK" }
        assertEquals("NGK", bujia.brand)

        val used = fx.db.maintenanceDao().getParts(id).associateBy { it.partId }
        assertEquals(1.0, used.getValue("p-filtro").quantity)
        assertEquals(2_500L, used.getValue("p-filtro").unitPriceCents)
        assertEquals(4.0, used.getValue(bujia.id).quantity)
    }

    // --- Alta rápida de actividad ---

    @Test
    fun `crear una actividad la agrega al maestro`() = runBlocking {
        val activity = fx.maintenance.createActivity("Cambio de escobillas")

        assertEquals("Cambio de escobillas", activity.name)
        assertNotNull(fx.db.activityDao().getById(activity.id))
        assertEquals(1, fx.trigger.count)
    }

    // --- Historial ---

    @Test
    fun `el historial muestra lo mas reciente primero con el nombre del servicio resuelto`() = runBlocking {
        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = "s5", date = today, km = 130_300),
        )
        fx.clock.advanceDays(5)
        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.CORRECTIVE, serviceId = null, date = today.plusDays(5), km = 130_800,
                reason = "Falla del alternador",
            ),
        )

        val history = fx.maintenance.observeByVehicle(vehicleId).first()

        assertEquals(2, history.size)
        assertEquals("Falla del alternador", history.first().reason) // el correctivo es más reciente
        assertEquals("Servicio 5,000 km", history.last().serviceName)
        assertTrue(history.none { it.isSynced }) // recién guardados: PENDING
    }

    // --- Historial global (sección 21) ---

    @Test
    fun `el historial global incluye mantenimientos de todos los vehiculos con el nombre resuelto`() = runBlocking {
        val otherVehicleId = (
            fx.vehicles.create(VehicleInput("XYZ-789", "Toyota", "Yaris", 2018, FuelType.GASOLINE, null, 40_000))
                as VehicleSaveResult.Saved
            ).id

        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = "s5", date = today, km = 130_300),
        )
        fx.clock.advanceDays(1)
        fx.maintenance.add(
            otherVehicleId,
            MaintenanceInput(
                type = MaintenanceType.CORRECTIVE, serviceId = null, date = today.plusDays(1), km = 40_100,
                reason = "Cambio de batería",
            ),
        )

        val all = fx.maintenance.observeAll(vehicleId = null, type = null).first()

        assertEquals(2, all.size)
        assertEquals("Toyota Yaris", all.first().vehicleName) // el más reciente es del segundo vehículo
        assertEquals("Hyundai Refine", all.last().vehicleName)
    }

    @Test
    fun `el historial global se filtra por vehiculo`() = runBlocking {
        val otherVehicleId = (
            fx.vehicles.create(VehicleInput("XYZ-789", "Toyota", "Yaris", 2018, FuelType.GASOLINE, null, 40_000))
                as VehicleSaveResult.Saved
            ).id
        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = "s5", date = today, km = 130_300),
        )
        fx.maintenance.add(
            otherVehicleId,
            MaintenanceInput(
                type = MaintenanceType.CORRECTIVE, serviceId = null, date = today, km = 40_100,
                reason = "Cambio de batería",
            ),
        )

        val filtered = fx.maintenance.observeAll(vehicleId = otherVehicleId, type = null).first()

        assertEquals(1, filtered.size)
        assertEquals("Toyota Yaris", filtered.single().vehicleName)
    }

    @Test
    fun `el historial global se filtra por tipo`() = runBlocking {
        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = "s5", date = today, km = 130_300),
        )
        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.CORRECTIVE, serviceId = null, date = today, km = 130_800,
                reason = "Cambio de batería",
            ),
        )

        val correctivos = fx.maintenance.observeAll(vehicleId = null, type = MaintenanceType.CORRECTIVE).first()

        assertEquals(1, correctivos.size)
        assertEquals(MaintenanceType.CORRECTIVE, correctivos.single().type)
    }

    // --- Detalle ---

    @Test
    fun `el detalle incluye actividades y repuestos resueltos, ordenados alfabeticamente`() = runBlocking {
        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.PREVENTIVE, serviceId = "s5", date = today, km = 135_250,
                description = "Todo en orden", placeName = "Lubricentro ABC", district = "Comas",
                activityIds = setOf("a-filtro", "a-aceite"), // fuera de orden a propósito
                parts = listOf(
                    PartInput(name = "Bujía NGK", quantity = 4.0, unitPriceCents = 1_500, brandUsed = "NGK", notes = "Cambio completo"),
                    PartInput(name = "Aceite 5W-30", quantity = 4.5, unitPriceCents = 2_800),
                ),
                laborCostCents = 10_000, partsCostCents = 18_600,
            ),
        )
        val id = (result as MaintenanceSaveResult.Saved).id

        val detail = fx.maintenance.getDetail(id)!!

        assertEquals(MaintenanceType.PREVENTIVE, detail.type)
        assertEquals("Servicio 5,000 km", detail.serviceName)
        assertEquals(135_250, detail.km)
        assertEquals("Todo en orden", detail.description)
        assertEquals("Lubricentro ABC", detail.placeName)
        assertEquals("Comas", detail.district)
        assertEquals(listOf("Cambio de aceite", "Cambio de filtro de aceite"), detail.activityNames) // alfabético
        assertEquals(listOf("Aceite 5W-30", "Bujía NGK"), detail.parts.map { it.name }) // alfabético
        val bujia = detail.parts.single { it.name == "Bujía NGK" }
        assertEquals(4.0, bujia.quantity)
        assertEquals(1_500L, bujia.unitPriceCents)
        assertEquals("NGK", bujia.brandUsed)
        assertEquals("Cambio completo", bujia.notes)
        assertEquals(28_600L, detail.cost.totalCents)
        assertFalse(detail.isSynced)
    }

    @Test
    fun `el detalle de un correctivo incluye motivo y trabajo realizado, sin servicio`() = runBlocking {
        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.CORRECTIVE, serviceId = null, date = today, km = 130_800,
                reason = "Falla del alternador", workDone = "Cambio de alternador",
            ),
        )
        val id = (result as MaintenanceSaveResult.Saved).id

        val detail = fx.maintenance.getDetail(id)!!

        assertNull(detail.serviceName)
        assertEquals("Falla del alternador", detail.reason)
        assertEquals("Cambio de alternador", detail.workDone)
        assertTrue(detail.activityNames.isEmpty())
        assertTrue(detail.parts.isEmpty())
    }

    @Test
    fun `el detalle de un mantenimiento inexistente es null`() = runBlocking {
        assertNull(fx.maintenance.getDetail("no-existe"))
    }

    // --- Editar ---

    @Test
    fun `editar reemplaza actividades y repuestos, y actualiza la lectura de kilometraje`() = runBlocking {
        fx.part("p-filtro", "Filtro de aceite")
        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.PREVENTIVE, serviceId = "s5", date = today, km = 135_250,
                activityIds = setOf("a-aceite"),
                parts = listOf(PartInput(name = "Filtro de aceite", quantity = 1.0, unitPriceCents = 2_500)),
                laborCostCents = 10_000,
            ),
        )
        val id = (result as MaintenanceSaveResult.Saved).id
        fx.trigger.count = 0

        val update = fx.maintenance.update(
            id,
            MaintenanceInput(
                type = MaintenanceType.PREVENTIVE, serviceId = "s5", date = today, km = 135_400,
                activityIds = setOf("a-filtro"), // se cambia la actividad marcada
                parts = listOf(PartInput(name = "Bujía NGK", quantity = 4.0, unitPriceCents = 1_500)), // se reemplaza el repuesto
                laborCostCents = 20_000,
            ),
        )

        assertEquals(MaintenanceSaveResult.Saved(id), update)
        val saved = fx.db.maintenanceDao().getById(id)!!
        assertEquals(135_400, saved.km)
        assertEquals(20_000L, saved.laborCostCents)
        assertEquals(SyncState.PENDING, saved.syncState)

        val activities = fx.db.maintenanceDao().getActivities(id).map { it.activityId }
        assertEquals(setOf("a-filtro"), activities.toSet()) // "a-aceite" ya no está

        val parts = fx.db.maintenanceDao().getParts(id)
        assertEquals(1, parts.size)
        val bujia = fx.db.partDao().getActive().single { it.name == "Bujía NGK" }
        assertEquals(bujia.id, parts.single().partId)

        val reading = fx.db.mileageDao().getReadings(vehicleId).single { it.maintenanceId == id }
        assertEquals(135_400, reading.km)
        assertEquals(1, fx.trigger.count)
    }

    @Test
    fun `editar recalcula automaticamente los vencimientos del plan`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite"), startFromToday = false)
        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300,
                activityIds = setOf("a-aceite"),
            ),
        )
        val id = (result as MaintenanceSaveResult.Saved).id
        assertEquals(DueStatus.OK, fx.planStatus.observeStatuses(vehicleId).first().single().due.status)

        // Se edita para ya no marcar la actividad: sin ejecuciones ni punto de partida, vuelve a "sin datos".
        fx.maintenance.update(
            id,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300),
        )

        assertEquals(DueStatus.NO_DATA, fx.planStatus.observeStatuses(vehicleId).first().single().due.status)
    }

    @Test
    fun `editar con datos invalidos no cambia nada`() = runBlocking {
        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300),
        )
        val id = (result as MaintenanceSaveResult.Saved).id

        val invalid = fx.maintenance.update(
            id,
            MaintenanceInput(type = MaintenanceType.CORRECTIVE, serviceId = null, date = today, km = 130_400), // correctivo sin motivo
        )

        assertEquals(FieldError.REQUIRED, (invalid as MaintenanceSaveResult.Invalid).errors.getValue(MaintenanceField.REASON))
        assertEquals(130_300, fx.db.maintenanceDao().getById(id)!!.km) // no cambió
    }

    @Test
    fun `editar respeta la cronologia excluyendo su propia lectura`() = runBlocking {
        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300),
        )
        val id = (result as MaintenanceSaveResult.Saved).id
        fx.clock.advanceDays(5)
        fx.mileage.addReading(vehicleId, 132_000, date = today.plusDays(5))

        // Un km dentro del rango es válido aunque coincida con el que tenía antes de editar.
        val ok = fx.maintenance.update(
            id,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 131_000),
        )
        assertTrue(ok is MaintenanceSaveResult.Saved)

        // Pero superar la lectura posterior sigue siendo inválido.
        val tooHigh = fx.maintenance.update(
            id,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 133_000),
        )
        assertEquals(MaintenanceSaveResult.KmTooHigh(132_000), tooHigh)
    }

    @Test
    fun `editar un mantenimiento inexistente informa que no existe`() = runBlocking {
        val result = fx.maintenance.update(
            "no-existe",
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 100_000),
        )
        assertEquals(MaintenanceSaveResult.NotFound, result)
    }

    // --- Eliminar ---

    @Test
    fun `eliminar hace borrado logico y el kilometraje actual vuelve al anterior`() = runBlocking {
        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 135_000),
        )
        val id = (result as MaintenanceSaveResult.Saved).id
        assertEquals(135_000, fx.db.mileageDao().currentKm(vehicleId))
        fx.trigger.count = 0

        fx.maintenance.delete(id)

        assertNull(fx.maintenance.getDetail(id))
        assertNull(fx.db.maintenanceDao().getById(id))
        assertTrue(fx.maintenance.observeByVehicle(vehicleId).first().isEmpty())
        assertEquals(130_250, fx.db.mileageDao().currentKm(vehicleId)) // vuelve a la lectura inicial
        assertEquals(1, fx.trigger.count)
    }

    @Test
    fun `eliminar recalcula automaticamente los vencimientos del plan`() = runBlocking {
        fx.plan.createFromDefaults(vehicleId, setOf("a-aceite"), startFromToday = false)
        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300,
                activityIds = setOf("a-aceite"),
            ),
        )
        val id = (result as MaintenanceSaveResult.Saved).id
        assertEquals(DueStatus.OK, fx.planStatus.observeStatuses(vehicleId).first().single().due.status)

        fx.maintenance.delete(id)

        assertEquals(DueStatus.NO_DATA, fx.planStatus.observeStatuses(vehicleId).first().single().due.status)
    }

    @Test
    fun `eliminar un mantenimiento inexistente no falla`() = runBlocking {
        fx.maintenance.delete("no-existe")
        assertEquals(0, fx.trigger.count)
    }

    // --- Datos para editar ---

    @Test
    fun `getForEdit devuelve el servicio, las actividades con fromTemplate y los repuestos`() = runBlocking {
        fx.activity("a-extra", "Rotación de neumáticos")
        val result = fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.PREVENTIVE, serviceId = "s5", date = today, km = 135_250,
                activityIds = setOf("a-aceite", "a-extra"), // a-aceite es de la plantilla, a-extra no
                parts = listOf(PartInput(name = "Filtro de aceite", quantity = 1.0, unitPriceCents = 2_500)),
                placeName = "Lubricentro ABC", district = "Comas", laborCostCents = 10_000,
            ),
        )
        val id = (result as MaintenanceSaveResult.Saved).id

        val edit = fx.maintenance.getForEdit(id)!!

        assertEquals(MaintenanceType.PREVENTIVE, edit.type)
        assertEquals("Servicio 5,000 km", edit.service?.name)
        assertEquals(135_250, edit.km)
        assertEquals("Lubricentro ABC", edit.placeName)
        assertEquals("Comas", edit.district)
        assertEquals(10_000L, edit.laborCostCents)
        val byId = edit.activities.associateBy { it.id }
        assertTrue(byId.getValue("a-aceite").fromTemplate)
        assertFalse(byId.getValue("a-extra").fromTemplate)
        assertEquals(1, edit.parts.size)
        assertEquals("Filtro de aceite", edit.parts.single().name)
        assertEquals(1.0, edit.parts.single().quantity)
        assertEquals(2_500L, edit.parts.single().unitPriceCents)
    }

    @Test
    fun `getForEdit de un mantenimiento inexistente es null`() = runBlocking {
        assertNull(fx.maintenance.getForEdit("no-existe"))
    }

    // --- Historial por actividad ---

    @Test
    fun `el historial por actividad solo incluye mantenimientos donde se marco esa actividad`() = runBlocking {
        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300, activityIds = setOf("a-aceite")),
        )
        fx.clock.advanceDays(5)
        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.CORRECTIVE, serviceId = null, date = today.plusDays(5), km = 130_800,
                reason = "Cambio de batería", activityIds = emptySet(), // no toca "a-aceite"
            ),
        )
        fx.clock.advanceDays(5)
        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(
                type = MaintenanceType.PREVENTIVE, serviceId = null, date = today.plusDays(10), km = 135_400,
                activityIds = setOf("a-aceite", "a-filtro"),
            ),
        )

        val history = fx.maintenance.observeByActivity(vehicleId, "a-aceite").first()

        assertEquals(2, history.size)
        assertEquals(135_400, history.first().km) // más reciente primero
        assertEquals(130_300, history.last().km)
    }

    @Test
    fun `el historial por actividad esta vacio si nunca se marco`() = runBlocking {
        fx.maintenance.add(
            vehicleId,
            MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300, activityIds = setOf("a-aceite")),
        )

        assertTrue(fx.maintenance.observeByActivity(vehicleId, "a-aire").first().isEmpty())
    }

    // --- Imágenes adjuntas (boletas/fotos, sección 9) ---

    @Test
    fun `adjuntar una imagen guarda una copia local y la sube a Storage`() = runBlocking {
        val id = (
            fx.maintenance.add(vehicleId, MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300))
                as MaintenanceSaveResult.Saved
            ).id

        val result = fx.maintenance.addImage(id, byteArrayOf(1, 2, 3), "image/jpeg")

        val imageId = (result as MaintenanceImageResult.Saved).id
        val image = fx.maintenance.observeImages(id).first().single { it.id == imageId }
        assertTrue(image.isUploaded)
        assertTrue(File(image.localPath).exists())
        assertEquals(1, fx.fileStorage.uploaded.size)
    }

    @Test
    fun `si falla la subida la imagen queda guardada localmente como pendiente`() = runBlocking {
        val id = (
            fx.maintenance.add(vehicleId, MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300))
                as MaintenanceSaveResult.Saved
            ).id
        fx.fileStorage.failNext = true

        val result = fx.maintenance.addImage(id, byteArrayOf(1, 2, 3), "image/jpeg")

        val imageId = (result as MaintenanceImageResult.Saved).id
        val image = fx.maintenance.observeImages(id).first().single { it.id == imageId }
        assertFalse(image.isUploaded)
        assertTrue(File(image.localPath).exists())
    }

    @Test
    fun `no se pueden adjuntar mas de 3 imagenes por mantenimiento`() = runBlocking {
        val id = (
            fx.maintenance.add(vehicleId, MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300))
                as MaintenanceSaveResult.Saved
            ).id
        repeat(3) { fx.maintenance.addImage(id, byteArrayOf(1), "image/jpeg") }

        val result = fx.maintenance.addImage(id, byteArrayOf(1), "image/jpeg")

        assertEquals(MaintenanceImageResult.LimitReached, result)
        assertEquals(3, fx.maintenance.observeImages(id).first().size)
    }

    @Test
    fun `eliminar una imagen la borra localmente y en Storage`() = runBlocking {
        val id = (
            fx.maintenance.add(vehicleId, MaintenanceInput(type = MaintenanceType.PREVENTIVE, serviceId = null, date = today, km = 130_300))
                as MaintenanceSaveResult.Saved
            ).id
        val imageId = (fx.maintenance.addImage(id, byteArrayOf(1, 2, 3), "image/jpeg") as MaintenanceImageResult.Saved).id
        val localPath = fx.maintenance.observeImages(id).first().single().localPath

        fx.maintenance.deleteImage(imageId)

        assertTrue(fx.maintenance.observeImages(id).first().isEmpty())
        assertFalse(File(localPath).exists())
        assertEquals(1, fx.fileStorage.deleted.size)
    }

    @Test
    fun `adjuntar una imagen a un mantenimiento inexistente informa que no existe`() = runBlocking {
        val result = fx.maintenance.addImage("no-existe", byteArrayOf(1), "image/jpeg")
        assertEquals(MaintenanceImageResult.NotFound, result)
    }
}
