package com.egrados.carlog.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.VehiclePlanItemEntity
import kotlinx.coroutines.flow.Flow

/**
 * Elemento del plan junto con su actividad. La actividad es opcional porque, al sincronizar,
 * el elemento puede llegar antes que la actividad.
 */
data class PlanItemWithActivity(
    @Embedded val item: VehiclePlanItemEntity,
    @Relation(parentColumn = "activityId", entityColumn = "id")
    val activity: ActivityEntity?,
)

@Dao
interface PlanDao {

    @Transaction
    @Query(
        "SELECT * FROM vehicle_plan_items " +
            "WHERE vehicleId = :vehicleId AND deletedAt IS NULL AND isActive = 1",
    )
    fun observeActive(vehicleId: String): Flow<List<PlanItemWithActivity>>

    /** Todos los elementos del plan (activos e inactivos), para la pantalla del plan. */
    @Transaction
    @Query("SELECT * FROM vehicle_plan_items WHERE vehicleId = :vehicleId AND deletedAt IS NULL")
    fun observeAll(vehicleId: String): Flow<List<PlanItemWithActivity>>

    @Query("SELECT * FROM vehicle_plan_items WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): VehiclePlanItemEntity?

    @Query("SELECT activityId FROM vehicle_plan_items WHERE vehicleId = :vehicleId AND deletedAt IS NULL")
    suspend fun activityIdsInPlan(vehicleId: String): List<String>

    @Query("SELECT id FROM vehicle_plan_items WHERE vehicleId = :vehicleId AND deletedAt IS NULL")
    suspend fun idsForVehicle(vehicleId: String): List<String>

    @Query("SELECT activityId FROM vehicle_plan_items WHERE vehicleId = :vehicleId AND deletedAt IS NULL")
    fun observeActivityIdsInPlan(vehicleId: String): Flow<List<String>>

    @Upsert
    suspend fun upsert(item: VehiclePlanItemEntity)

    @Upsert
    suspend fun upsertAll(items: List<VehiclePlanItemEntity>)
}
