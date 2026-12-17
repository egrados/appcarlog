package com.egrados.carlog.data.sync

import kotlinx.serialization.json.JsonObject

/** Resultado de una ejecución de la sincronización. */
sealed interface SyncOutcome {
    /**
     * La sincronización terminó. [rejected] es la cantidad de registros que el servidor
     * rechazó; quedan en ERROR y se reintentan en la siguiente ejecución.
     */
    data class Completed(val pushed: Int, val pulled: Int, val rejected: Int) : SyncOutcome

    /** No hubo conexión: los datos se conservaron y se reintentará. */
    data object NoConnection : SyncOutcome

    /** La sesión no es válida: el usuario debe volver a iniciar sesión. */
    data object AuthRequired : SyncOutcome

    data class ServerError(val message: String) : SyncOutcome
}

/**
 * Motor de sincronización (sección 25 de la especificación).
 *
 * En cada ejecución **envía** primero los cambios locales pendientes y luego **descarga** los
 * cambios remotos, tabla por tabla en el orden en que se le entregan (padres antes que hijos).
 * Nunca marca un registro como sincronizado sin confirmación del servidor, y el envío es
 * idempotente (upsert por id), de modo que un reintento no crea duplicados.
 *
 * Conflictos: si un registro descargado tiene cambios locales sin enviar, prevalece lo local.
 * Si dos dispositivos editan lo mismo, gana la última escritura que llega al servidor.
 *
 * No es seguro ejecutarlo en paralelo consigo mismo; [SyncManager] garantiza una sola ejecución.
 */
class SyncEngine(
    private val tables: List<SyncTable>,
    private val remote: RemoteDataSource,
    private val cursors: CursorStore,
    private val transactions: TransactionRunner,
    private val pageSize: Int = 200,
) {
    init {
        require(pageSize > 0) { "pageSize debe ser positivo" }
    }

    suspend fun run(): SyncOutcome {
        var pushed = 0
        var pulled = 0
        var rejected = 0
        try {
            tables.forEach { it.resetStuck() }
            for (table in tables) {
                val result = push(table)
                pushed += result.pushed
                rejected += result.rejected
            }
            for (table in tables) {
                pulled += pull(table)
            }
        } catch (e: RemoteException.Network) {
            return SyncOutcome.NoConnection
        } catch (e: RemoteException.Auth) {
            return SyncOutcome.AuthRequired
        } catch (e: RemoteException.Server) {
            return SyncOutcome.ServerError(e.message.orEmpty())
        } catch (e: RemoteException.Rejected) {
            // Un rechazo no debería escapar de push (se aísla por registro); por si ocurre en la descarga.
            return SyncOutcome.ServerError(e.message.orEmpty())
        }
        return SyncOutcome.Completed(pushed, pulled, rejected)
    }

    private class PushResult(val pushed: Int, val rejected: Int)

    private suspend fun push(table: SyncTable): PushResult {
        var pushed = 0
        var rejected = 0
        var afterId = ""
        while (true) {
            val batch = table.claimPending(afterId, pageSize)
            if (batch.isEmpty()) break
            afterId = batch.last().id
            try {
                pushed += pushBatch(table, batch)
            } catch (e: RemoteException.Rejected) {
                // El lote fue rechazado: se prueba registro por registro para aislar el problema.
                val remaining = batch.toMutableList()
                try {
                    while (remaining.isNotEmpty()) {
                        val record = remaining.first()
                        try {
                            pushed += pushBatch(table, listOf(record))
                        } catch (single: RemoteException.Rejected) {
                            table.release(listOf(record), asError = true)
                            rejected++
                        }
                        remaining.removeAt(0)
                    }
                } catch (transient: RemoteException) {
                    table.release(remaining, asError = false)
                    throw transient
                }
            } catch (e: RemoteException) {
                table.release(batch, asError = false)
                throw e
            }
        }
        return PushResult(pushed, rejected)
    }

    /** Envía un lote y devuelve cuántos registros confirmó el servidor. */
    private suspend fun pushBatch(table: SyncTable, batch: List<PendingRecord>): Int {
        val returned = remote.upsert(table.name, batch.map { it.json })
        val byId: Map<String, JsonObject> = returned.associateBy { it.string("id") }
        var confirmed = 0
        for (record in batch) {
            val row = byId[record.id] ?: continue
            confirmed++
            table.markSynced(record, row.instant("updated_at"))
        }
        // Lo que no se confirmó, o cambió mientras se enviaba, no debe quedar en SYNCING.
        table.release(batch, asError = false)
        return confirmed
    }

    private suspend fun pull(table: SyncTable): Int {
        var cursor = cursors.get(table.name)
        var applied = 0
        while (true) {
            val rows = remote.fetchChanges(table.name, cursor, pageSize)
            if (rows.isEmpty()) break
            val last = rows.last()
            val next = SyncCursor(
                updatedAt = parseInstant(last.string("updated_at")).toString(),
                id = last.string("id"),
            )
            // Datos y cursor se guardan juntos: si se interrumpe, no queda un cursor adelantado.
            applied += transactions.run {
                val result = table.applyPulled(rows)
                cursors.set(table.name, next)
                result.applied
            }
            cursor = next
            if (rows.size < pageSize) break
        }
        return applied
    }
}
