package com.egrados.carlog.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Programa la sincronización en segundo plano con WorkManager (sección 25.4):
 *  - al haber cambios locales, con conexión disponible;
 *  - periódicamente (dos veces al día), lo que además mantiene actividad en el proyecto de Supabase.
 */
@Singleton
class SyncScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : SyncTrigger {
    private val workManager get() = WorkManager.getInstance(context)

    private val needsNetwork = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    /**
     * Pide una sincronización pronto. Si ya hay una en curso, se encadena otra a continuación,
     * de modo que los cambios hechos durante la ejecución no se queden esperando.
     */
    override fun requestSync() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(needsNetwork)
            .setInitialDelay(3, TimeUnit.SECONDS) // agrupa varios cambios seguidos
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Sincronización periódica; se puede llamar en cada arranque (no duplica). */
    fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(12, TimeUnit.HOURS)
            .setConstraints(needsNetwork)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancelAll() {
        workManager.cancelUniqueWork(WORK_NOW)
        workManager.cancelUniqueWork(WORK_PERIODIC)
    }

    private companion object {
        const val WORK_NOW = "sync-now"
        const val WORK_PERIODIC = "sync-periodic"
    }
}
