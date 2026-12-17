package com.egrados.carlog.data.alerts

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.egrados.carlog.R
import com.egrados.carlog.data.local.dao.AlertStateDao
import com.egrados.carlog.data.local.entity.AlertStateEntity
import com.egrados.carlog.data.repository.PlanStatusRepository
import com.egrados.carlog.data.repository.SettingsRepository
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.PlanItemStatus
import com.egrados.carlog.domain.model.Vehicle
import com.egrados.carlog.domain.model.VehicleStatus
import com.egrados.carlog.domain.usecase.AlertAction
import com.egrados.carlog.domain.usecase.AlertDecider
import com.egrados.carlog.domain.usecase.AlertState
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Clock
import kotlinx.coroutines.flow.first

/**
 * Tarea diaria (sección 17.1: también se recalcula al abrir la aplicación) que revisa los
 * vencimientos de todos los vehículos activos y notifica los que entran en "Próximo" o
 * "Pendiente" (secciones 16.3, 16.4 y 16.5).
 */
@HiltWorker
class MaintenanceAlertWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val vehicles: VehicleRepository,
    private val planStatus: PlanStatusRepository,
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
            val statuses = planStatus.observeStatuses(vehicle.id).first()
            for (item in statuses) {
                handle(vehicle, item, now, userSettings.pendingRepeatDays)
            }
        }
        return Result.success()
    }

    private suspend fun handle(vehicle: Vehicle, item: PlanItemStatus, now: java.time.Instant, pendingRepeatDays: Int) {
        val existingEntity = alertStateDao.get(item.planItemId)
        val existing = existingEntity?.let { AlertState(it.lastNotifiedStatus, it.lastNotifiedAt, it.snoozedUntil) }

        when (val action = AlertDecider.decide(item.due.status, existing, now, pendingRepeatDays)) {
            is AlertAction.Notify -> {
                notify(vehicle, item)
                alertStateDao.upsert(
                    AlertStateEntity(item.planItemId, action.newState.status, action.newState.lastNotifiedAt, action.newState.snoozedUntil),
                )
            }
            AlertAction.Clear -> alertStateDao.delete(item.planItemId)
            AlertAction.NoOp -> Unit
        }
    }

    private fun notify(vehicle: Vehicle, item: PlanItemStatus) {
        val detail = AlertText.dueSummary(applicationContext, item.due)
        val title = if (item.due.status == DueStatus.OVERDUE) {
            applicationContext.getString(R.string.notification_overdue_title)
        } else {
            applicationContext.getString(R.string.notification_upcoming_title, item.activityName)
        }
        val message = applicationContext.getString(R.string.notification_maintenance_message, item.activityName, vehicle.displayName, detail)
        notificationHelper.notifyMaintenance(item.planItemId.hashCode(), title, message, vehicle.id)
    }
}
