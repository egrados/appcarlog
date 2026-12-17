package com.egrados.carlog.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.egrados.carlog.data.local.dao.ActivityDao
import com.egrados.carlog.data.local.dao.AlertStateDao
import com.egrados.carlog.data.local.dao.DocumentTypeDao
import com.egrados.carlog.data.local.dao.MaintenanceDao
import com.egrados.carlog.data.local.dao.MaintenanceFileDao
import com.egrados.carlog.data.local.dao.MileageDao
import com.egrados.carlog.data.local.dao.PartDao
import com.egrados.carlog.data.local.dao.ServiceDao
import com.egrados.carlog.data.local.dao.MaintenanceActivitySyncDao
import com.egrados.carlog.data.local.dao.MaintenanceFileSyncDao
import com.egrados.carlog.data.local.dao.MaintenancePartSyncDao
import com.egrados.carlog.data.local.dao.MaintenanceSyncDao
import com.egrados.carlog.data.local.dao.MileageReadingSyncDao
import com.egrados.carlog.data.local.dao.PartSyncDao
import com.egrados.carlog.data.local.dao.PlanDao
import com.egrados.carlog.data.local.dao.ServiceActivitySyncDao
import com.egrados.carlog.data.local.dao.ServiceSyncDao
import com.egrados.carlog.data.local.dao.SyncCursorDao
import com.egrados.carlog.data.local.dao.UserSettingsSyncDao
import com.egrados.carlog.data.local.dao.VehicleDocumentFileSyncDao
import com.egrados.carlog.data.local.dao.VehicleDocumentSyncDao
import com.egrados.carlog.data.local.dao.VehiclePlanItemSyncDao
import com.egrados.carlog.data.local.dao.VehicleSyncDao
import com.egrados.carlog.data.local.dao.ActivitySyncDao
import com.egrados.carlog.data.local.dao.DocumentTypeSyncDao
import com.egrados.carlog.data.local.dao.SettingsDao
import com.egrados.carlog.data.local.dao.VehicleDao
import com.egrados.carlog.data.local.dao.VehicleDocumentDao
import com.egrados.carlog.data.local.dao.VehicleDocumentFileDao
import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.AlertStateEntity
import com.egrados.carlog.data.local.entity.DocumentTypeEntity
import com.egrados.carlog.data.local.entity.MaintenanceActivityEntity
import com.egrados.carlog.data.local.entity.MaintenanceEntity
import com.egrados.carlog.data.local.entity.MaintenanceFileEntity
import com.egrados.carlog.data.local.entity.MaintenancePartEntity
import com.egrados.carlog.data.local.entity.MileageReadingEntity
import com.egrados.carlog.data.local.entity.PartEntity
import com.egrados.carlog.data.local.entity.ServiceActivityEntity
import com.egrados.carlog.data.local.entity.ServiceEntity
import com.egrados.carlog.data.local.entity.SyncCursorEntity
import com.egrados.carlog.data.local.entity.UserSettingsEntity
import com.egrados.carlog.data.local.entity.VehicleDocumentEntity
import com.egrados.carlog.data.local.entity.VehicleDocumentFileEntity
import com.egrados.carlog.data.local.entity.VehicleEntity
import com.egrados.carlog.data.local.entity.VehiclePlanItemEntity

/**
 * Base de datos local: fuente de verdad de la aplicación (sección 25). La interfaz lee y
 * escribe solo aquí; la sincronización con Supabase es un proceso aparte.
 */
@Database(
    entities = [
        VehicleEntity::class,
        MileageReadingEntity::class,
        VehiclePlanItemEntity::class,
        ActivityEntity::class,
        ServiceEntity::class,
        ServiceActivityEntity::class,
        PartEntity::class,
        DocumentTypeEntity::class,
        MaintenanceEntity::class,
        MaintenanceActivityEntity::class,
        MaintenancePartEntity::class,
        MaintenanceFileEntity::class,
        VehicleDocumentEntity::class,
        VehicleDocumentFileEntity::class,
        UserSettingsEntity::class,
        SyncCursorEntity::class,
        AlertStateEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class CarLogDatabase : RoomDatabase() {
    abstract fun vehicleDao(): VehicleDao
    abstract fun mileageDao(): MileageDao
    abstract fun planDao(): PlanDao
    abstract fun maintenanceDao(): MaintenanceDao
    abstract fun maintenanceFileDao(): MaintenanceFileDao
    abstract fun activityDao(): ActivityDao
    abstract fun serviceDao(): ServiceDao
    abstract fun partDao(): PartDao
    abstract fun settingsDao(): SettingsDao
    abstract fun alertStateDao(): AlertStateDao
    abstract fun documentTypeDao(): DocumentTypeDao
    abstract fun vehicleDocumentDao(): VehicleDocumentDao
    abstract fun vehicleDocumentFileDao(): VehicleDocumentFileDao

    // Sincronización: una por tabla (generadas por tools/generate_sync.py) y el cursor de descarga.
    abstract fun syncCursorDao(): SyncCursorDao
    abstract fun userSettingsSyncDao(): UserSettingsSyncDao
    abstract fun vehicleSyncDao(): VehicleSyncDao
    abstract fun activitySyncDao(): ActivitySyncDao
    abstract fun serviceSyncDao(): ServiceSyncDao
    abstract fun partSyncDao(): PartSyncDao
    abstract fun documentTypeSyncDao(): DocumentTypeSyncDao
    abstract fun serviceActivitySyncDao(): ServiceActivitySyncDao
    abstract fun vehiclePlanItemSyncDao(): VehiclePlanItemSyncDao
    abstract fun maintenanceSyncDao(): MaintenanceSyncDao
    abstract fun mileageReadingSyncDao(): MileageReadingSyncDao
    abstract fun maintenanceActivitySyncDao(): MaintenanceActivitySyncDao
    abstract fun maintenancePartSyncDao(): MaintenancePartSyncDao
    abstract fun maintenanceFileSyncDao(): MaintenanceFileSyncDao
    abstract fun vehicleDocumentSyncDao(): VehicleDocumentSyncDao
    abstract fun vehicleDocumentFileSyncDao(): VehicleDocumentFileSyncDao

    companion object {
        const val NAME = "carlog.db"
    }
}
