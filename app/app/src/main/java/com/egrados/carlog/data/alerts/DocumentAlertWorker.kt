package com.egrados.carlog.data.alerts

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.egrados.carlog.R
import com.egrados.carlog.data.local.dao.AlertStateDao
import com.egrados.carlog.data.local.entity.AlertStateEntity
import com.egrados.carlog.data.repository.DocumentRepository
import com.egrados.carlog.data.repository.SettingsRepository
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.Vehicle
import com.egrados.carlog.domain.model.VehicleDocument
import com.egrados.carlog.domain.model.VehicleStatus
import com.egrados.carlog.domain.usecase.AlertAction
import com.egrados.carlog.domain.usecase.AlertDecider
import com.egrados.carlog.domain.usecase.AlertState
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Clock
import kotlinx.coroutines.flow.first

/**
 * Tarea diaria (sección 19, con las mismas consideraciones de segundo plano de la 17.1) que
 * revisa los documentos vigentes de todos los vehículos activos y notifica los que entran en
 * "Próximo" (a vencer) o "Pendiente" (vencido), con la misma repetición/postergación que los
 * mantenimientos (sección 16.5).
 */
@HiltWorker
class DocumentAlertWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val vehicles: VehicleRepository,
    private val documents: DocumentRepository,
    private val settings: SettingsRepository,
    private val alertStateDao: AlertStateDao,
    private val notificationHelper: NotificationHelper,
    private val clock: Clock,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        notificationHelper.ensureChannel()
        val userSettings = settings.observe().first() ?: return Result.success()
        if (!userSettings.notificationsEnabled) return Result.success()

        val now = clock.instant()
        val activeVehicles = vehicles.observeVehicles(VehicleStatus.ACTIVE).first()
        for (vehicle in activeVehicles) {
            val vehicleDocuments = documents.observeByVehicle(vehicle.id).first()
            for (document in vehicleDocuments) {
                handle(vehicle, document, now, userSettings.pendingRepeatDays)
            }
        }
        return Result.success()
    }

    private suspend fun handle(vehicle: Vehicle, document: VehicleDocument, now: java.time.Instant, pendingRepeatDays: Int) {
        val alertKey = alertKey(document.id)
        val existingEntity = alertStateDao.get(alertKey)
        val existing = existingEntity?.let { AlertState(it.lastNotifiedStatus, it.lastNotifiedAt, it.snoozedUntil) }

        when (val action = AlertDecider.decide(document.due.status, existing, now, pendingRepeatDays)) {
            is AlertAction.Notify -> {
                notify(vehicle, document)
                alertStateDao.upsert(
                    AlertStateEntity(alertKey, action.newState.status, action.newState.lastNotifiedAt, action.newState.snoozedUntil),
                )
            }
            AlertAction.Clear -> alertStateDao.delete(alertKey)
            AlertAction.NoOp -> Unit
        }
    }

    private fun notify(vehicle: Vehicle, document: VehicleDocument) {
        val detail = AlertText.dueSummary(applicationContext, document.due)
        val title = if (document.due.status == DueStatus.OVERDUE) {
            applicationContext.getString(R.string.notification_document_overdue_title)
        } else {
            applicationContext.getString(R.string.notification_document_upcoming_title, document.documentTypeName)
        }
        val message = applicationContext.getString(R.string.notification_document_message, document.documentTypeName, vehicle.displayName, detail)
        notificationHelper.notifyDocument(document.id.hashCode(), title, message, vehicle.id)
    }

    /** Prefijo para no compartir la misma tabla de estado de alertas con los ids de elementos del plan. */
    private fun alertKey(documentId: String) = "doc:$documentId"
}
