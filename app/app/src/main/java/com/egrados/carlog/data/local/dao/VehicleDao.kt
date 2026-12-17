package com.egrados.carlog.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Upsert
import com.egrados.carlog.data.local.entity.VehicleEntity
import com.egrados.carlog.domain.model.VehicleStatus
import kotlinx.coroutines.flow.Flow

/** Vehículo junto con su kilometraje actual (la lectura más alta registrada). */
data class VehicleRow(
    @Embedded val vehicle: VehicleEntity,
    val currentKm: Int?,
)

private const val ROW_SELECT =
    "SELECT v.*, (SELECT MAX(m.km) FROM vehicle_mileage m WHERE m.vehicleId = v.id AND m.deletedAt IS NULL) " +
        "AS currentKm FROM vehicles v"

@Dao
interface VehicleDao {

    @Query(ROW_SELECT + " WHERE v.deletedAt IS NULL AND v.status = :status ORDER BY v.brand, v.model, v.plate")
    fun observeRows(status: VehicleStatus): Flow<List<VehicleRow>>

    @Query(ROW_SELECT + " WHERE v.id = :id AND v.deletedAt IS NULL")
    fun observeRow(id: String): Flow<VehicleRow?>

    @Query(ROW_SELECT + " WHERE v.id = :id AND v.deletedAt IS NULL")
    suspend fun getRow(id: String): VehicleRow?

    /** Placas de los demás vehículos (no eliminados), para evitar duplicados. */
    @Query("SELECT plate FROM vehicles WHERE deletedAt IS NULL AND id != :excludeId")
    suspend fun otherPlates(excludeId: String): List<String>


    @Query(
        "SELECT * FROM vehicles WHERE deletedAt IS NULL AND status = :status ORDER BY brand, model",
    )
    fun observeByStatus(status: VehicleStatus): Flow<List<VehicleEntity>>

    @Query("SELECT * FROM vehicles WHERE id = :id AND deletedAt IS NULL")
    fun observe(id: String): Flow<VehicleEntity?>

    @Query("SELECT * FROM vehicles WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): VehicleEntity?

    @Upsert
    suspend fun upsert(vehicle: VehicleEntity)
}
