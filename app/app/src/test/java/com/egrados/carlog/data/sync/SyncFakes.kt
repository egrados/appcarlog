package com.egrados.carlog.data.sync

import com.egrados.carlog.data.local.entity.SyncState
import java.time.Instant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Servidor remoto simulado en memoria, con ganchos para provocar fallos. */
class FakeRemote : RemoteDataSource {
    /** tabla -> (id -> fila). */
    val data = mutableMapOf<String, MutableMap<String, JsonObject>>()

    /** Tablas en el orden en que se envió algo (para comprobar padres antes que hijos). */
    val upsertOrder = mutableListOf<String>()

    /** Cada llamada de envío: tabla y los ids enviados. */
    val upsertCalls = mutableListOf<Pair<String, List<String>>>()

    val fetchCalls = mutableListOf<Pair<String, SyncCursor?>>()

    /** Si devuelve una excepción para el envío, se lanza (el lote entero se considera fallido). */
    var onUpsert: (table: String, rows: List<JsonObject>) -> RemoteException? = { _, _ -> null }
    var onFetch: (table: String) -> RemoteException? = { null }

    private var tick = 0L

    private fun nextTimestamp(): String {
        tick++
        return Instant.parse("2026-09-21T12:00:00Z").plusNanos(tick * 1_000).toString()
    }

    /** Crea una fila en el servidor como si otro dispositivo la hubiera enviado. */
    fun seed(table: String, id: String, fields: Map<String, String?> = emptyMap(), updatedAt: String = nextTimestamp()) {
        val row = buildMap<String, kotlinx.serialization.json.JsonElement> {
            put("id", JsonPrimitive(id))
            put("updated_at", JsonPrimitive(updatedAt))
            fields.forEach { (k, v) -> put(k, if (v == null) kotlinx.serialization.json.JsonNull else JsonPrimitive(v)) }
        }
        data.getOrPut(table) { mutableMapOf() }[id] = JsonObject(row)
    }

    override suspend fun upsert(table: String, rows: List<JsonObject>): List<JsonObject> {
        onUpsert(table, rows)?.let { throw it }
        upsertOrder += table
        upsertCalls += table to rows.map { it.string("id") }
        return rows.map { row ->
            val stored = JsonObject(row + ("updated_at" to JsonPrimitive(nextTimestamp())))
            data.getOrPut(table) { mutableMapOf() }[stored.string("id")] = stored
            stored
        }
    }

    override suspend fun fetchChanges(table: String, after: SyncCursor?, limit: Int): List<JsonObject> {
        fetchCalls += table to after
        onFetch(table)?.let { throw it }
        return data[table].orEmpty().values
            .sortedWith(compareBy({ parseInstant(it.string("updated_at")) }, { it.string("id") }))
            .filter { row ->
                if (after == null) {
                    true
                } else {
                    val at = parseInstant(row.string("updated_at"))
                    val cursorAt = Instant.parse(after.updatedAt)
                    at > cursorAt || (at == cursorAt && row.string("id") > after.id)
                }
            }
            .take(limit)
    }
}

class FakeCursorStore : CursorStore {
    val cursors = mutableMapOf<String, SyncCursor>()
    override suspend fun get(table: String) = cursors[table]
    override suspend fun set(table: String, cursor: SyncCursor) {
        cursors[table] = cursor
    }
    override suspend fun clear() = cursors.clear()
}

class DirectTransactions : TransactionRunner {
    override suspend fun <T> run(block: suspend () -> T): T = block()
}

/** Fila local simulada. */
class FakeRow(
    val id: String,
    var json: JsonObject,
    var state: SyncState,
    var updatedAt: Instant,
)

/** Tabla local simulada con la misma semántica que los DAO de Room. */
class FakeTable(override val name: String) : SyncTable {
    val rows = mutableMapOf<String, FakeRow>()
    private var clock = 0L

    fun state(id: String): SyncState? = rows[id]?.state
    fun field(id: String, key: String): String? = rows[id]?.json?.stringOrNull(key)

    /** Crea o edita un registro local, como lo haría un repositorio: queda PENDING. */
    fun edit(id: String, fields: Map<String, String?> = emptyMap()) {
        clock++
        val json = JsonObject(
            buildMap {
                put("id", JsonPrimitive(id))
                fields.forEach { (k, v) ->
                    put(k, if (v == null) kotlinx.serialization.json.JsonNull else JsonPrimitive(v))
                }
            },
        )
        rows[id] = FakeRow(id, json, SyncState.PENDING, Instant.parse("2026-09-21T10:00:00Z").plusSeconds(clock))
    }

    override suspend fun resetStuck() {
        rows.values.filter { it.state == SyncState.SYNCING }.forEach { it.state = SyncState.PENDING }
    }

    override suspend fun claimPending(afterId: String, limit: Int): List<PendingRecord> {
        val claimed = rows.values
            .filter { (it.state == SyncState.PENDING || it.state == SyncState.ERROR) && it.id > afterId }
            .sortedBy { it.id }
            .take(limit)
        claimed.forEach { it.state = SyncState.SYNCING }
        return claimed.map { PendingRecord(it.id, it.updatedAt, it.json) }
    }

    override suspend fun markSynced(record: PendingRecord, serverUpdatedAt: Instant): Boolean {
        val row = rows[record.id] ?: return false
        if (row.updatedAt != record.localUpdatedAt || row.state != SyncState.SYNCING) return false
        row.state = SyncState.SYNCED
        row.updatedAt = serverUpdatedAt
        return true
    }

    override suspend fun release(records: List<PendingRecord>, asError: Boolean) {
        records.forEach { record ->
            val row = rows[record.id] ?: return@forEach
            if (row.state == SyncState.SYNCING) {
                row.state = if (asError) SyncState.ERROR else SyncState.PENDING
            }
        }
    }

    override suspend fun applyPulled(rows: List<JsonObject>): ApplyResult {
        var applied = 0
        var skipped = 0
        rows.forEach { json ->
            val id = json.string("id")
            val local = this.rows[id]
            if (local != null && local.state != SyncState.SYNCED) {
                skipped++
            } else {
                this.rows[id] = FakeRow(id, json, SyncState.SYNCED, parseInstant(json.string("updated_at")))
                applied++
            }
        }
        return ApplyResult(applied, skipped, 0)
    }

    override fun observeUnsyncedCount() = kotlinx.coroutines.flow.flowOf(0)
}
