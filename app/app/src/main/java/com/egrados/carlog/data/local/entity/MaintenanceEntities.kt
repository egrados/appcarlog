package com.egrados.carlog.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.egrados.carlog.domain.model.CostBreakdown
import com.egrados.carlog.domain.model.FileKind
import com.egrados.carlog.domain.model.MaintenanceType
import java.time.Instant
import java.time.LocalDate

/** Registro/intervención de mantenimiento (secciones 9 a 13). El total se calcula, no se guarda. */
@Entity(
    tableName = "maintenances",
    indices = [Index("vehicleId"), Index("serviceId"), Index("userId")],
)
data class MaintenanceEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val vehicleId: String,
    val type: MaintenanceType,
    /** Plantilla de servicio usada; opcional, y no aplica a correctivos sin plantilla. */
    val serviceId: String?,
    val date: LocalDate,
    val km: Int,
    val description: String?,
    /** Motivo de la intervención (correctivos). */
    val reason: String?,
    /** Trabajo realizado (correctivos). */
    val workDone: String?,
    val placeName: String?,
    val district: String?,
    val laborCostCents: Long,
    val partsCostCents: Long,
    val otherCostCents: Long,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable

/** Costos del mantenimiento, con el total calculado. */
fun MaintenanceEntity.cost() = CostBreakdown(laborCostCents, partsCostCents, otherCostCents)

/** Actividad efectivamente realizada en un mantenimiento (no las esperadas de la plantilla). */
@Entity(
    tableName = "maintenance_activities",
    indices = [Index("maintenanceId"), Index("activityId"), Index("userId")],
)
data class MaintenanceActivityEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val maintenanceId: String,
    val activityId: String,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable

/** Repuesto utilizado en un mantenimiento, con detalle opcional (sección 12). */
@Entity(
    tableName = "maintenance_parts",
    indices = [Index("maintenanceId"), Index("partId"), Index("userId")],
)
data class MaintenancePartEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val maintenanceId: String,
    val partId: String,
    val quantity: Double?,
    val unitPriceCents: Long?,
    val brandUsed: String?,
    val notes: String?,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable

/** Adjunto de un mantenimiento: foto, PDF o boleta/factura. */
@Entity(tableName = "maintenance_files", indices = [Index("maintenanceId"), Index("userId")])
data class MaintenanceFileEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val maintenanceId: String,
    val kind: FileKind,
    val mimeType: String,
    val sizeBytes: Long,
    /** Copia local en el almacenamiento privado de la aplicación. */
    val localPath: String?,
    /** Ruta en Supabase Storage; null mientras no se haya subido. */
    val storagePath: String?,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable
