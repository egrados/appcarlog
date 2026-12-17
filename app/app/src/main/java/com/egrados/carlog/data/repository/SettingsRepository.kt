package com.egrados.carlog.data.repository

import com.egrados.carlog.data.local.dao.SettingsDao
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.UserSettingsEntity
import com.egrados.carlog.data.sync.SyncTrigger
import com.egrados.carlog.domain.model.UserSettings
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Configuración del usuario (secciones 16, 17 y 19): alertas, recordatorios y notificaciones. */
interface SettingsRepository {
    /** null hasta que se descargue tras el primer inicio de sesión (sección 4). */
    fun observe(): Flow<UserSettings?>

    suspend fun update(settings: UserSettings)
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val settingsDao: SettingsDao,
    private val syncTrigger: SyncTrigger,
    private val clock: Clock,
) : SettingsRepository {

    override fun observe(): Flow<UserSettings?> = settingsDao.observe().map { it?.toDomain() }

    override suspend fun update(settings: UserSettings) {
        val existing = settingsDao.observe().first() ?: return // aún no se descargó la configuración inicial
        settingsDao.upsert(
            existing.copy(
                workspaceName = settings.workspaceName,
                alertKmType = settings.alertKmType,
                alertKmValue = settings.alertKmValue,
                alertDaysBefore = settings.alertDaysBefore,
                pendingRepeatDays = settings.pendingRepeatDays,
                kmReminderEveryDays = settings.kmReminderEveryDays,
                kmReminderHour = settings.kmReminderHour,
                notificationsEnabled = settings.notificationsEnabled,
                updatedAt = clock.instant(),
                syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
    }
}

private fun UserSettingsEntity.toDomain() = UserSettings(
    workspaceName = workspaceName,
    alertKmType = alertKmType,
    alertKmValue = alertKmValue,
    alertDaysBefore = alertDaysBefore,
    pendingRepeatDays = pendingRepeatDays,
    kmReminderEveryDays = kmReminderEveryDays,
    kmReminderHour = kmReminderHour,
    notificationsEnabled = notificationsEnabled,
)
