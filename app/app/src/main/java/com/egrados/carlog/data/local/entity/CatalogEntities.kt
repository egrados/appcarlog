package com.egrados.carlog.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.MaintenanceType
import java.time.Instant

/** Maestro de actividades (sección 6), con periodicidad por defecto opcional. */
@Entity(tableName = "activities", indices = [Index("userId")])
data class ActivityEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val name: String,
    val description: String?,
    val isActive: Boolean,
    val defaultIntervalKm: Int?,
    val defaultIntervalTime: Int?,
    val defaultIntervalUnit: IntervalUnit?,
    val defaultRule: IntervalRule?,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable

/** Servicio: plantilla de actividades para registrar mantenimientos (sección 7). */
@Entity(tableName = "services", indices = [Index("userId")])
data class ServiceEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val name: String,
    val description: String?,
    val type: MaintenanceType,
    val isActive: Boolean,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable

/** Actividades esperadas de una plantilla de servicio, con su orden. */
@Entity(
    tableName = "service_activities",
    indices = [Index("serviceId"), Index("activityId"), Index("userId")],
)
data class ServiceActivityEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val serviceId: String,
    val activityId: String,
    val sortOrder: Int,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable

/** Maestro de repuestos (sección 12). */
@Entity(tableName = "parts", indices = [Index("userId")])
data class PartEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val name: String,
    val code: String?,
    val brand: String?,
    val description: String?,
    val isActive: Boolean,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable

/** Tipos de documento configurables (sección 18.1). */
@Entity(tableName = "document_types", indices = [Index("userId")])
data class DocumentTypeEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val name: String,
    val hasExpiry: Boolean,
    /** Días de anticipación de las alertas, separados por coma (por ejemplo, "30,15,7,1"). */
    val alertDays: String,
    val isActive: Boolean,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable
