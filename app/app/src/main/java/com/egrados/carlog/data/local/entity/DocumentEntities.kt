package com.egrados.carlog.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.egrados.carlog.domain.model.FileKind
import java.time.Instant
import java.time.LocalDate

/**
 * Documento del vehículo (sección 18). Si [replacedById] no es null, el documento fue
 * renovado: es histórico y no genera alertas.
 */
@Entity(
    tableName = "vehicle_documents",
    indices = [Index("vehicleId"), Index("documentTypeId"), Index("userId")],
)
data class VehicleDocumentEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val vehicleId: String,
    val documentTypeId: String,
    val number: String?,
    val issueDate: LocalDate?,
    /** Null para los tipos que no vencen (por ejemplo, la tarjeta de propiedad). */
    val expiryDate: LocalDate?,
    val notes: String?,
    val replacedById: String?,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable

/** Archivo de un documento: foto, PDF o imagen del código QR (sección 18.3). */
@Entity(tableName = "vehicle_document_files", indices = [Index("documentId"), Index("userId")])
data class VehicleDocumentFileEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val documentId: String,
    val kind: FileKind,
    val mimeType: String,
    val sizeBytes: Long,
    /** Copia local obligatoria para poder mostrar el documento y su QR sin conexión. */
    val localPath: String?,
    /** Ruta en Supabase Storage; null mientras no se haya subido. */
    val storagePath: String?,
    /** Contenido decodificado del QR, si se pudo leer. */
    val qrContent: String?,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable
