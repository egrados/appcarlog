package com.egrados.carlog.data.local.dao

import com.egrados.carlog.data.local.entity.SyncState
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** Estado de sincronización de un registro, para decidir si una fila descargada puede aplicarse. */
data class SyncStateRow(val id: String, val syncState: SyncState)

/**
 * Operaciones de sincronización comunes a todas las tablas. Las implementaciones concretas
 * (una por tabla) las genera tools/generate_sync.py como DAOs de Room.
 */
interface SyncDao<E> {
    /** Registros PENDING o ERROR con id mayor a [afterId], ordenados por id. */
    suspend fun pending(afterId: String, limit: Int): List<E>

    suspend fun markSyncing(ids: List<String>): Int

    /**
     * Marca el registro como SYNCED y fija el `updatedAt` del servidor, **solo si** no cambió
     * mientras se enviaba (mismo `updatedAt` local) y sigue en SYNCING.
     */
    suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    /** Devuelve a PENDING los registros que siguen en SYNCING. */
    suspend fun releaseToPending(ids: List<String>): Int

    /** Marca como ERROR los registros que siguen en SYNCING. */
    suspend fun releaseToError(ids: List<String>): Int

    /** Recuperación tras un cierre inesperado: lo que quedó en SYNCING vuelve a PENDING. */
    suspend fun resetStuckSyncing(): Int

    suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    suspend fun findByIds(ids: List<String>): List<E>

    suspend fun upsertAll(items: List<E>)

    /** Cantidad de registros que no están SYNCED (pendientes, enviándose o con error). */
    fun observeUnsyncedCount(): Flow<Int>

    /** Toma los pendientes y los marca SYNCING en una sola transacción. */
    suspend fun claimPending(afterId: String, limit: Int): List<E>
}
