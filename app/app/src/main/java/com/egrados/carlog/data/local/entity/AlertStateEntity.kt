package com.egrados.carlog.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.egrados.carlog.domain.model.DueStatus
import java.time.Instant

/**
 * Último aviso enviado por un elemento del plan (sección 16.5): evita duplicados y controla la
 * repetición de "Pendiente" y la postergación. Es puramente local, no se sincroniza (las
 * notificaciones son por dispositivo, no tiene sentido compartir este estado entre dispositivos).
 */
@Entity(tableName = "alert_state")
data class AlertStateEntity(
    @PrimaryKey val planItemId: String,
    /** El estado (OVERDUE o UPCOMING) por el que se avisó la última vez. */
    val lastNotifiedStatus: DueStatus,
    val lastNotifiedAt: Instant,
    /** Si el usuario pospuso el aviso, no se vuelve a avisar antes de esta fecha. */
    val snoozedUntil: Instant?,
)
