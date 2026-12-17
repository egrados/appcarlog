package com.egrados.carlog.data.sync

import com.egrados.carlog.data.local.CarLogDatabase
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Indicador de sincronización que se muestra al usuario (sección 25.3). */
enum class SyncIndicator { SYNCED, PENDING, SYNCING, ERROR }

data class SyncStatus(
    val indicator: SyncIndicator,
    /** Registros que todavía no están sincronizados. */
    val pendingCount: Int,
    val isOnline: Boolean,
)

@Singleton
class SyncStatusRepository @Inject constructor(
    database: CarLogDatabase,
    manager: SyncManager,
    connectivity: ConnectivityObserver,
) {
    private val tables = database.syncTables()

    /** Total de registros no sincronizados en todas las tablas. */
    private val unsyncedCount: Flow<Int> = combine(tables.map { it.observeUnsyncedCount() }) { counts ->
        counts.sum()
    }

    val status: Flow<SyncStatus> = combine(
        unsyncedCount,
        manager.running,
        manager.lastOutcome,
        connectivity.isOnline,
    ) { unsynced, running, outcome, online ->
        val failed = outcome is SyncOutcome.ServerError ||
            outcome == SyncOutcome.AuthRequired ||
            (outcome is SyncOutcome.Completed && outcome.rejected > 0)
        val indicator = when {
            running -> SyncIndicator.SYNCING
            unsynced == 0 -> SyncIndicator.SYNCED
            failed -> SyncIndicator.ERROR
            else -> SyncIndicator.PENDING
        }
        SyncStatus(indicator, unsynced, online)
    }.distinctUntilChanged()
}
