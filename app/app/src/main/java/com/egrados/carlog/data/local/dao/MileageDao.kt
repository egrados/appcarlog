package com.egrados.carlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.egrados.carlog.data.local.entity.MileageReadingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MileageDao {

    /** Kilometraje actual del vehículo: la lectura más alta (equivale a la más reciente). */
    @Query("SELECT MAX(km) FROM vehicle_mileage WHERE vehicleId = :vehicleId AND deletedAt IS NULL")
    fun observeCurrentKm(vehicleId: String): Flow<Int?>

    @Query(
        "SELECT * FROM vehicle_mileage WHERE vehicleId = :vehicleId AND deletedAt IS NULL " +
            "ORDER BY readingDate DESC, recordedAt DESC",
    )
    fun observeReadings(vehicleId: String): Flow<List<MileageReadingEntity>>

    @Query("SELECT * FROM vehicle_mileage WHERE vehicleId = :vehicleId AND deletedAt IS NULL")
    suspend fun getReadings(vehicleId: String): List<MileageReadingEntity>

    @Query("SELECT MAX(km) FROM vehicle_mileage WHERE vehicleId = :vehicleId AND deletedAt IS NULL")
    suspend fun currentKm(vehicleId: String): Int?

    @Query("SELECT * FROM vehicle_mileage WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): MileageReadingEntity?

    /** La lectura que generó un mantenimiento (origen MANTENIMIENTO), para editarla o borrarla junto con él. */
    @Query("SELECT * FROM vehicle_mileage WHERE maintenanceId = :maintenanceId AND deletedAt IS NULL LIMIT 1")
    suspend fun getByMaintenanceId(maintenanceId: String): MileageReadingEntity?

    @Upsert
    suspend fun upsert(reading: MileageReadingEntity)
}
