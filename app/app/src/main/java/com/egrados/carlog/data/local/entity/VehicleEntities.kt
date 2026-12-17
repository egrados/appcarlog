package com.egrados.carlog.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.egrados.carlog.domain.model.FuelType
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.KmAlertType
import com.egrados.carlog.domain.model.MileageSource
import com.egrados.carlog.domain.model.VehicleStatus
import java.time.Instant
import java.time.LocalDate

/**
 * Vehículo (sección 5). El kilometraje actual no se guarda aquí: es la lectura más reciente
 * de `vehicle_mileage`.
 */
@Entity(tableName = "vehicles", indices = [Index("userId")])
data class VehicleEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val plate: String,
    val brand: String,
    val model: String,
    val year: Int?,
    val fuelType: FuelType,
    val status: VehicleStatus,
    val soldAt: LocalDate?,
    val notes: String?,
    val photoLocalPath: String?,
    val photoStoragePath: String?,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable

/** Lectura de kilometraje (sección 5). */
@Entity(tableName = "vehicle_mileage", indices = [Index("vehicleId"), Index("userId")])
data class MileageReadingEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val vehicleId: String,
    val km: Int,
    /** Fecha a la que corresponde la lectura (para mantenimientos históricos, la del mantenimiento). */
    val readingDate: LocalDate,
    /** Momento en que se registró; desempata lecturas de la misma fecha. */
    val recordedAt: Instant,
    val source: MileageSource,
    val maintenanceId: String?,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable

/** Elemento del plan de mantenimiento de un vehículo (sección 8). */
@Entity(
    tableName = "vehicle_plan_items",
    indices = [Index("vehicleId"), Index("activityId"), Index("userId")],
)
data class VehiclePlanItemEntity(
    @PrimaryKey override val id: String,
    override val userId: String,
    val vehicleId: String,
    val activityId: String,
    val intervalKm: Int?,
    val intervalTime: Int?,
    val intervalUnit: IntervalUnit?,
    val rule: IntervalRule?,
    /** Configuración de alerta propia; si es null se usan los valores por defecto de Configuración. */
    val alertKmType: KmAlertType?,
    val alertKmValue: Int?,
    val alertDaysBefore: Int?,
    val isActive: Boolean,
    /** Punto de partida: última vez realizada, para vehículos con historial previo. */
    val baselineKm: Int?,
    val baselineDate: LocalDate?,
    override val createdAt: Instant,
    override val updatedAt: Instant,
    override val deletedAt: Instant?,
    override val syncState: SyncState,
) : Syncable
