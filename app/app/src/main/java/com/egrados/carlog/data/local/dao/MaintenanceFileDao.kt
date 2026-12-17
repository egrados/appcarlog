package com.egrados.carlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.egrados.carlog.data.local.entity.MaintenanceFileEntity
import kotlinx.coroutines.flow.Flow

/** Archivos (fotos/boletas) adjuntos a un mantenimiento (sección 9), hasta un máximo administrado por el repositorio. */
@Dao
interface MaintenanceFileDao {

    @Query("SELECT * FROM maintenance_files WHERE maintenanceId = :maintenanceId AND deletedAt IS NULL ORDER BY createdAt")
    fun observeByMaintenance(maintenanceId: String): Flow<List<MaintenanceFileEntity>>

    /** Para poder limpiar los archivos (locales y de Storage) al eliminar el mantenimiento. */
    @Query("SELECT * FROM maintenance_files WHERE maintenanceId = :maintenanceId AND deletedAt IS NULL")
    suspend fun getByMaintenance(maintenanceId: String): List<MaintenanceFileEntity>

    @Query("SELECT COUNT(*) FROM maintenance_files WHERE maintenanceId = :maintenanceId AND deletedAt IS NULL")
    suspend fun countByMaintenance(maintenanceId: String): Int

    @Query("SELECT * FROM maintenance_files WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): MaintenanceFileEntity?

    @Upsert
    suspend fun upsert(file: MaintenanceFileEntity)
}
