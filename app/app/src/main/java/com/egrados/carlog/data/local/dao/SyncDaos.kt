// GENERADO por tools/generate_sync.py — NO EDITAR A MANO. Ver el script para regenerarlo.

package com.egrados.carlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.UserSettingsEntity
import com.egrados.carlog.data.local.entity.VehicleEntity
import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.ServiceEntity
import com.egrados.carlog.data.local.entity.PartEntity
import com.egrados.carlog.data.local.entity.DocumentTypeEntity
import com.egrados.carlog.data.local.entity.ServiceActivityEntity
import com.egrados.carlog.data.local.entity.VehiclePlanItemEntity
import com.egrados.carlog.data.local.entity.MaintenanceEntity
import com.egrados.carlog.data.local.entity.MileageReadingEntity
import com.egrados.carlog.data.local.entity.MaintenanceActivityEntity
import com.egrados.carlog.data.local.entity.MaintenancePartEntity
import com.egrados.carlog.data.local.entity.MaintenanceFileEntity
import com.egrados.carlog.data.local.entity.VehicleDocumentEntity
import com.egrados.carlog.data.local.entity.VehicleDocumentFileEntity
import java.time.Instant
import kotlinx.coroutines.flow.Flow

@Dao
abstract class UserSettingsSyncDao : SyncDao<UserSettingsEntity> {

    @Query("SELECT * FROM user_settings WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<UserSettingsEntity>

    @Query("UPDATE user_settings SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE user_settings SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE user_settings SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE user_settings SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE user_settings SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM user_settings WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM user_settings WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<UserSettingsEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<UserSettingsEntity>)

    @Query("SELECT COUNT(*) FROM user_settings WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<UserSettingsEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class VehicleSyncDao : SyncDao<VehicleEntity> {

    @Query("SELECT * FROM vehicles WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<VehicleEntity>

    @Query("UPDATE vehicles SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE vehicles SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE vehicles SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE vehicles SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE vehicles SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM vehicles WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM vehicles WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<VehicleEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<VehicleEntity>)

    @Query("SELECT COUNT(*) FROM vehicles WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<VehicleEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class ActivitySyncDao : SyncDao<ActivityEntity> {

    @Query("SELECT * FROM activities WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<ActivityEntity>

    @Query("UPDATE activities SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE activities SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE activities SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE activities SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE activities SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM activities WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM activities WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<ActivityEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<ActivityEntity>)

    @Query("SELECT COUNT(*) FROM activities WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<ActivityEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class ServiceSyncDao : SyncDao<ServiceEntity> {

    @Query("SELECT * FROM services WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<ServiceEntity>

    @Query("UPDATE services SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE services SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE services SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE services SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE services SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM services WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM services WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<ServiceEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<ServiceEntity>)

    @Query("SELECT COUNT(*) FROM services WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<ServiceEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class PartSyncDao : SyncDao<PartEntity> {

    @Query("SELECT * FROM parts WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<PartEntity>

    @Query("UPDATE parts SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE parts SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE parts SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE parts SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE parts SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM parts WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM parts WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<PartEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<PartEntity>)

    @Query("SELECT COUNT(*) FROM parts WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<PartEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class DocumentTypeSyncDao : SyncDao<DocumentTypeEntity> {

    @Query("SELECT * FROM document_types WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<DocumentTypeEntity>

    @Query("UPDATE document_types SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE document_types SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE document_types SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE document_types SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE document_types SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM document_types WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM document_types WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<DocumentTypeEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<DocumentTypeEntity>)

    @Query("SELECT COUNT(*) FROM document_types WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<DocumentTypeEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class ServiceActivitySyncDao : SyncDao<ServiceActivityEntity> {

    @Query("SELECT * FROM service_activities WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<ServiceActivityEntity>

    @Query("UPDATE service_activities SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE service_activities SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE service_activities SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE service_activities SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE service_activities SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM service_activities WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM service_activities WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<ServiceActivityEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<ServiceActivityEntity>)

    @Query("SELECT COUNT(*) FROM service_activities WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<ServiceActivityEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class VehiclePlanItemSyncDao : SyncDao<VehiclePlanItemEntity> {

    @Query("SELECT * FROM vehicle_plan_items WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<VehiclePlanItemEntity>

    @Query("UPDATE vehicle_plan_items SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE vehicle_plan_items SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE vehicle_plan_items SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE vehicle_plan_items SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE vehicle_plan_items SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM vehicle_plan_items WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM vehicle_plan_items WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<VehiclePlanItemEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<VehiclePlanItemEntity>)

    @Query("SELECT COUNT(*) FROM vehicle_plan_items WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<VehiclePlanItemEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class MaintenanceSyncDao : SyncDao<MaintenanceEntity> {

    @Query("SELECT * FROM maintenances WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<MaintenanceEntity>

    @Query("UPDATE maintenances SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE maintenances SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE maintenances SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE maintenances SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE maintenances SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM maintenances WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM maintenances WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<MaintenanceEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<MaintenanceEntity>)

    @Query("SELECT COUNT(*) FROM maintenances WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<MaintenanceEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class MileageReadingSyncDao : SyncDao<MileageReadingEntity> {

    @Query("SELECT * FROM vehicle_mileage WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<MileageReadingEntity>

    @Query("UPDATE vehicle_mileage SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE vehicle_mileage SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE vehicle_mileage SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE vehicle_mileage SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE vehicle_mileage SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM vehicle_mileage WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM vehicle_mileage WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<MileageReadingEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<MileageReadingEntity>)

    @Query("SELECT COUNT(*) FROM vehicle_mileage WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<MileageReadingEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class MaintenanceActivitySyncDao : SyncDao<MaintenanceActivityEntity> {

    @Query("SELECT * FROM maintenance_activities WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<MaintenanceActivityEntity>

    @Query("UPDATE maintenance_activities SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE maintenance_activities SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE maintenance_activities SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE maintenance_activities SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE maintenance_activities SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM maintenance_activities WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM maintenance_activities WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<MaintenanceActivityEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<MaintenanceActivityEntity>)

    @Query("SELECT COUNT(*) FROM maintenance_activities WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<MaintenanceActivityEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class MaintenancePartSyncDao : SyncDao<MaintenancePartEntity> {

    @Query("SELECT * FROM maintenance_parts WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<MaintenancePartEntity>

    @Query("UPDATE maintenance_parts SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE maintenance_parts SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE maintenance_parts SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE maintenance_parts SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE maintenance_parts SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM maintenance_parts WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM maintenance_parts WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<MaintenancePartEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<MaintenancePartEntity>)

    @Query("SELECT COUNT(*) FROM maintenance_parts WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<MaintenancePartEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class MaintenanceFileSyncDao : SyncDao<MaintenanceFileEntity> {

    @Query("SELECT * FROM maintenance_files WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<MaintenanceFileEntity>

    @Query("UPDATE maintenance_files SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE maintenance_files SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE maintenance_files SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE maintenance_files SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE maintenance_files SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM maintenance_files WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM maintenance_files WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<MaintenanceFileEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<MaintenanceFileEntity>)

    @Query("SELECT COUNT(*) FROM maintenance_files WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<MaintenanceFileEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class VehicleDocumentSyncDao : SyncDao<VehicleDocumentEntity> {

    @Query("SELECT * FROM vehicle_documents WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<VehicleDocumentEntity>

    @Query("UPDATE vehicle_documents SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE vehicle_documents SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE vehicle_documents SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE vehicle_documents SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE vehicle_documents SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM vehicle_documents WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM vehicle_documents WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<VehicleDocumentEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<VehicleDocumentEntity>)

    @Query("SELECT COUNT(*) FROM vehicle_documents WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<VehicleDocumentEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}

@Dao
abstract class VehicleDocumentFileSyncDao : SyncDao<VehicleDocumentFileEntity> {

    @Query("SELECT * FROM vehicle_document_files WHERE syncState IN ('PENDING', 'ERROR') AND id > :afterId ORDER BY id LIMIT :limit")
    abstract override suspend fun pending(afterId: String, limit: Int): List<VehicleDocumentFileEntity>

    @Query("UPDATE vehicle_document_files SET syncState = 'SYNCING' WHERE id IN (:ids) AND syncState IN ('PENDING', 'ERROR')")
    abstract override suspend fun markSyncing(ids: List<String>): Int

    @Query("UPDATE vehicle_document_files SET syncState = 'SYNCED', updatedAt = :serverUpdatedAt WHERE id = :id AND updatedAt = :localUpdatedAt AND syncState = 'SYNCING'")
    abstract override suspend fun markSynced(id: String, localUpdatedAt: Instant, serverUpdatedAt: Instant): Int

    @Query("UPDATE vehicle_document_files SET syncState = 'PENDING' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToPending(ids: List<String>): Int

    @Query("UPDATE vehicle_document_files SET syncState = 'ERROR' WHERE id IN (:ids) AND syncState = 'SYNCING'")
    abstract override suspend fun releaseToError(ids: List<String>): Int

    @Query("UPDATE vehicle_document_files SET syncState = 'PENDING' WHERE syncState = 'SYNCING'")
    abstract override suspend fun resetStuckSyncing(): Int

    @Query("SELECT id, syncState FROM vehicle_document_files WHERE id IN (:ids)")
    abstract override suspend fun syncStates(ids: List<String>): List<SyncStateRow>

    @Query("SELECT * FROM vehicle_document_files WHERE id IN (:ids)")
    abstract override suspend fun findByIds(ids: List<String>): List<VehicleDocumentFileEntity>

    @Upsert
    abstract override suspend fun upsertAll(items: List<VehicleDocumentFileEntity>)

    @Query("SELECT COUNT(*) FROM vehicle_document_files WHERE syncState != 'SYNCED'")
    abstract override fun observeUnsyncedCount(): Flow<Int>

    /** Toma los registros pendientes y los marca como SYNCING en una sola transacción. */
    @Transaction
    open override suspend fun claimPending(afterId: String, limit: Int): List<VehicleDocumentFileEntity> {
        val rows = pending(afterId, limit)
        if (rows.isNotEmpty()) markSyncing(rows.map { it.id })
        return rows
    }
}
