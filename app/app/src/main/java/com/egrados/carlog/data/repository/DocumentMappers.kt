package com.egrados.carlog.data.repository

import com.egrados.carlog.data.local.dao.GlobalDocumentRow
import com.egrados.carlog.data.local.dao.VehicleDocumentRow
import com.egrados.carlog.data.local.entity.DocumentTypeEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.VehicleDocumentFileEntity
import com.egrados.carlog.domain.model.DocumentImage
import com.egrados.carlog.domain.model.DocumentType
import com.egrados.carlog.domain.model.DocumentTypeCatalogItem
import com.egrados.carlog.domain.model.GlobalDocumentRecord
import com.egrados.carlog.domain.model.VehicleDocument
import com.egrados.carlog.domain.usecase.DocumentDueCalculator
import java.time.LocalDate

internal fun DocumentTypeEntity.toDomain() = DocumentType(
    id = id,
    name = name,
    hasExpiry = hasExpiry,
    alertDays = parseAlertDays(alertDays),
)

/** Con el detalle completo (activo e inactivo), para administrar el catálogo (sección 21). */
internal fun DocumentTypeEntity.toCatalogDomain() = DocumentTypeCatalogItem(
    id = id, name = name, hasExpiry = hasExpiry, alertDays = alertDays, isActive = isActive,
)

internal fun VehicleDocumentRow.toDomain(today: LocalDate): VehicleDocument {
    val isHistorical = replacedById != null
    return VehicleDocument(
        id = id,
        vehicleId = vehicleId,
        documentTypeId = documentTypeId,
        documentTypeName = documentTypeName,
        hasExpiry = hasExpiry,
        number = number,
        issueDate = issueDate,
        expiryDate = expiryDate,
        notes = notes,
        isHistorical = isHistorical,
        due = DocumentDueCalculator.calculate(expiryDate, hasExpiry, isHistorical, parseAlertDays(alertDays), today),
        isSynced = syncState == SyncState.SYNCED,
    )
}

internal fun GlobalDocumentRow.toDomain(today: LocalDate): GlobalDocumentRecord {
    val isHistorical = replacedById != null
    return GlobalDocumentRecord(
        id = id,
        vehicleId = vehicleId,
        vehicleName = vehicleName,
        documentTypeId = documentTypeId,
        documentTypeName = documentTypeName,
        number = number,
        expiryDate = expiryDate,
        isHistorical = isHistorical,
        due = DocumentDueCalculator.calculate(expiryDate, hasExpiry, isHistorical, parseAlertDays(alertDays), today),
        isSynced = syncState == SyncState.SYNCED,
    )
}

/** "30,15,7,1" -> [30, 15, 7, 1]; una lista vacía o en blanco no genera alertas propias del tipo. */
internal fun parseAlertDays(raw: String): List<Int> =
    raw.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it > 0 }

internal fun VehicleDocumentFileEntity.toDomain() = DocumentImage(
    id = id,
    documentId = documentId,
    localPath = localPath.orEmpty(),
    isUploaded = storagePath != null,
)
