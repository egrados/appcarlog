package com.egrados.carlog.data.alerts

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.MileageRepository
import com.egrados.carlog.data.repository.SettingsRepository
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.VehicleStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.first

/**
 * Recordatorio periódico para actualizar el kilometraje (sección 17). Solo aplica a vehículos
 * activos; si todos ya se actualizaron dentro del período configurado, no se muestra nada.
 */
@HiltWorker
class MileageReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val vehicles: VehicleRepository,
    private val mileage: MileageRepository,
    private val settings: SettingsRepository,
    private val notificationHelper: NotificationHelper,
    private val clock: Clock,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        notificationHelper.ensureChannel()
        val userSettings = settings.observe().first() ?: return Result.success()
        if (!userSettings.notificationsEnabled || userSettings.kmReminderEveryDays <= 0) return Result.success()

        val activeVehicles = vehicles.observeVehicles(VehicleStatus.ACTIVE).first()
        if (activeVehicles.isEmpty()) return Result.success()

        val today = LocalDate.now(clock)
        val allUpToDate = activeVehicles.all { vehicle ->
            val lastReadingDate = mileage.observeReadings(vehicle.id).first().maxByOrNull { it.date }?.date
            lastReadingDate != null && ChronoUnit.DAYS.between(lastReadingDate, today) < userSettings.kmReminderEveryDays
        }
        if (allUpToDate) return Result.success()

        notificationHelper.notifyMileageReminder(
            applicationContext.getString(R.string.notification_km_reminder_title),
            applicationContext.getString(R.string.notification_km_reminder_message),
        )
        return Result.success()
    }
}
