package com.egrados.carlog.data.bootstrap

import com.egrados.carlog.data.local.dao.SettingsDao
import com.egrados.carlog.data.remote.remoteCall
import com.egrados.carlog.data.sync.RemoteException
import com.egrados.carlog.data.sync.SyncManager
import com.egrados.carlog.data.sync.SyncOutcome
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

sealed interface BootstrapResult {
    data object Ready : BootstrapResult

    /** Sin Internet: el primer ingreso lo necesita (sección 4). */
    data object NoConnection : BootstrapResult

    data class Failed(val message: String) : BootstrapResult
}

/**
 * Prepara el espacio del usuario tras el primer inicio de sesión (pantalla "Preparando tu
 * espacio..."): pide a Supabase que cree sus datos iniciales y los descarga al dispositivo.
 */
@Singleton
class WorkspaceBootstrapper @Inject constructor(
    private val client: SupabaseClient,
    private val syncManager: SyncManager,
    private val settingsDao: SettingsDao,
) {
    suspend fun prepare(): BootstrapResult {
        try {
            // Idempotente: si el usuario ya tiene sus datos, no hace nada.
            remoteCall { client.postgrest.rpc("ensure_user_seed") }
        } catch (e: RemoteException.Network) {
            return BootstrapResult.NoConnection
        } catch (e: RemoteException.Auth) {
            return BootstrapResult.Failed("La sesión no es válida. Vuelve a iniciar sesión.")
        } catch (e: RemoteException) {
            return BootstrapResult.Failed(e.message ?: "No se pudo preparar tu espacio.")
        }

        return when (val outcome = syncManager.syncNow(wait = true)) {
            SyncOutcome.NoConnection -> BootstrapResult.NoConnection
            SyncOutcome.AuthRequired -> BootstrapResult.Failed("La sesión no es válida. Vuelve a iniciar sesión.")
            is SyncOutcome.ServerError -> BootstrapResult.Failed(outcome.message.ifBlank { "Error del servidor." })
            else ->
                if (settingsDao.observe().first() != null) {
                    BootstrapResult.Ready
                } else {
                    BootstrapResult.Failed("No se pudo descargar tu configuración. Intenta de nuevo.")
                }
        }
    }
}
