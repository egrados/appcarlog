package com.egrados.carlog.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Tarea de WorkManager que ejecuta una sincronización. */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncManager: SyncManager,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = when (syncManager.syncNow()) {
        // Otra sincronización ya estaba en curso, o terminó bien.
        null, is SyncOutcome.Completed -> Result.success()
        // Sin sesión: no tiene sentido reintentar hasta que el usuario inicie sesión.
        SyncOutcome.AuthRequired -> Result.success()
        // Fallos temporales: WorkManager reintenta con espera creciente.
        SyncOutcome.NoConnection, is SyncOutcome.ServerError ->
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
    }
}
