package com.egrados.carlog.data.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.egrados.carlog.data.local.CarLogDatabase
import com.egrados.carlog.data.local.dao.SyncDao
import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.DocumentTypeEntity
import com.egrados.carlog.data.local.entity.MaintenanceActivityEntity
import com.egrados.carlog.data.local.entity.MaintenanceEntity
import com.egrados.carlog.data.local.entity.MaintenanceFileEntity
import com.egrados.carlog.data.local.entity.MaintenancePartEntity
import com.egrados.carlog.data.local.entity.MileageReadingEntity
import com.egrados.carlog.data.local.entity.PartEntity
import com.egrados.carlog.data.local.entity.ServiceActivityEntity
import com.egrados.carlog.data.local.entity.ServiceEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.Syncable
import com.egrados.carlog.data.local.entity.UserSettingsEntity
import com.egrados.carlog.data.local.entity.VehicleDocumentEntity
import com.egrados.carlog.data.local.entity.VehicleDocumentFileEntity
import com.egrados.carlog.data.local.entity.VehicleEntity
import com.egrados.carlog.data.local.entity.VehiclePlanItemEntity
import com.egrados.carlog.domain.model.FileKind
import com.egrados.carlog.domain.model.FuelType
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.KmAlertType
import com.egrados.carlog.domain.model.MaintenanceType
import com.egrados.carlog.domain.model.MileageSource
import com.egrados.carlog.domain.model.VehicleStatus
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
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

/**
 * Prueba de integración: Room real (en memoria) + el código de sincronización generado +
 * un servidor simulado. Verifica las consultas SQL de los DAO y la conversión JSON de las
 * 15 tablas.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncIntegrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: CarLogDatabase
    private lateinit var remote: FakeRemote

    private fun newDb() = Room.inMemoryDatabaseBuilder(context, CarLogDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    private fun engineFor(database: CarLogDatabase, pageSize: Int = 200) = SyncEngine(
        tables = database.syncTables(),
        remote = remote,
        cursors = RoomCursorStore(database.syncCursorDao()),
        transactions = RoomTransactionRunner(database),
        pageSize = pageSize,
    )

    @Before
    fun setUp() {
        db = newDb()
        remote = FakeRemote()
    }

    @After
    fun tearDown() {
        db.close()
    }

    // --- Datos de ejemplo ---------------------------------------------------------------

    private val t0: Instant = Instant.parse("2026-09-21T12:34:56.789Z")
    private val userId = "u-1"

    private fun vehicle(id: String, full: Boolean) = VehicleEntity(
        id = id, userId = userId, plate = "ABC-123", brand = "Hyundai", model = "Refine",
        year = if (full) 2015 else null, fuelType = FuelType.DIESEL, status = VehicleStatus.ACTIVE,
        soldAt = if (full) LocalDate.of(2026, 1, 31) else null, notes = if (full) "Nota ñ á" else null,
        photoLocalPath = if (full) "/data/local/foto.jpg" else null,
        photoStoragePath = if (full) "u-1/$id/foto.jpg" else null,
        createdAt = t0, updatedAt = t0, deletedAt = if (full) t0.plusSeconds(60) else null,
        syncState = SyncState.PENDING,
    )

    private fun activity(id: String, full: Boolean) = ActivityEntity(
        id = id, userId = userId, name = "Cambio de aceite", description = if (full) "desc" else null,
        isActive = true, defaultIntervalKm = if (full) 5_000 else null,
        defaultIntervalTime = if (full) 6 else null,
        defaultIntervalUnit = if (full) IntervalUnit.MONTHS else null,
        defaultRule = if (full) IntervalRule.FIRST else null,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun service(id: String, full: Boolean) = ServiceEntity(
        id = id, userId = userId, name = "Servicio 5,000 km", description = if (full) "d" else null,
        type = MaintenanceType.PREVENTIVE, isActive = full,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun part(id: String, full: Boolean) = PartEntity(
        id = id, userId = userId, name = "Filtro de aceite", code = if (full) "F-1" else null,
        brand = if (full) "Bosch" else null, description = if (full) "d" else null, isActive = true,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun documentType(id: String, full: Boolean) = DocumentTypeEntity(
        id = id, userId = userId, name = "SOAT", hasExpiry = full, alertDays = if (full) "30,15,7,1" else "",
        isActive = true, createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun serviceActivity(id: String) = ServiceActivityEntity(
        id = id, userId = userId, serviceId = "s-1", activityId = "a-1", sortOrder = 3,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun planItem(id: String, full: Boolean) = VehiclePlanItemEntity(
        id = id, userId = userId, vehicleId = "v-1", activityId = "a-1",
        intervalKm = if (full) 5_000 else null, intervalTime = if (full) 6 else null,
        intervalUnit = if (full) IntervalUnit.MONTHS else null, rule = if (full) IntervalRule.FIRST else null,
        alertKmType = if (full) KmAlertType.PERCENT else null, alertKmValue = if (full) 90 else null,
        alertDaysBefore = if (full) 15 else null, isActive = true,
        baselineKm = if (full) 125_000 else null, baselineDate = if (full) LocalDate.of(2026, 6, 10) else null,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun maintenance(id: String, full: Boolean) = MaintenanceEntity(
        id = id, userId = userId, vehicleId = "v-1", type = MaintenanceType.CORRECTIVE,
        serviceId = if (full) "s-1" else null, date = LocalDate.of(2026, 9, 21), km = 130_800,
        description = if (full) "desc" else null, reason = if (full) "Falla del alternador" else null,
        workDone = if (full) "Cambio de alternador" else null, placeName = if (full) "Taller XYZ" else null,
        district = if (full) "Los Olivos" else null,
        laborCostCents = 15_000, partsCostCents = 50_000, otherCostCents = if (full) 1_234 else 0,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun mileage(id: String, full: Boolean) = MileageReadingEntity(
        id = id, userId = userId, vehicleId = "v-1", km = 130_250, readingDate = LocalDate.of(2026, 9, 21),
        recordedAt = t0.plusSeconds(5), source = MileageSource.MAINTENANCE,
        maintenanceId = if (full) "m-1" else null,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun maintenanceActivity(id: String) = MaintenanceActivityEntity(
        id = id, userId = userId, maintenanceId = "m-1", activityId = "a-1",
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun maintenancePart(id: String, full: Boolean) = MaintenancePartEntity(
        id = id, userId = userId, maintenanceId = "m-1", partId = "p-1",
        quantity = if (full) 4.5 else null, unitPriceCents = if (full) 2_800 else null,
        brandUsed = if (full) "Mobil" else null, notes = if (full) "5W-30" else null,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun maintenanceFile(id: String, full: Boolean) = MaintenanceFileEntity(
        id = id, userId = userId, maintenanceId = "m-1", kind = FileKind.RECEIPT, mimeType = "image/jpeg",
        sizeBytes = 350_000, localPath = if (full) "/data/local/boleta.jpg" else null,
        storagePath = if (full) "u-1/v-1/m-1/$id.jpg" else null,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun document(id: String, full: Boolean) = VehicleDocumentEntity(
        id = id, userId = userId, vehicleId = "v-1", documentTypeId = "dt-1",
        number = if (full) "SOAT-2026" else null, issueDate = if (full) LocalDate.of(2026, 10, 5) else null,
        expiryDate = if (full) LocalDate.of(2027, 10, 5) else null, notes = if (full) "n" else null,
        replacedById = if (full) "doc-2" else null,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun documentFile(id: String, full: Boolean) = VehicleDocumentFileEntity(
        id = id, userId = userId, documentId = "doc-1", kind = FileKind.QR, mimeType = "image/png",
        sizeBytes = 51_200, localPath = if (full) "/data/local/qr.png" else null,
        storagePath = if (full) "u-1/v-1/doc-1/$id.png" else null,
        qrContent = if (full) "https://ejemplo.pe/verificar/123" else null,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    private fun settings(id: String, full: Boolean) = UserSettingsEntity(
        id = id, userId = id, workspaceName = "Mantenimientos de Erick",
        alertKmType = if (full) KmAlertType.PERCENT else KmAlertType.REMAINING,
        alertKmValue = if (full) 90 else 500, alertDaysBefore = 15, pendingRepeatDays = 7,
        kmReminderEveryDays = 3, kmReminderHour = 9, notificationsEnabled = full,
        createdAt = t0, updatedAt = t0, deletedAt = null, syncState = SyncState.PENDING,
    )

    /** Una entidad de ejemplo con acceso a su DAO de sincronización. */
    private class Sample<E : Syncable>(
        val table: String,
        val entity: E,
        val dao: (CarLogDatabase) -> SyncDao<E>,
        val toJson: (E) -> JsonObject,
    ) {
        suspend fun insert(db: CarLogDatabase) = dao(db).upsertAll(listOf(entity))
        fun originalJson() = toJson(entity)
        suspend fun loaded(db: CarLogDatabase): E? = dao(db).findByIds(listOf(entity.id)).firstOrNull()
        fun loadedJson(loaded: E) = toJson(loaded)
        suspend fun check(db: CarLogDatabase, extra: (E) -> Unit = {}) {
            val loaded = loaded(db)
            assertNotNull("${table}/${entity.id}: no se descargó", loaded)
            assertEquals("${table}/${entity.id}: columnas distintas", originalJson(), loadedJson(loaded!!))
            assertEquals("${table}/${entity.id}: estado", SyncState.SYNCED, loaded.syncState)
            extra(loaded)
        }
    }

    private fun samples(): List<Sample<*>> {
        val list = mutableListOf<Sample<*>>()
        for (full in listOf(true, false)) {
            val tag = if (full) "full" else "min"
            list += Sample("user_settings", settings("$tag-user", full), { it.userSettingsSyncDao() }, { it.toJson() })
            list += Sample("vehicles", vehicle("$tag-v", full), { it.vehicleSyncDao() }, { it.toJson() })
            list += Sample("activities", activity("$tag-a", full), { it.activitySyncDao() }, { it.toJson() })
            list += Sample("services", service("$tag-s", full), { it.serviceSyncDao() }, { it.toJson() })
            list += Sample("parts", part("$tag-p", full), { it.partSyncDao() }, { it.toJson() })
            list += Sample("document_types", documentType("$tag-dt", full), { it.documentTypeSyncDao() }, { it.toJson() })
            list += Sample("service_activities", serviceActivity("$tag-sa"), { it.serviceActivitySyncDao() }, { it.toJson() })
            list += Sample("vehicle_plan_items", planItem("$tag-pi", full), { it.vehiclePlanItemSyncDao() }, { it.toJson() })
            list += Sample("maintenances", maintenance("$tag-m", full), { it.maintenanceSyncDao() }, { it.toJson() })
            list += Sample("vehicle_mileage", mileage("$tag-km", full), { it.mileageReadingSyncDao() }, { it.toJson() })
            list += Sample("maintenance_activities", maintenanceActivity("$tag-ma"), { it.maintenanceActivitySyncDao() }, { it.toJson() })
            list += Sample("maintenance_parts", maintenancePart("$tag-mp", full), { it.maintenancePartSyncDao() }, { it.toJson() })
            list += Sample("maintenance_files", maintenanceFile("$tag-mf", full), { it.maintenanceFileSyncDao() }, { it.toJson() })
            list += Sample("vehicle_documents", document("$tag-doc", full), { it.vehicleDocumentSyncDao() }, { it.toJson() })
            list += Sample("vehicle_document_files", documentFile("$tag-df", full), { it.vehicleDocumentFileSyncDao() }, { it.toJson() })
        }
        return list
    }

    // --- Pruebas -------------------------------------------------------------------------

    @Test
    fun `las 15 tablas viajan al servidor y vuelven a un dispositivo nuevo sin perder ninguna columna`() = runBlocking {
        val samples = samples()
        samples.forEach { it.insert(db) }
        assertEquals(30, db.syncTables().sumOf { table -> table.observeUnsyncedCount().first() })

        // Dispositivo A envía todo.
        val sent = engineFor(db).run() as SyncOutcome.Completed
        assertEquals(30, sent.pushed)
        assertEquals(0, sent.rejected)
        assertEquals(0, db.syncTables().sumOf { table -> table.observeUnsyncedCount().first() })

        // El servidor recibió las columnas en snake_case y sin campos solo locales.
        val serverVehicle = remote.data.getValue("vehicles").getValue("full-v")
        assertEquals("ABC-123", serverVehicle.stringOrNull("plate"))
        assertEquals("u-1/full-v/foto.jpg", serverVehicle.stringOrNull("photo_storage_path"))
        assertFalse(serverVehicle.containsKey("photoLocalPath"))
        assertFalse(serverVehicle.containsKey("photo_local_path"))
        assertNotNull(serverVehicle.stringOrNull("updated_at"))

        // Dispositivo B (base vacía) descarga todo.
        val db2 = newDb()
        try {
            val received = engineFor(db2).run() as SyncOutcome.Completed
            assertEquals(30, received.pulled)
            samples.forEach { it.check(db2) }
        } finally {
            db2.close()
        }
    }

    @Test
    fun `el updatedAt local pasa a ser el del servidor tras sincronizar`() = runBlocking {
        db.vehicleSyncDao().upsertAll(listOf(vehicle("v-1", full = false)))

        engineFor(db).run()

        val local = db.vehicleSyncDao().findByIds(listOf("v-1")).single()
        val server = remote.data.getValue("vehicles").getValue("v-1").instant("updated_at")
        assertEquals(SyncState.SYNCED, local.syncState)
        // Room guarda milisegundos; el servidor entrega microsegundos.
        assertEquals(server.toEpochMilli(), local.updatedAt.toEpochMilli())
    }

    @Test
    fun `al descargar se conservan las columnas que solo existen en el dispositivo`() = runBlocking {
        db.vehicleSyncDao().upsertAll(listOf(vehicle("v-1", full = true)))
        engineFor(db).run() // queda SYNCED con photoLocalPath local

        // Otro dispositivo cambia una columna sincronizable del mismo vehículo.
        val current = remote.data.getValue("vehicles").getValue("v-1")
        remote.seed(
            "vehicles", "v-1",
            fields = mapOf(
                "user_id" to userId, "plate" to "NUEVA-PLACA", "brand" to "Hyundai", "model" to "Refine",
                "fuel_type" to "DIESEL", "status" to "ACTIVE", "created_at" to current.stringOrNull("created_at"),
                "year" to "2015", "photo_storage_path" to "u-1/v-1/otra.jpg",
            ),
        )

        engineFor(db).run()

        val local = db.vehicleSyncDao().findByIds(listOf("v-1")).single()
        assertEquals("NUEVA-PLACA", local.plate)
        assertEquals("/data/local/foto.jpg", local.photoLocalPath) // se conserva
        assertEquals("u-1/v-1/otra.jpg", local.photoStoragePath)
    }

    @Test
    fun `una edicion durante el envio queda pendiente y no se pierde`() = runBlocking {
        db.vehicleSyncDao().upsertAll(listOf(vehicle("v-1", full = false)))
        remote.onUpsert = { table, _ ->
            if (table == "vehicles") {
                // El usuario edita el vehículo mientras se envía la versión anterior.
                runBlocking {
                    val current = db.vehicleSyncDao().findByIds(listOf("v-1")).single()
                    db.vehicleSyncDao().upsertAll(
                        listOf(current.copy(plate = "EDITADA", updatedAt = t0.plusSeconds(30), syncState = SyncState.PENDING)),
                    )
                }
            }
            null
        }

        engineFor(db).run()

        val afterFirst = db.vehicleSyncDao().findByIds(listOf("v-1")).single()
        assertEquals("EDITADA", afterFirst.plate)
        assertEquals(SyncState.PENDING, afterFirst.syncState)

        remote.onUpsert = { _, _ -> null }
        engineFor(db).run()

        val afterSecond = db.vehicleSyncDao().findByIds(listOf("v-1")).single()
        assertEquals(SyncState.SYNCED, afterSecond.syncState)
        assertEquals("EDITADA", remote.data.getValue("vehicles").getValue("v-1").stringOrNull("plate"))
    }

    @Test
    fun `sin conexion los registros siguen pendientes y el contador los refleja`() = runBlocking {
        db.vehicleSyncDao().upsertAll(listOf(vehicle("v-1", full = false), vehicle("v-2", full = false)))
        remote.onUpsert = { _, _ -> RemoteException.Network(IOException("sin red")) }

        val outcome = engineFor(db).run()

        assertEquals(SyncOutcome.NoConnection, outcome)
        assertEquals(2, db.vehicleSyncDao().observeUnsyncedCount().first())
        assertTrue(db.vehicleSyncDao().findByIds(listOf("v-1", "v-2")).all { it.syncState == SyncState.PENDING })

        // Vuelve la conexión.
        remote.onUpsert = { _, _ -> null }
        val ok = engineFor(db).run() as SyncOutcome.Completed
        assertEquals(2, ok.pushed)
        assertEquals(0, db.vehicleSyncDao().observeUnsyncedCount().first())
    }

    @Test
    fun `un registro rechazado queda en ERROR y los demas se sincronizan`() = runBlocking {
        db.vehicleSyncDao().upsertAll(
            listOf(
                vehicle("v-1", full = false),
                vehicle("v-2", full = false).copy(plate = "MALA"),
                vehicle("v-3", full = false),
            ),
        )
        remote.onUpsert = { _, rows ->
            if (rows.any { it.stringOrNull("plate") == "MALA" }) RemoteException.Rejected(400, "check") else null
        }

        val outcome = engineFor(db).run() as SyncOutcome.Completed

        assertEquals(1, outcome.rejected)
        val states = db.vehicleSyncDao().findByIds(listOf("v-1", "v-2", "v-3")).associate { it.id to it.syncState }
        assertEquals(SyncState.SYNCED, states["v-1"])
        assertEquals(SyncState.ERROR, states["v-2"])
        assertEquals(SyncState.SYNCED, states["v-3"])
    }

    @Test
    fun `lo pendiente localmente no se pisa con lo descargado`() = runBlocking {
        remote.seed("vehicles", "v-1", mapOf("user_id" to userId, "plate" to "SERVIDOR", "brand" to "B", "model" to "M",
            "fuel_type" to "DIESEL", "status" to "ACTIVE", "created_at" to t0.toString()))
        db.vehicleSyncDao().upsertAll(listOf(vehicle("v-1", full = false).copy(plate = "LOCAL")))
        remote.onUpsert = { _, _ -> RemoteException.Rejected(400, "rechazado") }

        engineFor(db).run()

        val local = db.vehicleSyncDao().findByIds(listOf("v-1")).single()
        assertEquals("LOCAL", local.plate)
        assertEquals(SyncState.ERROR, local.syncState)
    }

    @Test
    fun `la segunda sincronizacion no descarga de nuevo lo ya recibido`() = runBlocking {
        remote.seed("vehicles", "v-1", mapOf("user_id" to userId, "plate" to "REMOTO", "brand" to "B", "model" to "M",
            "fuel_type" to "DIESEL", "status" to "ACTIVE", "created_at" to t0.toString()))
        engineFor(db).run()
        remote.fetchCalls.clear()

        val outcome = engineFor(db).run() as SyncOutcome.Completed

        assertEquals(0, outcome.pulled)
        val cursor = RoomCursorStore(db.syncCursorDao()).get("vehicles")
        assertNotNull(cursor)
        assertEquals("v-1", cursor!!.id)
        assertEquals(cursor, remote.fetchCalls.first { it.first == "vehicles" }.second)
    }

    @Test
    fun `una fila invalida del servidor se ignora sin romper la sincronizacion`() = runBlocking {
        // Falta el campo obligatorio "plate".
        remote.seed("vehicles", "v-bad", mapOf("user_id" to userId, "brand" to "B", "model" to "M",
            "fuel_type" to "DIESEL", "status" to "ACTIVE", "created_at" to t0.toString()))
        remote.seed("vehicles", "v-ok", mapOf("user_id" to userId, "plate" to "OK", "brand" to "B", "model" to "M",
            "fuel_type" to "DIESEL", "status" to "ACTIVE", "created_at" to t0.toString()))

        val outcome = engineFor(db).run() as SyncOutcome.Completed

        assertEquals(1, outcome.pulled)
        assertNull(db.vehicleSyncDao().findByIds(listOf("v-bad")).firstOrNull())
        assertEquals("OK", db.vehicleSyncDao().findByIds(listOf("v-ok")).single().plate)
    }
}
