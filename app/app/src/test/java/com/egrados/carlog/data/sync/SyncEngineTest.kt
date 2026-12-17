package com.egrados.carlog.data.sync

import com.egrados.carlog.data.local.entity.SyncState
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SyncEngineTest {

    private lateinit var remote: FakeRemote
    private lateinit var cursors: FakeCursorStore
    private lateinit var vehicles: FakeTable
    private lateinit var maintenances: FakeTable

    @Before
    fun setUp() {
        remote = FakeRemote()
        cursors = FakeCursorStore()
        vehicles = FakeTable("vehicles")
        maintenances = FakeTable("maintenances")
    }

    private fun engine(pageSize: Int = 200) = SyncEngine(
        tables = listOf(vehicles, maintenances), // padres primero
        remote = remote,
        cursors = cursors,
        transactions = DirectTransactions(),
        pageSize = pageSize,
    )

    // --- Envío ---

    @Test
    fun `envia los pendientes y los marca como sincronizados`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))

        val outcome = engine().run()

        assertEquals(SyncOutcome.Completed(pushed = 1, pulled = 1, rejected = 0), outcome)
        assertEquals(SyncState.SYNCED, vehicles.state("v1"))
        assertEquals("ABC-123", remote.data.getValue("vehicles").getValue("v1").stringOrNull("plate"))
    }

    @Test
    fun `una segunda ejecucion no vuelve a enviar lo ya sincronizado`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))
        engine().run()
        remote.upsertCalls.clear()

        engine().run()

        assertTrue(remote.upsertCalls.isEmpty())
    }

    @Test
    fun `envia primero los padres y luego los hijos`() = runTest {
        maintenances.edit("m1", mapOf("vehicle_id" to "v1"))
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))

        engine().run()

        assertEquals(listOf("vehicles", "maintenances"), remote.upsertOrder)
    }

    @Test
    fun `un reintento tras fallar la confirmacion no duplica el registro`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))
        // El servidor recibe el envío pero la respuesta no llega: el registro sigue pendiente localmente.
        remote.seed("vehicles", "v1", mapOf("plate" to "ABC-123"))
        remote.onUpsert = { _, _ -> RemoteException.Network(IOException("se corto la respuesta")) }
        assertEquals(SyncOutcome.NoConnection, engine().run())
        assertEquals(SyncState.PENDING, vehicles.state("v1"))

        remote.onUpsert = { _, _ -> null }
        engine().run()

        assertEquals(SyncState.SYNCED, vehicles.state("v1"))
        assertEquals(1, remote.data.getValue("vehicles").size) // sigue siendo una sola fila
    }

    @Test
    fun `pagina los envios`() = runTest {
        (1..5).forEach { vehicles.edit("v$it", mapOf("plate" to "P$it")) }

        engine(pageSize = 2).run()

        val vehicleCalls = remote.upsertCalls.filter { it.first == "vehicles" }
        assertEquals(listOf(2, 2, 1), vehicleCalls.map { it.second.size })
        assertTrue(vehicles.rows.values.all { it.state == SyncState.SYNCED })
    }

    // --- Fallos ---

    @Test
    fun `sin conexion conserva los datos como pendientes`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))
        remote.onUpsert = { _, _ -> RemoteException.Network(IOException("sin red")) }

        val outcome = engine().run()

        assertEquals(SyncOutcome.NoConnection, outcome)
        assertEquals(SyncState.PENDING, vehicles.state("v1"))
        assertEquals("ABC-123", vehicles.field("v1", "plate"))
    }

    @Test
    fun `sin conexion en la descarga tambien se informa`() = runTest {
        remote.onFetch = { RemoteException.Network(IOException("sin red")) }
        assertEquals(SyncOutcome.NoConnection, engine().run())
    }

    @Test
    fun `sesion invalida pide iniciar sesion y no pierde datos`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))
        remote.onUpsert = { _, _ -> RemoteException.Auth("JWT expired") }

        assertEquals(SyncOutcome.AuthRequired, engine().run())
        assertEquals(SyncState.PENDING, vehicles.state("v1"))
    }

    @Test
    fun `un error del servidor se reintenta mas tarde`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))
        remote.onUpsert = { _, _ -> RemoteException.Server(503, "no disponible") }

        assertTrue(engine().run() is SyncOutcome.ServerError)
        assertEquals(SyncState.PENDING, vehicles.state("v1"))
    }

    @Test
    fun `un registro rechazado queda en ERROR y no bloquea a los demas`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "OK-1"))
        vehicles.edit("v2", mapOf("plate" to "MALA"))
        vehicles.edit("v3", mapOf("plate" to "OK-3"))
        remote.onUpsert = { _, rows ->
            if (rows.any { it.stringOrNull("plate") == "MALA" }) RemoteException.Rejected(400, "check violation") else null
        }

        val outcome = engine().run()

        assertEquals(SyncState.SYNCED, vehicles.state("v1"))
        assertEquals(SyncState.ERROR, vehicles.state("v2"))
        assertEquals(SyncState.SYNCED, vehicles.state("v3"))
        assertEquals(1, (outcome as SyncOutcome.Completed).rejected)
    }

    @Test
    fun `un registro en ERROR se reintenta en la siguiente ejecucion`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "MALA"))
        remote.onUpsert = { _, _ -> RemoteException.Rejected(400, "check violation") }
        engine().run()
        assertEquals(SyncState.ERROR, vehicles.state("v1"))

        // Se corrige la causa (por ejemplo, ya existe el padre) y se reintenta.
        remote.onUpsert = { _, _ -> null }
        engine().run()

        assertEquals(SyncState.SYNCED, vehicles.state("v1"))
    }

    @Test
    fun `un cierre inesperado no deja registros trabados en SYNCING`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))
        vehicles.rows.getValue("v1").state = SyncState.SYNCING // quedó así al cerrarse la app

        engine().run()

        assertEquals(SyncState.SYNCED, vehicles.state("v1"))
    }

    @Test
    fun `si el registro se edita mientras se envia no se marca como sincronizado`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "VIEJA"))
        remote.onUpsert = { _, _ ->
            // El usuario edita el registro mientras el envío está en curso.
            vehicles.edit("v1", mapOf("plate" to "NUEVA"))
            null
        }

        engine().run()

        // La edición posterior sigue pendiente y se enviará en la próxima ejecución.
        assertEquals(SyncState.PENDING, vehicles.state("v1"))
        assertEquals("NUEVA", vehicles.field("v1", "plate"))

        remote.onUpsert = { _, _ -> null }
        engine().run()
        assertEquals(SyncState.SYNCED, vehicles.state("v1"))
        assertEquals("NUEVA", remote.data.getValue("vehicles").getValue("v1").stringOrNull("plate"))
    }

    // --- Descarga ---

    @Test
    fun `descarga los cambios remotos y guarda el cursor`() = runTest {
        remote.seed("vehicles", "v9", mapOf("plate" to "REMOTO"))

        val outcome = engine().run() as SyncOutcome.Completed

        assertEquals(1, outcome.pulled)
        assertEquals("REMOTO", vehicles.field("v9", "plate"))
        assertEquals(SyncState.SYNCED, vehicles.state("v9"))
        assertEquals("v9", cursors.cursors.getValue("vehicles").id)
    }

    @Test
    fun `la segunda descarga parte del cursor y no repite filas`() = runTest {
        remote.seed("vehicles", "v9", mapOf("plate" to "REMOTO"))
        engine().run()
        remote.fetchCalls.clear()

        val outcome = engine().run() as SyncOutcome.Completed

        assertEquals(0, outcome.pulled)
        assertEquals("v9", remote.fetchCalls.first { it.first == "vehicles" }.second?.id)
    }

    @Test
    fun `descarga con paginas y con marcas de tiempo iguales sin perder ni repetir filas`() = runTest {
        // Cinco filas con exactamente la misma marca de tiempo (como un alta en lote).
        val same = "2026-09-21T15:00:00.123456+00:00"
        (1..5).forEach { remote.seed("vehicles", "v$it", mapOf("plate" to "P$it"), updatedAt = same) }

        val outcome = engine(pageSize = 2).run() as SyncOutcome.Completed

        assertEquals(5, outcome.pulled)
        assertEquals(setOf("v1", "v2", "v3", "v4", "v5"), vehicles.rows.keys)
        // Se pidieron 3 páginas de vehículos (2 + 2 + 1), no una cantidad infinita.
        assertEquals(3, remote.fetchCalls.count { it.first == "vehicles" })
    }

    @Test
    fun `descarga los cambios de una fila ya conocida`() = runTest {
        remote.seed("vehicles", "v1", mapOf("plate" to "ANTES"))
        engine().run()
        remote.seed("vehicles", "v1", mapOf("plate" to "DESPUES"))

        engine().run()

        assertEquals("DESPUES", vehicles.field("v1", "plate"))
    }

    @Test
    fun `un registro rechazado conserva su version local aunque el servidor tenga otra`() = runTest {
        remote.seed("vehicles", "v1", mapOf("plate" to "SERVIDOR"))
        vehicles.edit("v1", mapOf("plate" to "LOCAL"))
        remote.onUpsert = { _, _ -> RemoteException.Rejected(400, "rechazado") }

        engine().run()

        // No se pisa con la versión del servidor: el usuario no pierde su cambio.
        assertEquals("LOCAL", vehicles.field("v1", "plate"))
        assertEquals(SyncState.ERROR, vehicles.state("v1"))
    }

    @Test
    fun `una fila local pendiente no se pisa al descargar aunque el servidor tenga otra version`() = runTest {
        remote.seed("vehicles", "v1", mapOf("plate" to "SERVIDOR"))
        vehicles.edit("v1", mapOf("plate" to "LOCAL"))
        // Se aplica solo la descarga: se llama directo a la tabla como lo hace el motor.
        val rows = remote.fetchChanges("vehicles", null, 10)

        val result = vehicles.applyPulled(rows)

        assertEquals(0, result.applied)
        assertEquals(1, result.skippedLocalChanges)
        assertEquals("LOCAL", vehicles.field("v1", "plate"))
    }

    @Test
    fun `sin datos no hace nada y termina bien`() = runTest {
        val outcome = engine().run()

        assertEquals(SyncOutcome.Completed(0, 0, 0), outcome)
        assertNull(cursors.cursors["vehicles"])
    }
}
