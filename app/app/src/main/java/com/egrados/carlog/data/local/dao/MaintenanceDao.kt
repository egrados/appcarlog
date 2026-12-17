package com.egrados.carlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.egrados.carlog.data.local.entity.MaintenanceActivityEntity
import com.egrados.carlog.data.local.entity.MaintenanceEntity
import com.egrados.carlog.data.local.entity.MaintenancePartEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.domain.model.MaintenanceType
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** Una ejecución de una actividad en el historial de un vehículo. */
data class ExecutionRow(
    val activityId: String,
    val date: LocalDate,
    val km: Int,
)

/** Fila del historial de un vehículo, con el nombre del servicio ya resuelto (sección 14). */
data class MaintenanceRow(
    val id: String,
    val vehicleId: String,
    val type: MaintenanceType,
    val serviceName: String?,
    val reason: String?,
    val date: LocalDate,
    val km: Int,
    val laborCostCents: Long,
    val partsCostCents: Long,
    val otherCostCents: Long,
    val placeName: String?,
    val syncState: SyncState,
)

/** Un mantenimiento con todos sus datos, para la pantalla de detalle (sección 14). */
data class MaintenanceDetailRow(
    val id: String,
    val vehicleId: String,
    val type: MaintenanceType,
    val serviceName: String?,
    val date: LocalDate,
    val km: Int,
    val description: String?,
    val reason: String?,
    val workDone: String?,
    val placeName: String?,
    val district: String?,
    val laborCostCents: Long,
    val partsCostCents: Long,
    val otherCostCents: Long,
    val syncState: SyncState,
)

/** Fila del historial global (sección 21), con el vehículo ya resuelto. */
data class GlobalMaintenanceRow(
    val id: String,
    val vehicleId: String,
    val vehicleName: String,
    val type: MaintenanceType,
    val serviceName: String?,
    val reason: String?,
    val date: LocalDate,
    val km: Int,
    val laborCostCents: Long,
    val partsCostCents: Long,
    val otherCostCents: Long,
    val placeName: String?,
    val syncState: SyncState,
)

/** Repuesto utilizado, con el nombre del maestro ya resuelto. */
data class PartUsageRow(
    val name: String,
    val quantity: Double?,
    val unitPriceCents: Long?,
    val brandUsed: String?,
    val notes: String?,
)

@Dao
interface MaintenanceDao {

    @Query(
        "SELECT * FROM maintenances WHERE vehicleId = :vehicleId AND deletedAt IS NULL " +
            "ORDER BY date DESC, km DESC",
    )
    fun observeByVehicle(vehicleId: String): Flow<List<MaintenanceEntity>>

    /** Historial de un vehículo para mostrarlo (sección 14): más reciente primero. */
    @Query(
        "SELECT m.id AS id, m.vehicleId AS vehicleId, m.type AS type, s.name AS serviceName, " +
            "m.reason AS reason, m.date AS date, m.km AS km, m.laborCostCents AS laborCostCents, " +
            "m.partsCostCents AS partsCostCents, m.otherCostCents AS otherCostCents, " +
            "m.placeName AS placeName, m.syncState AS syncState " +
            "FROM maintenances m LEFT JOIN services s ON s.id = m.serviceId " +
            "WHERE m.vehicleId = :vehicleId AND m.deletedAt IS NULL " +
            "ORDER BY m.date DESC, m.km DESC",
    )
    fun observeHistory(vehicleId: String): Flow<List<MaintenanceRow>>

    /** Historial de una actividad puntual (sección 14: "cuándo fue la última vez y las anteriores"). */
    @Query(
        "SELECT m.id AS id, m.vehicleId AS vehicleId, m.type AS type, s.name AS serviceName, " +
            "m.reason AS reason, m.date AS date, m.km AS km, m.laborCostCents AS laborCostCents, " +
            "m.partsCostCents AS partsCostCents, m.otherCostCents AS otherCostCents, " +
            "m.placeName AS placeName, m.syncState AS syncState " +
            "FROM maintenances m " +
            "JOIN maintenance_activities ma ON ma.maintenanceId = m.id " +
            "LEFT JOIN services s ON s.id = m.serviceId " +
            "WHERE ma.activityId = :activityId AND m.vehicleId = :vehicleId " +
            "AND m.deletedAt IS NULL AND ma.deletedAt IS NULL " +
            "ORDER BY m.date DESC, m.km DESC",
    )
    fun observeByActivity(vehicleId: String, activityId: String): Flow<List<MaintenanceRow>>

    /**
     * Historial de mantenimientos de todos los vehículos (sección 21), con filtros opcionales
     * por vehículo y por tipo. Más reciente primero.
     */
    @Query(
        "SELECT m.id AS id, m.vehicleId AS vehicleId, (v.brand || ' ' || v.model) AS vehicleName, " +
            "m.type AS type, s.name AS serviceName, m.reason AS reason, m.date AS date, m.km AS km, " +
            "m.laborCostCents AS laborCostCents, m.partsCostCents AS partsCostCents, " +
            "m.otherCostCents AS otherCostCents, m.placeName AS placeName, m.syncState AS syncState " +
            "FROM maintenances m " +
            "JOIN vehicles v ON v.id = m.vehicleId " +
            "LEFT JOIN services s ON s.id = m.serviceId " +
            "WHERE m.deletedAt IS NULL AND v.deletedAt IS NULL " +
            "AND (:vehicleId IS NULL OR m.vehicleId = :vehicleId) " +
            "AND (:type IS NULL OR m.type = :type) " +
            "ORDER BY m.date DESC, m.km DESC",
    )
    fun observeAllHistory(vehicleId: String?, type: MaintenanceType?): Flow<List<GlobalMaintenanceRow>>

    @Query("SELECT * FROM maintenances WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): MaintenanceEntity?

    /** El mantenimiento con el nombre del servicio ya resuelto, para la pantalla de detalle. */
    @Query(
        "SELECT m.id AS id, m.vehicleId AS vehicleId, m.type AS type, s.name AS serviceName, " +
            "m.date AS date, m.km AS km, m.description AS description, m.reason AS reason, " +
            "m.workDone AS workDone, m.placeName AS placeName, m.district AS district, " +
            "m.laborCostCents AS laborCostCents, m.partsCostCents AS partsCostCents, " +
            "m.otherCostCents AS otherCostCents, m.syncState AS syncState " +
            "FROM maintenances m LEFT JOIN services s ON s.id = m.serviceId " +
            "WHERE m.id = :id AND m.deletedAt IS NULL",
    )
    suspend fun getDetailRow(id: String): MaintenanceDetailRow?

    @Query("SELECT * FROM maintenance_activities WHERE maintenanceId = :maintenanceId AND deletedAt IS NULL")
    suspend fun getActivities(maintenanceId: String): List<MaintenanceActivityEntity>

    /** Nombres de las actividades realizadas, en orden alfabético. */
    @Query(
        "SELECT a.name FROM maintenance_activities ma " +
            "JOIN activities a ON a.id = ma.activityId " +
            "WHERE ma.maintenanceId = :maintenanceId AND ma.deletedAt IS NULL AND a.deletedAt IS NULL " +
            "ORDER BY a.name",
    )
    suspend fun getActivityNames(maintenanceId: String): List<String>

    @Query("SELECT * FROM maintenance_parts WHERE maintenanceId = :maintenanceId AND deletedAt IS NULL")
    suspend fun getParts(maintenanceId: String): List<MaintenancePartEntity>

    /** Repuestos utilizados con su nombre resuelto, en orden alfabético. */
    @Query(
        "SELECT p.name AS name, mp.quantity AS quantity, mp.unitPriceCents AS unitPriceCents, " +
            "mp.brandUsed AS brandUsed, mp.notes AS notes " +
            "FROM maintenance_parts mp JOIN parts p ON p.id = mp.partId " +
            "WHERE mp.maintenanceId = :maintenanceId AND mp.deletedAt IS NULL AND p.deletedAt IS NULL " +
            "ORDER BY p.name",
    )
    suspend fun getPartUsage(maintenanceId: String): List<PartUsageRow>

    /**
     * Todas las ejecuciones de actividades de un vehículo. Es la base del cálculo de
     * vencimientos: no se guarda ningún "próximo" (sección 15.7).
     */
    @Query(
        "SELECT ma.activityId AS activityId, m.date AS date, m.km AS km " +
            "FROM maintenance_activities ma " +
            "JOIN maintenances m ON m.id = ma.maintenanceId " +
            "WHERE m.vehicleId = :vehicleId AND m.deletedAt IS NULL AND ma.deletedAt IS NULL",
    )
    fun observeExecutions(vehicleId: String): Flow<List<ExecutionRow>>

    @Upsert
    suspend fun upsertMaintenance(maintenance: MaintenanceEntity)

    @Upsert
    suspend fun upsertActivities(activities: List<MaintenanceActivityEntity>)

    @Upsert
    suspend fun upsertParts(parts: List<MaintenancePartEntity>)
}
