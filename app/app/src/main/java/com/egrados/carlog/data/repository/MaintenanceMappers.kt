package com.egrados.carlog.data.repository

import com.egrados.carlog.data.local.dao.GlobalMaintenanceRow
import com.egrados.carlog.data.local.dao.MaintenanceDetailRow
import com.egrados.carlog.data.local.dao.MaintenanceRow
import com.egrados.carlog.data.local.dao.PartUsageRow
import com.egrados.carlog.data.local.entity.PartEntity
import com.egrados.carlog.data.local.entity.ServiceEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.domain.model.CostBreakdown
import com.egrados.carlog.domain.model.GlobalMaintenanceRecord
import com.egrados.carlog.domain.model.MaintenanceDetail
import com.egrados.carlog.domain.model.MaintenanceRecord
import com.egrados.carlog.domain.model.Part
import com.egrados.carlog.domain.model.PartCatalogItem
import com.egrados.carlog.domain.model.PartUsage
import com.egrados.carlog.domain.model.Service
import com.egrados.carlog.domain.model.ServiceCatalogItem

internal fun ServiceEntity.toDomain() = Service(id = id, name = name, description = description, type = type)

/** Con el detalle completo (activo e inactivo, plantilla), para administrar el catálogo (sección 21). */
internal fun ServiceEntity.toDomain(activityIds: List<String>) = ServiceCatalogItem(
    id = id, name = name, description = description, type = type, isActive = isActive, activityIds = activityIds,
)

internal fun PartEntity.toDomain() = Part(id = id, name = name, code = code, brand = brand)

/** Con el detalle completo (activo e inactivo), para administrar el catálogo (sección 21). */
internal fun PartEntity.toCatalogDomain() = PartCatalogItem(
    id = id, name = name, code = code, brand = brand, description = description, isActive = isActive,
)

internal fun MaintenanceRow.toDomain() = MaintenanceRecord(
    id = id,
    vehicleId = vehicleId,
    type = type,
    serviceName = serviceName,
    reason = reason,
    date = date,
    km = km,
    cost = CostBreakdown(laborCostCents, partsCostCents, otherCostCents),
    placeName = placeName,
    isSynced = syncState == SyncState.SYNCED,
)

internal fun GlobalMaintenanceRow.toDomain() = GlobalMaintenanceRecord(
    id = id,
    vehicleId = vehicleId,
    vehicleName = vehicleName,
    type = type,
    serviceName = serviceName,
    reason = reason,
    date = date,
    km = km,
    cost = CostBreakdown(laborCostCents, partsCostCents, otherCostCents),
    placeName = placeName,
    isSynced = syncState == SyncState.SYNCED,
)

internal fun PartUsageRow.toDomain() = PartUsage(
    name = name,
    quantity = quantity,
    unitPriceCents = unitPriceCents,
    brandUsed = brandUsed,
    notes = notes,
)

internal fun MaintenanceDetailRow.toDomain(activityNames: List<String>, parts: List<PartUsage>) = MaintenanceDetail(
    id = id,
    vehicleId = vehicleId,
    type = type,
    serviceName = serviceName,
    date = date,
    km = km,
    description = description,
    reason = reason,
    workDone = workDone,
    placeName = placeName,
    district = district,
    cost = CostBreakdown(laborCostCents, partsCostCents, otherCostCents),
    activityNames = activityNames,
    parts = parts,
    isSynced = syncState == SyncState.SYNCED,
)
