package com.egrados.carlog.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.egrados.carlog.domain.model.AlertConfig
import com.egrados.carlog.domain.model.KmAlert
import com.egrados.carlog.domain.model.KmAlertType
import java.time.Instant

/** Configuración del usuario (secciones 16, 17 y 19). Hay una sola fila por usuario. */
@Entity(tableName = "user_settings")
data class UserSettingsEntity(
    /** Igual al `userId`. */
    @PrimaryKey override val id: String,
    override val userId: String,
    /** Nombre del espacio, por ejemplo "Mantenimientos de Erick". */
    val workspaceName: String,
    val alertKmType: KmAlertType,
    /** Kilómetros restantes o porcentaje, según [alertKmType]. */
    val alertKmValue: Int,
    val alertDaysBefore: Int,
    /** Cada cuántos días se repite el aviso de mantenimiento pendiente; 0 = no repetir. */
    val pendingRepeatDays: Int,
    /** Cada cuántos días se recuerda actualizar el kilometraje; 0 = desactivado. */
    val kmReminderEveryDays: Int,
    val kmReminderHour: Int,
    val notificationsEnabled: Boolean,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable {

    /** Configuración de alerta por defecto para los elementos del plan que no definen la suya. */
    fun toAlertConfig() = AlertConfig(
        km = when (alertKmType) {
            KmAlertType.REMAINING -> KmAlert.Remaining(alertKmValue)
            KmAlertType.PERCENT -> KmAlert.Percent(alertKmValue)
        },
        daysBefore = alertDaysBefore,
    )
}
