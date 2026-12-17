package com.egrados.carlog.data.sync

import com.egrados.carlog.data.local.dao.SyncDao
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.Syncable
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

/** Registro pendiente ya convertido a JSON, listo para enviarse. */
class PendingRecord(
    val id: String,
    /** `updatedAt` local en el momento de leerlo; permite detectar ediciones durante el envío. */
    val localUpdatedAt: Instant,
    val json: JsonObject,
)

/** Resultado de aplicar filas descargadas. */
data class ApplyResult(
    val applied: Int,
    /** Filas ignoradas porque el registro local tiene cambios sin enviar (prevalece lo local). */
    val skippedLocalChanges: Int,
    /** Filas ignoradas por no poder interpretarse. */
    val skippedInvalid: Int,
)

/** Una tabla sincronizable, tal como la ve el motor de sincronización. */
interface SyncTable {
    /** Nombre de la tabla en Supabase. */
    val name: String

    /** Recuperación tras un cierre inesperado: lo que quedó en SYNCING vuelve a PENDING. */
    suspend fun resetStuck()

    /** Toma hasta [limit] pendientes con id mayor a [afterId] y los marca SYNCING. */
    suspend fun claimPending(afterId: String, limit: Int): List<PendingRecord>

    /**
     * Marca como SYNCED un registro confirmado por el servidor. Devuelve false si el registro
     * cambió mientras se enviaba (queda pendiente para el siguiente envío).
     */
    suspend fun markSynced(record: PendingRecord, serverUpdatedAt: Instant): Boolean

    /** Devuelve a PENDING (o marca ERROR) los registros que siguen en SYNCING. */
    suspend fun release(records: List<PendingRecord>, asError: Boolean)

    /** Aplica filas descargadas, salvo las de registros con cambios locales sin enviar. */
    suspend fun applyPulled(rows: List<JsonObject>): ApplyResult

    /** Cantidad de registros que no están SYNCED. */
    fun observeUnsyncedCount(): Flow<Int>
}

/** Implementación genérica de [SyncTable] sobre un DAO de Room y las conversiones JSON de una entidad. */
internal class EntitySyncTable<E : Syncable>(
    override val name: String,
    private val dao: SyncDao<E>,
    private val toJson: (E) -> JsonObject,
    private val fromJson: (JsonObject, E?) -> E,
) : SyncTable {

    override suspend fun resetStuck() {
        dao.resetStuckSyncing()
    }

    override suspend fun claimPending(afterId: String, limit: Int): List<PendingRecord> =
        dao.claimPending(afterId, limit).map { PendingRecord(it.id, it.updatedAt, toJson(it)) }

    override suspend fun markSynced(record: PendingRecord, serverUpdatedAt: Instant): Boolean =
        dao.markSynced(record.id, record.localUpdatedAt, serverUpdatedAt) > 0

    override suspend fun release(records: List<PendingRecord>, asError: Boolean) {
        if (records.isEmpty()) return
        val ids = records.map { it.id }
        if (asError) dao.releaseToError(ids) else dao.releaseToPending(ids)
    }

    override suspend fun applyPulled(rows: List<JsonObject>): ApplyResult {
        if (rows.isEmpty()) return ApplyResult(0, 0, 0)

        val ids = rows.mapNotNull { it.stringOrNull("id") }
        val states = dao.syncStates(ids).associate { it.id to it.syncState }
        // Se leen las filas locales para conservar las columnas que solo existen en el dispositivo.
        val existing = dao.findByIds(ids).associateBy { it.id }

        var skippedLocal = 0
        var skippedInvalid = 0
        val toApply = mutableListOf<E>()
        for (row in rows) {
            val id = row.stringOrNull("id")
            if (id == null) {
                skippedInvalid++
                continue
            }
            val state = states[id]
            if (state != null && state != SyncState.SYNCED) {
                skippedLocal++
                continue
            }
            try {
                toApply += fromJson(row, existing[id])
            } catch (e: RuntimeException) {
                skippedInvalid++
            }
        }
        if (toApply.isNotEmpty()) dao.upsertAll(toApply)
        return ApplyResult(toApply.size, skippedLocal, skippedInvalid)
    }

    override fun observeUnsyncedCount(): Flow<Int> = dao.observeUnsyncedCount()
}
