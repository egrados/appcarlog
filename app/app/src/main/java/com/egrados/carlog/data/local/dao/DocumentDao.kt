package com.egrados.carlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.egrados.carlog.data.local.entity.DocumentTypeEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.VehicleDocumentEntity
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** Maestro de tipos de documento (sección 18.1). */
@Dao
interface DocumentTypeDao {

    @Query("SELECT * FROM document_types WHERE deletedAt IS NULL AND isActive = 1 ORDER BY name")
    suspend fun getActive(): List<DocumentTypeEntity>

    /** Todos los tipos (activos e inactivos), para administrarlos en Configuración. */
    @Query("SELECT * FROM document_types WHERE deletedAt IS NULL ORDER BY name")
    fun observeAll(): Flow<List<DocumentTypeEntity>>

    @Query("SELECT * FROM document_types WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): DocumentTypeEntity?

    @Upsert
    suspend fun upsert(documentType: DocumentTypeEntity)
}

/** Documento de un vehículo con el tipo ya resuelto (sección 18.2), para el detalle o el resumen del vehículo. */
data class VehicleDocumentRow(
    val id: String,
    val vehicleId: String,
    val documentTypeId: String,
    val documentTypeName: String,
    val hasExpiry: Boolean,
    /** Días de anticipación de alerta del tipo (sección 18.1), sin parsear (por ejemplo "30,15,7,1"). */
    val alertDays: String,
    val number: String?,
    val issueDate: LocalDate?,
    val expiryDate: LocalDate?,
    val notes: String?,
    val replacedById: String?,
    val syncState: SyncState,
)

/** Documento con el vehículo también resuelto, para el listado global (sección 21). */
data class GlobalDocumentRow(
    val id: String,
    val vehicleId: String,
    val vehicleName: String,
    val documentTypeId: String,
    val documentTypeName: String,
    val hasExpiry: Boolean,
    val alertDays: String,
    val number: String?,
    val expiryDate: LocalDate?,
    val replacedById: String?,
    val syncState: SyncState,
)

@Dao
interface VehicleDocumentDao {

    /** Documentos vigentes (no renovados) de un vehículo, para el resumen en su detalle. */
    @Query(
        "SELECT d.id AS id, d.vehicleId AS vehicleId, d.documentTypeId AS documentTypeId, " +
            "t.name AS documentTypeName, t.hasExpiry AS hasExpiry, t.alertDays AS alertDays, " +
            "d.number AS number, d.issueDate AS issueDate, d.expiryDate AS expiryDate, d.notes AS notes, " +
            "d.replacedById AS replacedById, d.syncState AS syncState " +
            "FROM vehicle_documents d JOIN document_types t ON t.id = d.documentTypeId " +
            "WHERE d.vehicleId = :vehicleId AND d.deletedAt IS NULL AND d.replacedById IS NULL " +
            "ORDER BY t.name",
    )
    fun observeCurrentByVehicle(vehicleId: String): Flow<List<VehicleDocumentRow>>

    /**
     * Historial global de documentos (sección 21), con filtros opcionales por vehículo y tipo.
     * Por defecto solo muestra los vigentes (sección 18.4); [includeHistorical] agrega los renovados.
     */
    @Query(
        "SELECT d.id AS id, d.vehicleId AS vehicleId, (v.brand || ' ' || v.model) AS vehicleName, " +
            "d.documentTypeId AS documentTypeId, t.name AS documentTypeName, t.hasExpiry AS hasExpiry, " +
            "t.alertDays AS alertDays, d.number AS number, d.expiryDate AS expiryDate, " +
            "d.replacedById AS replacedById, d.syncState AS syncState " +
            "FROM vehicle_documents d " +
            "JOIN vehicles v ON v.id = d.vehicleId " +
            "JOIN document_types t ON t.id = d.documentTypeId " +
            "WHERE d.deletedAt IS NULL AND v.deletedAt IS NULL " +
            "AND (:vehicleId IS NULL OR d.vehicleId = :vehicleId) " +
            "AND (:documentTypeId IS NULL OR d.documentTypeId = :documentTypeId) " +
            "AND (:includeHistorical = 1 OR d.replacedById IS NULL) " +
            "ORDER BY (d.replacedById IS NULL) DESC, d.expiryDate IS NULL, d.expiryDate, t.name",
    )
    fun observeAllHistory(vehicleId: String?, documentTypeId: String?, includeHistorical: Boolean): Flow<List<GlobalDocumentRow>>

    @Query(
        "SELECT d.id AS id, d.vehicleId AS vehicleId, d.documentTypeId AS documentTypeId, " +
            "t.name AS documentTypeName, t.hasExpiry AS hasExpiry, t.alertDays AS alertDays, " +
            "d.number AS number, d.issueDate AS issueDate, d.expiryDate AS expiryDate, d.notes AS notes, " +
            "d.replacedById AS replacedById, d.syncState AS syncState " +
            "FROM vehicle_documents d JOIN document_types t ON t.id = d.documentTypeId " +
            "WHERE d.id = :id AND d.deletedAt IS NULL",
    )
    suspend fun getDetailRow(id: String): VehicleDocumentRow?

    @Query("SELECT * FROM vehicle_documents WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): VehicleDocumentEntity?

    @Upsert
    suspend fun upsert(document: VehicleDocumentEntity)
}
