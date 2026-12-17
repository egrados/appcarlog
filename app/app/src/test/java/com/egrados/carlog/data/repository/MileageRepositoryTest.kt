package com.egrados.carlog.data.repository

import androidx.test.core.app.ApplicationProvider
import com.egrados.carlog.data.local.entity.MileageReadingEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.domain.model.FuelType
import com.egrados.carlog.domain.model.MileageResult
import com.egrados.carlog.domain.model.MileageSource
import com.egrados.carlog.domain.model.VehicleInput
import com.egrados.carlog.domain.model.VehicleSaveResult
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MileageRepositoryTest {

    private lateinit var fx: RepositoryFixture
    private lateinit var vehicleId: String

    @Before
    fun setUp() = runBlocking {
        fx = RepositoryFixture(ApplicationProvider.getApplicationContext())
        // Vehículo con 130,250 km (lectura inicial de hoy, 21/09/2026).
        vehicleId = (
            fx.vehicles.create(VehicleInput("ABC-123", "Hyundai", "Refine", 2015, FuelType.DIESEL, null, 130_250))
                as VehicleSaveResult.Saved
            ).id
        fx.trigger.count = 0
    }

    @After
    fun tearDown() = fx.close()

    private suspend fun currentKm() = fx.vehicles.getVehicle(vehicleId)!!.currentKm

    @Test
    fun `una lectura mayor actualiza el kilometraje actual`() = runBlocking {
        fx.clock.advanceDays(3)

        val result = fx.mileage.addReading(vehicleId, 130_800)

        assertEquals(MileageResult.Saved, result)
        assertEquals(130_800, currentKm())
        val newest = fx.mileage.observeReadings(vehicleId).first().first()
        assertEquals(130_800, newest.km)
        assertEquals(MileageSource.MANUAL, newest.source)
        assertEquals(LocalDate.of(2026, 9, 24), newest.date)
        assertEquals(1, fx.trigger.count)
    }

    @Test
    fun `el kilometraje no puede retroceder`() = runBlocking {
        val result = fx.mileage.addReading(vehicleId, 130_000)

        assertEquals(MileageResult.TooLow(minKm = 130_250), result)
        assertEquals(130_250, currentKm())
        assertEquals(1, fx.mileage.observeReadings(vehicleId).first().size)
        assertEquals(0, fx.trigger.count)
    }

    @Test
    fun `el mismo kilometraje se acepta`() = runBlocking {
        assertEquals(MileageResult.Saved, fx.mileage.addReading(vehicleId, 130_250))
    }

    @Test
    fun `un kilometraje negativo o exagerado no es valido`() = runBlocking {
        assertEquals(MileageResult.Invalid, fx.mileage.addReading(vehicleId, -5))
        assertEquals(MileageResult.Invalid, fx.mileage.addReading(vehicleId, 20_000_000))
    }

    @Test
    fun `un vehiculo inexistente no acepta lecturas`() = runBlocking {
        assertEquals(MileageResult.NotFound, fx.mileage.addReading("no-existe", 100))
    }

    @Test
    fun `se pueden registrar lecturas historicas entre dos fechas`() = runBlocking {
        // Ya hay 130,250 km hoy. Se registra una lectura de hace 3 meses.
        val result = fx.mileage.addReading(vehicleId, 125_000, date = LocalDate.of(2026, 6, 10))

        assertEquals(MileageResult.Saved, result)
        // El kilometraje actual sigue siendo el más reciente.
        assertEquals(130_250, currentKm())
        // Y ahora no se puede registrar algo incoherente en el medio.
        assertEquals(
            MileageResult.TooHigh(maxKm = 130_250),
            fx.mileage.addReading(vehicleId, 131_000, date = LocalDate.of(2026, 8, 1)),
        )
        assertEquals(
            MileageResult.TooLow(minKm = 125_000),
            fx.mileage.addReading(vehicleId, 120_000, date = LocalDate.of(2026, 8, 1)),
        )
        assertEquals(MileageResult.Saved, fx.mileage.addReading(vehicleId, 127_500, date = LocalDate.of(2026, 8, 1)))
    }

    @Test
    fun `el historial se ordena de mas reciente a mas antiguo`() = runBlocking {
        fx.mileage.addReading(vehicleId, 125_000, date = LocalDate.of(2026, 6, 10))
        fx.clock.advanceDays(2)
        fx.mileage.addReading(vehicleId, 131_000)

        val kms = fx.mileage.observeReadings(vehicleId).first().map { it.km }

        assertEquals(listOf(131_000, 130_250, 125_000), kms)
    }

    @Test
    fun `se puede corregir una lectura manual respetando las vecinas`() = runBlocking {
        fx.clock.advanceDays(1)
        fx.mileage.addReading(vehicleId, 131_000)
        val manual = fx.mileage.observeReadings(vehicleId).first().first { it.source == MileageSource.MANUAL }

        assertEquals(MileageResult.Saved, fx.mileage.updateReading(manual.id, 130_900))
        assertEquals(130_900, currentKm())
        assertEquals(MileageResult.TooLow(minKm = 130_250), fx.mileage.updateReading(manual.id, 100_000))
        assertEquals(MileageResult.Invalid, fx.mileage.updateReading(manual.id, -1))
        assertEquals(MileageResult.NotFound, fx.mileage.updateReading("no-existe", 1))
    }

    @Test
    fun `la lectura inicial tambien se puede corregir`() = runBlocking {
        val initial = fx.mileage.observeReadings(vehicleId).first().single()

        assertEquals(MileageResult.Saved, fx.mileage.updateReading(initial.id, 130_000))

        assertEquals(130_000, currentKm())
    }

    @Test
    fun `las lecturas de un mantenimiento no se corrigen ni se eliminan desde el historial`() = runBlocking {
        val now = fx.clock.instant()
        fx.db.mileageDao().upsert(
            MileageReadingEntity(
                id = "km-mant", userId = "u-1", vehicleId = vehicleId, km = 131_500,
                readingDate = LocalDate.of(2026, 9, 21), recordedAt = now.plusSeconds(60),
                source = MileageSource.MAINTENANCE, maintenanceId = "m-1",
                createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.PENDING,
            ),
        )

        assertEquals(MileageResult.NotEditable, fx.mileage.updateReading("km-mant", 131_400))
        assertEquals(MileageResult.NotEditable, fx.mileage.deleteReading("km-mant"))
        assertEquals(131_500, currentKm())
        assertTrue(fx.mileage.observeReadings(vehicleId).first().first { it.id == "km-mant" }.isEditable.not())
    }

    @Test
    fun `eliminar una lectura devuelve el kilometraje al valor anterior`() = runBlocking {
        fx.clock.advanceDays(1)
        fx.mileage.addReading(vehicleId, 140_000) // error de tipeo
        val wrong = fx.mileage.observeReadings(vehicleId).first().first()

        assertEquals(MileageResult.Saved, fx.mileage.deleteReading(wrong.id))

        assertEquals(130_250, currentKm())
        assertEquals(1, fx.mileage.observeReadings(vehicleId).first().size)
        assertEquals(MileageResult.NotFound, fx.mileage.deleteReading(wrong.id))
    }

    @Test
    fun `cada cambio queda pendiente de sincronizar`() = runBlocking {
        fx.clock.advanceDays(1)
        fx.mileage.addReading(vehicleId, 131_000)

        val states = fx.db.mileageDao().getReadings(vehicleId).map { it.syncState }

        assertTrue(states.all { it == SyncState.PENDING })
    }
}
