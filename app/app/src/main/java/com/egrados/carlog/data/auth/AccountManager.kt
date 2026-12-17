package com.egrados.carlog.data.auth

import com.egrados.carlog.data.local.CarLogDatabase
import com.egrados.carlog.data.sync.SyncScheduler
import com.egrados.carlog.data.sync.syncTables
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

sealed interface SignOutResult {
    data object Done : SignOutResult

    /** Hay registros sin sincronizar; cerrar sesión los perdería (sección 4). */
    data class PendingChanges(val count: Int) : SignOutResult
}

/** Cierre de sesión seguro: avisa de datos sin sincronizar y limpia los datos locales. */
@Singleton
class AccountManager @Inject constructor(
    private val auth: AuthRepository,
    private val database: CarLogDatabase,
    private val scheduler: SyncScheduler,
) {
    /** Cantidad de registros locales que todavía no están en Supabase. */
    suspend fun pendingChanges(): Int =
        database.syncTables().sumOf { it.observeUnsyncedCount().first() }

    /**
     * Cierra la sesión. Si hay registros sin sincronizar y [force] es false, no hace nada y
     * devuelve [SignOutResult.PendingChanges] para que la interfaz pida confirmación.
     */
    suspend fun signOut(force: Boolean = false): SignOutResult {
        val pending = pendingChanges()
        if (pending > 0 && !force) return SignOutResult.PendingChanges(pending)

        scheduler.cancelAll()
        auth.signOut()
        // Se borran los datos locales para no mezclarlos si luego ingresa otra cuenta.
        withContext(Dispatchers.IO) { database.clearAllTables() }
        return SignOutResult.Done
    }
}
