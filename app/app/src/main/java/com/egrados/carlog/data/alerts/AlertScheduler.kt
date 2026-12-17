package com.egrados.carlog.data.alerts

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Programa las tareas de alertas en segundo plano (secciones 16, 17 y 19): una diaria para los
 * vencimientos del plan y otra para el recordatorio de kilometraje. La hora exacta es aproximada
 * (WorkManager no garantiza precisión; sección 17.1), y ambas también se relanzan al abrir la
 * aplicación por si el fabricante restringe las tareas en segundo plano.
 */
@Singleton
class AlertScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val workManager get() = WorkManager.getInstance(context)

    fun schedulePeriodic() {
        workManager.enqueueUniquePeriodicWork(
            WORK_MAINTENANCE,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<MaintenanceAlertWorker>(1, TimeUnit.DAYS).build(),
        )
        workManager.enqueueUniquePeriodicWork(
            WORK_DOCUMENT,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DocumentAlertWorker>(1, TimeUnit.DAYS).build(),
        )
        workManager.enqueueUniquePeriodicWork(
            WORK_MILEAGE,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<MileageReminderWorker>(1, TimeUnit.DAYS).build(),
        )
    }

    /** Recalcula ya mismo (sección 17.1: además de la tarea diaria, al abrir la aplicación). */
    fun runNow() {
        workManager.enqueueUniqueWork(
            WORK_MAINTENANCE_NOW,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<MaintenanceAlertWorker>().build(),
        )
        workManager.enqueueUniqueWork(
            WORK_DOCUMENT_NOW,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DocumentAlertWorker>().build(),
        )
    }

    private companion object {
        const val WORK_MAINTENANCE = "maintenance-alerts-daily"
        const val WORK_DOCUMENT = "document-alerts-daily"
        const val WORK_MILEAGE = "mileage-reminder-daily"
        const val WORK_MAINTENANCE_NOW = "maintenance-alerts-now"
        const val WORK_DOCUMENT_NOW = "document-alerts-now"
    }
}
