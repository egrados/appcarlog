package com.egrados.carlog.data.local.entity

import java.time.Instant

/** Estado de sincronización de un registro (sección 25.2). */
enum class SyncState { SYNCED, PENDING, SYNCING, ERROR }

/**
 * Columnas comunes de todas las tablas sincronizables (sección 22).
 *
 * - `id`: UUID generado en el dispositivo.
 * - `userId`: propietario del registro.
 * - `updatedAt`: última modificación; al sincronizar se reemplaza por el valor del servidor.
 * - `deletedAt`: borrado lógico; los registros borrados se sincronizan como una modificación más.
 * - `syncState`: solo existe en Room, no en Supabase.
 *
 * Las tablas no declaran claves foráneas a propósito: al descargar cambios de Supabase un
 * registro hijo puede llegar antes que su padre. La integridad la garantiza la aplicación.
 */
interface Syncable {
    val id: String
    val userId: String
    val createdAt: Instant
    val updatedAt: Instant
    val deletedAt: Instant?
    val syncState: SyncState
}
