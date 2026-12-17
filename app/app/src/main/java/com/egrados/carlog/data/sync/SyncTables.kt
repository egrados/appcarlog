// GENERADO por tools/generate_sync.py — NO EDITAR A MANO. Ver el script para regenerarlo.

package com.egrados.carlog.data.sync

import com.egrados.carlog.data.local.CarLogDatabase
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
import kotlinx.serialization.json.JsonObject

/** Tablas sincronizables, en el orden de envío y descarga: primero los padres, luego los dependientes. */
internal fun CarLogDatabase.syncTables(): List<SyncTable> = listOf(
    EntitySyncTable("user_settings", userSettingsSyncDao(), UserSettingsEntity::toJson, JsonObject::toUserSettingsEntity),
    EntitySyncTable("vehicles", vehicleSyncDao(), VehicleEntity::toJson, JsonObject::toVehicleEntity),
    EntitySyncTable("activities", activitySyncDao(), ActivityEntity::toJson, JsonObject::toActivityEntity),
    EntitySyncTable("services", serviceSyncDao(), ServiceEntity::toJson, JsonObject::toServiceEntity),
    EntitySyncTable("parts", partSyncDao(), PartEntity::toJson, JsonObject::toPartEntity),
    EntitySyncTable("document_types", documentTypeSyncDao(), DocumentTypeEntity::toJson, JsonObject::toDocumentTypeEntity),
    EntitySyncTable("service_activities", serviceActivitySyncDao(), ServiceActivityEntity::toJson, JsonObject::toServiceActivityEntity),
    EntitySyncTable("vehicle_plan_items", vehiclePlanItemSyncDao(), VehiclePlanItemEntity::toJson, JsonObject::toVehiclePlanItemEntity),
    EntitySyncTable("maintenances", maintenanceSyncDao(), MaintenanceEntity::toJson, JsonObject::toMaintenanceEntity),
    EntitySyncTable("vehicle_mileage", mileageReadingSyncDao(), MileageReadingEntity::toJson, JsonObject::toMileageReadingEntity),
    EntitySyncTable("maintenance_activities", maintenanceActivitySyncDao(), MaintenanceActivityEntity::toJson, JsonObject::toMaintenanceActivityEntity),
    EntitySyncTable("maintenance_parts", maintenancePartSyncDao(), MaintenancePartEntity::toJson, JsonObject::toMaintenancePartEntity),
    EntitySyncTable("maintenance_files", maintenanceFileSyncDao(), MaintenanceFileEntity::toJson, JsonObject::toMaintenanceFileEntity),
    EntitySyncTable("vehicle_documents", vehicleDocumentSyncDao(), VehicleDocumentEntity::toJson, JsonObject::toVehicleDocumentEntity),
    EntitySyncTable("vehicle_document_files", vehicleDocumentFileSyncDao(), VehicleDocumentFileEntity::toJson, JsonObject::toVehicleDocumentFileEntity),
)
