package com.egrados.carlog.data.repository

import androidx.test.core.app.ApplicationProvider
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.domain.model.DocumentImageResult
import com.egrados.carlog.domain.model.DocumentInput
import com.egrados.carlog.domain.model.DocumentSaveResult
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.FuelType
import com.egrados.carlog.domain.model.MaintenanceImageResult
import com.egrados.carlog.domain.model.MaintenanceInput
import com.egrados.carlog.domain.model.MaintenanceSaveResult
import com.egrados.carlog.domain.model.MaintenanceType
import com.egrados.carlog.domain.model.MileageSource
import com.egrados.carlog.domain.model.PlanItemConfig
import com.egrados.carlog.domain.model.VehicleField
import com.egrados.carlog.domain.model.VehicleInput
import com.egrados.carlog.domain.model.VehicleSaveResult
import com.egrados.carlog.domain.model.VehicleStatus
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
class VehicleRepositoryTest {

    private lateinit var fx: RepositoryFixture

    @Before
    fun setUp() {
        fx = RepositoryFixture(ApplicationProvider.getApplicationContext())
    }

    @After
    fun tearDown() = fx.close()

    private fun input(
        plate: String = "ABC-123",
        brand: String = "Hyundai",
        model: String = "Refine",
        km: Int? = 130_250,
        notes: String? = null,
    ) = VehicleInput(plate, brand, model, 2015, FuelType.DIESEL, notes, km)

    @Test
    fun `crear un vehiculo guarda sus datos y su lectura inicial de kilometraje`() = runBlocking {
        val result = fx.vehicles.create(input(notes = "  Auto familiar  "))

        val id = (result as VehicleSaveResult.Saved).id
        val vehicle = fx.vehicles.observeVehicle(id).first()
        assertNotNull(vehicle)
        assertEquals("Hyundai Refine", vehicle!!.displayName)
        assertEquals("ABC-123", vehicle.plate)
        assertEquals("Auto familiar", vehicle.notes)
        assertEquals(VehicleStatus.ACTIVE, vehicle.status)
        assertEquals(130_250, vehicle.currentKm)
        assertEquals(false, vehicle.isSynced) // recién creado: pendiente de sincronizar

        val readings = fx.db.mileageDao().getReadings(id)
        assertEquals(1, readings.size)
        assertEquals(MileageSource.INITIAL, readings.single().source)
        assertEquals(LocalDate.of(2026, 9, 21), readings.single().readingDate)
        assertEquals(SyncState.PENDING, readings.single().syncState)
        assertEquals("u-1", readings.single().userId)
        assertEquals(1, fx.trigger.count)
    }

    @Test
    fun `los datos invalidos no se guardan y se informan todos`() = runBlocking {
        val result = fx.vehicles.create(input(plate = "", brand = " ", km = null))

        val errors = (result as VehicleSaveResult.Invalid).errors
        assertEquals(setOf(VehicleField.PLATE, VehicleField.BRAND, VehicleField.KM), errors.keys)
        assertTrue(fx.vehicles.observeVehicles().first().isEmpty())
        assertEquals(0, fx.trigger.count)
    }

    @Test
    fun `no se permiten dos vehiculos con la misma placa`() = runBlocking {
        fx.vehicles.create(input(plate = "ABC-123"))

        val result = fx.vehicles.create(input(plate = "abc-123", brand = "JAC"))

        val errors = (result as VehicleSaveResult.Invalid).errors
        assertEquals(FieldError.DUPLICATE, errors.getValue(VehicleField.PLATE))
        assertEquals(1, fx.vehicles.observeVehicles().first().size)
    }

    @Test
    fun `sin sesion no se puede crear un vehiculo`() {
        val fx2 = RepositoryFixture(ApplicationProvider.getApplicationContext())
        val sinSesion = VehicleRepositoryImpl(
            vehicleDao = fx2.db.vehicleDao(),
            mileageDao = fx2.db.mileageDao(),
            auth = FakeAuthRepository(userId = null),
            transactions = com.egrados.carlog.data.sync.RoomTransactionRunner(fx2.db),
            syncTrigger = fx2.trigger,
            clock = fx2.clock,
            ids = fx2.ids,
            planRepository = fx2.plan,
            maintenanceRepository = fx2.maintenance,
            documentRepository = fx2.documents,
        )
        try {
            runBlocking { sinSesion.create(input()) }
            throw AssertionError("debió fallar sin sesión")
        } catch (e: IllegalArgumentException) {
            // esperado
        } finally {
            fx2.close()
        }
    }

    @Test
    fun `editar conserva la fecha de creacion, vuelve a pendiente y permite conservar la propia placa`() = runBlocking {
        val id = (fx.vehicles.create(input()) as VehicleSaveResult.Saved).id
        // Simula que ya se sincronizó.
        val entity = fx.db.vehicleDao().getById(id)!!
        fx.db.vehicleDao().upsert(entity.copy(syncState = SyncState.SYNCED))
        fx.clock.advanceDays(1)

        val result = fx.vehicles.update(id, input(plate = "ABC-123", brand = "Hyundai", model = "H-1", km = null))

        assertTrue(result is VehicleSaveResult.Saved)
        val edited = fx.db.vehicleDao().getById(id)!!
        assertEquals("H-1", edited.model)
        assertEquals(entity.createdAt, edited.createdAt)
        assertTrue(edited.updatedAt > entity.updatedAt)
        assertEquals(SyncState.PENDING, edited.syncState)
        // Editar no crea lecturas de kilometraje.
        assertEquals(1, fx.db.mileageDao().getReadings(id).size)
    }

    @Test
    fun `al editar no se puede usar la placa de otro vehiculo`() = runBlocking {
        fx.vehicles.create(input(plate = "AAA-111"))
        val second = (fx.vehicles.create(input(plate = "BBB-222", brand = "JAC")) as VehicleSaveResult.Saved).id

        val result = fx.vehicles.update(second, input(plate = "aaa-111", brand = "JAC", km = null))

        assertEquals(
            FieldError.DUPLICATE,
            (result as VehicleSaveResult.Invalid).errors.getValue(VehicleField.PLATE),
        )
        assertEquals("BBB-222", fx.vehicles.getVehicle(second)!!.plate)
    }

    @Test
    fun `editar un vehiculo inexistente informa que no existe`() = runBlocking {
        assertEquals(VehicleSaveResult.NotFound, fx.vehicles.update("no-existe", input(km = null)))
    }

    @Test
    fun `marcar como vendido lo saca de los activos y conserva su historial`() = runBlocking {
        val id = (fx.vehicles.create(input()) as VehicleSaveResult.Saved).id

        fx.vehicles.setSold(id, sold = true)

        assertTrue(fx.vehicles.observeVehicles(VehicleStatus.ACTIVE).first().isEmpty())
        val sold = fx.vehicles.observeVehicles(VehicleStatus.SOLD).first().single()
        assertEquals(LocalDate.of(2026, 9, 21), sold.soldAt)
        assertEquals(130_250, sold.currentKm)

        fx.vehicles.setSold(id, sold = false)

        assertEquals(1, fx.vehicles.observeVehicles(VehicleStatus.ACTIVE).first().size)
        assertNull(fx.vehicles.getVehicle(id)!!.soldAt)
    }

    @Test
    fun `eliminar oculta el vehiculo y sus lecturas`() = runBlocking {
        val id = (fx.vehicles.create(input()) as VehicleSaveResult.Saved).id
        fx.mileage.addReading(id, 130_500)

        fx.vehicles.delete(id)

        assertNull(fx.vehicles.getVehicle(id))
        assertTrue(fx.vehicles.observeVehicles().first().isEmpty())
        assertTrue(fx.vehicles.observeVehicles(VehicleStatus.SOLD).first().isEmpty())
        assertTrue(fx.db.mileageDao().getReadings(id).isEmpty())
        // Los registros siguen existiendo (borrado lógico) para poder sincronizar el borrado.
        assertNotNull(fx.db.vehicleSyncDao().findByIds(listOf(id)).single().deletedAt)
        val readings = fx.db.mileageReadingSyncDao().findByIds(listOf("id-2", "id-3"))
        assertEquals(2, readings.size)
        assertTrue(readings.all { it.deletedAt != null && it.syncState == SyncState.PENDING })
    }

    @Test
    fun `eliminar un vehiculo tambien elimina en cascada su plan, mantenimientos, documentos e imagenes`() = runBlocking {
        val id = (fx.vehicles.create(input()) as VehicleSaveResult.Saved).id
        fx.activity("a-aceite", "Cambio de aceite", km = 5_000)
        fx.plan.addItem(id, "a-aceite", PlanItemConfig(intervalKm = 5_000))

        val maintenanceId = (
            fx.maintenance.add(
                id,
                MaintenanceInput(
                    type = MaintenanceType.CORRECTIVE,
                    serviceId = null,
                    date = LocalDate.of(2026, 9, 21),
                    km = 130_500,
                    reason = "Ruido en el motor",
                ),
            ) as MaintenanceSaveResult.Saved
            ).id
        val maintenanceImageId = (
            fx.maintenance.addImage(maintenanceId, byteArrayOf(1, 2, 3), "image/jpeg") as MaintenanceImageResult.Saved
            ).id

        fx.documentType("t-soat", "SOAT", hasExpiry = true, alertDays = "30,15,7,1")
        val documentId = (
            fx.documents.add(id, DocumentInput(documentTypeId = "t-soat")) as DocumentSaveResult.Saved
            ).id
        val documentImageId = (
            fx.documents.addImage(documentId, byteArrayOf(4, 5, 6), "image/jpeg") as DocumentImageResult.Saved
            ).id

        fx.vehicles.delete(id)

        assertTrue(fx.plan.getAllItemIds(id).isEmpty())
        assertTrue(fx.maintenance.observeByVehicle(id).first().isEmpty())
        assertTrue(fx.documents.observeAll(id, null, includeHistorical = true).first().isEmpty())
        // Las imágenes también quedan borradas lógicamente (getById filtra deletedAt IS NULL)...
        assertNull(fx.db.maintenanceFileDao().getById(maintenanceImageId))
        assertNull(fx.db.vehicleDocumentFileDao().getById(documentImageId))
        // ...y sus archivos en Storage (falso, en la prueba) se eliminaron de verdad.
        assertEquals(2, fx.fileStorage.deleted.size)
    }

    @Test
    fun `los vehiculos se ordenan por marca y modelo`() = runBlocking {
        fx.vehicles.create(input(plate = "ZZZ-999", brand = "JAC", model = "Refine"))
        fx.vehicles.create(input(plate = "AAA-111", brand = "Hyundai", model = "Refine"))
        fx.vehicles.create(input(plate = "BBB-222", brand = "Hyundai", model = "Accent"))

        val names = fx.vehicles.observeVehicles().first().map { it.displayName }

        assertEquals(listOf("Hyundai Accent", "Hyundai Refine", "JAC Refine"), names)
    }

    @Test
    fun `el kilometraje actual de cada vehiculo es independiente`() = runBlocking {
        val a = (fx.vehicles.create(input(plate = "AAA-111", km = 130_250)) as VehicleSaveResult.Saved).id
        val b = (fx.vehicles.create(input(plate = "BBB-222", brand = "JAC", km = 98_400)) as VehicleSaveResult.Saved).id

        fx.mileage.addReading(a, 131_000)

        assertEquals(131_000, fx.vehicles.getVehicle(a)!!.currentKm)
        assertEquals(98_400, fx.vehicles.getVehicle(b)!!.currentKm)
    }
}
