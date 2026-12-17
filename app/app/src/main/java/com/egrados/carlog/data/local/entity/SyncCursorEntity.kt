package com.egrados.carlog.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Hasta dónde se descargaron los cambios de cada tabla (solo local, no se sincroniza).
 * El cursor es el par (updated_at, id) de la última fila recibida; se guarda como texto tal
 * como lo entrega el servidor para no perder precisión.
 */
@Entity(tableName = "sync_cursors")
data class SyncCursorEntity(
    @PrimaryKey val tableName: String,
    val updatedAt: String,
    val rowId: String,
)
