// GENERADO por tools/generate_sync.py — NO EDITAR A MANO. Ver el script para regenerarlo.

package com.egrados.carlog.data.sync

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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// Conversión entre las entidades de Room y las filas JSON de Supabase (nombres de columna en snake_case).
// Al enviar no se incluye updated_at (lo fija el servidor). Al recibir, la fila queda SYNCED.

internal fun UserSettingsEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("workspace_name", workspaceName)
    put("alert_km_type", alertKmType.name)
    put("alert_km_value", alertKmValue)
    put("alert_days_before", alertDaysBefore)
    put("pending_repeat_days", pendingRepeatDays)
    put("km_reminder_every_days", kmReminderEveryDays)
    put("km_reminder_hour", kmReminderHour)
    put("notifications_enabled", notificationsEnabled)
}

internal fun JsonObject.toUserSettingsEntity(existing: UserSettingsEntity?): UserSettingsEntity = UserSettingsEntity(
    id = string("id"),
    userId = string("user_id"),
    workspaceName = string("workspace_name"),
    alertKmType = enumValue("alert_km_type"),
    alertKmValue = int("alert_km_value"),
    alertDaysBefore = int("alert_days_before"),
    pendingRepeatDays = int("pending_repeat_days"),
    kmReminderEveryDays = int("km_reminder_every_days"),
    kmReminderHour = int("km_reminder_hour"),
    notificationsEnabled = bool("notifications_enabled"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun VehicleEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("plate", plate)
    put("brand", brand)
    put("model", model)
    put("year", year)
    put("fuel_type", fuelType.name)
    put("status", status.name)
    put("sold_at", soldAt?.toString())
    put("notes", notes)
    put("photo_storage_path", photoStoragePath)
}

internal fun JsonObject.toVehicleEntity(existing: VehicleEntity?): VehicleEntity = VehicleEntity(
    id = string("id"),
    userId = string("user_id"),
    plate = string("plate"),
    brand = string("brand"),
    model = string("model"),
    year = intOrNull("year"),
    fuelType = enumValue("fuel_type"),
    status = enumValue("status"),
    soldAt = dateOrNull("sold_at"),
    notes = stringOrNull("notes"),
    photoLocalPath = existing?.photoLocalPath,
    photoStoragePath = stringOrNull("photo_storage_path"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun ActivityEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("name", name)
    put("description", description)
    put("is_active", isActive)
    put("default_interval_km", defaultIntervalKm)
    put("default_interval_time", defaultIntervalTime)
    put("default_interval_unit", defaultIntervalUnit?.name)
    put("default_rule", defaultRule?.name)
}

internal fun JsonObject.toActivityEntity(existing: ActivityEntity?): ActivityEntity = ActivityEntity(
    id = string("id"),
    userId = string("user_id"),
    name = string("name"),
    description = stringOrNull("description"),
    isActive = bool("is_active"),
    defaultIntervalKm = intOrNull("default_interval_km"),
    defaultIntervalTime = intOrNull("default_interval_time"),
    defaultIntervalUnit = enumValueOrNull("default_interval_unit"),
    defaultRule = enumValueOrNull("default_rule"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun ServiceEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("name", name)
    put("description", description)
    put("type", type.name)
    put("is_active", isActive)
}

internal fun JsonObject.toServiceEntity(existing: ServiceEntity?): ServiceEntity = ServiceEntity(
    id = string("id"),
    userId = string("user_id"),
    name = string("name"),
    description = stringOrNull("description"),
    type = enumValue("type"),
    isActive = bool("is_active"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun PartEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("name", name)
    put("code", code)
    put("brand", brand)
    put("description", description)
    put("is_active", isActive)
}

internal fun JsonObject.toPartEntity(existing: PartEntity?): PartEntity = PartEntity(
    id = string("id"),
    userId = string("user_id"),
    name = string("name"),
    code = stringOrNull("code"),
    brand = stringOrNull("brand"),
    description = stringOrNull("description"),
    isActive = bool("is_active"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun DocumentTypeEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("name", name)
    put("has_expiry", hasExpiry)
    put("alert_days", alertDays)
    put("is_active", isActive)
}

internal fun JsonObject.toDocumentTypeEntity(existing: DocumentTypeEntity?): DocumentTypeEntity = DocumentTypeEntity(
    id = string("id"),
    userId = string("user_id"),
    name = string("name"),
    hasExpiry = bool("has_expiry"),
    alertDays = string("alert_days"),
    isActive = bool("is_active"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun ServiceActivityEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("service_id", serviceId)
    put("activity_id", activityId)
    put("sort_order", sortOrder)
}

internal fun JsonObject.toServiceActivityEntity(existing: ServiceActivityEntity?): ServiceActivityEntity = ServiceActivityEntity(
    id = string("id"),
    userId = string("user_id"),
    serviceId = string("service_id"),
    activityId = string("activity_id"),
    sortOrder = int("sort_order"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun VehiclePlanItemEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("vehicle_id", vehicleId)
    put("activity_id", activityId)
    put("interval_km", intervalKm)
    put("interval_time", intervalTime)
    put("interval_unit", intervalUnit?.name)
    put("rule", rule?.name)
    put("alert_km_type", alertKmType?.name)
    put("alert_km_value", alertKmValue)
    put("alert_days_before", alertDaysBefore)
    put("is_active", isActive)
    put("baseline_km", baselineKm)
    put("baseline_date", baselineDate?.toString())
}

internal fun JsonObject.toVehiclePlanItemEntity(existing: VehiclePlanItemEntity?): VehiclePlanItemEntity = VehiclePlanItemEntity(
    id = string("id"),
    userId = string("user_id"),
    vehicleId = string("vehicle_id"),
    activityId = string("activity_id"),
    intervalKm = intOrNull("interval_km"),
    intervalTime = intOrNull("interval_time"),
    intervalUnit = enumValueOrNull("interval_unit"),
    rule = enumValueOrNull("rule"),
    alertKmType = enumValueOrNull("alert_km_type"),
    alertKmValue = intOrNull("alert_km_value"),
    alertDaysBefore = intOrNull("alert_days_before"),
    isActive = bool("is_active"),
    baselineKm = intOrNull("baseline_km"),
    baselineDate = dateOrNull("baseline_date"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun MaintenanceEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("vehicle_id", vehicleId)
    put("type", type.name)
    put("service_id", serviceId)
    put("date", date.toString())
    put("km", km)
    put("description", description)
    put("reason", reason)
    put("work_done", workDone)
    put("place_name", placeName)
    put("district", district)
    put("labor_cost_cents", laborCostCents)
    put("parts_cost_cents", partsCostCents)
    put("other_cost_cents", otherCostCents)
}

internal fun JsonObject.toMaintenanceEntity(existing: MaintenanceEntity?): MaintenanceEntity = MaintenanceEntity(
    id = string("id"),
    userId = string("user_id"),
    vehicleId = string("vehicle_id"),
    type = enumValue("type"),
    serviceId = stringOrNull("service_id"),
    date = date("date"),
    km = int("km"),
    description = stringOrNull("description"),
    reason = stringOrNull("reason"),
    workDone = stringOrNull("work_done"),
    placeName = stringOrNull("place_name"),
    district = stringOrNull("district"),
    laborCostCents = long("labor_cost_cents"),
    partsCostCents = long("parts_cost_cents"),
    otherCostCents = long("other_cost_cents"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun MileageReadingEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("vehicle_id", vehicleId)
    put("km", km)
    put("reading_date", readingDate.toString())
    put("recorded_at", recordedAt.toString())
    put("source", source.name)
    put("maintenance_id", maintenanceId)
}

internal fun JsonObject.toMileageReadingEntity(existing: MileageReadingEntity?): MileageReadingEntity = MileageReadingEntity(
    id = string("id"),
    userId = string("user_id"),
    vehicleId = string("vehicle_id"),
    km = int("km"),
    readingDate = date("reading_date"),
    recordedAt = instant("recorded_at"),
    source = enumValue("source"),
    maintenanceId = stringOrNull("maintenance_id"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun MaintenanceActivityEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("maintenance_id", maintenanceId)
    put("activity_id", activityId)
}

internal fun JsonObject.toMaintenanceActivityEntity(existing: MaintenanceActivityEntity?): MaintenanceActivityEntity = MaintenanceActivityEntity(
    id = string("id"),
    userId = string("user_id"),
    maintenanceId = string("maintenance_id"),
    activityId = string("activity_id"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun MaintenancePartEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("maintenance_id", maintenanceId)
    put("part_id", partId)
    put("quantity", quantity)
    put("unit_price_cents", unitPriceCents)
    put("brand_used", brandUsed)
    put("notes", notes)
}

internal fun JsonObject.toMaintenancePartEntity(existing: MaintenancePartEntity?): MaintenancePartEntity = MaintenancePartEntity(
    id = string("id"),
    userId = string("user_id"),
    maintenanceId = string("maintenance_id"),
    partId = string("part_id"),
    quantity = doubleOrNull("quantity"),
    unitPriceCents = longOrNull("unit_price_cents"),
    brandUsed = stringOrNull("brand_used"),
    notes = stringOrNull("notes"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun MaintenanceFileEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("maintenance_id", maintenanceId)
    put("kind", kind.name)
    put("mime_type", mimeType)
    put("size_bytes", sizeBytes)
    put("storage_path", storagePath)
}

internal fun JsonObject.toMaintenanceFileEntity(existing: MaintenanceFileEntity?): MaintenanceFileEntity = MaintenanceFileEntity(
    id = string("id"),
    userId = string("user_id"),
    maintenanceId = string("maintenance_id"),
    kind = enumValue("kind"),
    mimeType = string("mime_type"),
    sizeBytes = long("size_bytes"),
    localPath = existing?.localPath,
    storagePath = stringOrNull("storage_path"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun VehicleDocumentEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("vehicle_id", vehicleId)
    put("document_type_id", documentTypeId)
    put("number", number)
    put("issue_date", issueDate?.toString())
    put("expiry_date", expiryDate?.toString())
    put("notes", notes)
    put("replaced_by_id", replacedById)
}

internal fun JsonObject.toVehicleDocumentEntity(existing: VehicleDocumentEntity?): VehicleDocumentEntity = VehicleDocumentEntity(
    id = string("id"),
    userId = string("user_id"),
    vehicleId = string("vehicle_id"),
    documentTypeId = string("document_type_id"),
    number = stringOrNull("number"),
    issueDate = dateOrNull("issue_date"),
    expiryDate = dateOrNull("expiry_date"),
    notes = stringOrNull("notes"),
    replacedById = stringOrNull("replaced_by_id"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)

internal fun VehicleDocumentFileEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("user_id", userId)
    put("created_at", createdAt.toString())
    put("deleted_at", deletedAt?.toString())
    put("document_id", documentId)
    put("kind", kind.name)
    put("mime_type", mimeType)
    put("size_bytes", sizeBytes)
    put("storage_path", storagePath)
    put("qr_content", qrContent)
}

internal fun JsonObject.toVehicleDocumentFileEntity(existing: VehicleDocumentFileEntity?): VehicleDocumentFileEntity = VehicleDocumentFileEntity(
    id = string("id"),
    userId = string("user_id"),
    documentId = string("document_id"),
    kind = enumValue("kind"),
    mimeType = string("mime_type"),
    sizeBytes = long("size_bytes"),
    localPath = existing?.localPath,
    storagePath = stringOrNull("storage_path"),
    qrContent = stringOrNull("qr_content"),
    createdAt = instant("created_at"),
    updatedAt = instant("updated_at"),
    deletedAt = instantOrNull("deleted_at"),
    syncState = SyncState.SYNCED,
)
