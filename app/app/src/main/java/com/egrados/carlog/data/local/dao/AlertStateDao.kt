package com.egrados.carlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.egrados.carlog.data.local.entity.AlertStateEntity

@Dao
interface AlertStateDao {

    @Query("SELECT * FROM alert_state")
    suspend fun getAll(): List<AlertStateEntity>

    @Query("SELECT * FROM alert_state WHERE planItemId = :planItemId")
    suspend fun get(planItemId: String): AlertStateEntity?

    @Upsert
    suspend fun upsert(state: AlertStateEntity)

    @Query("DELETE FROM alert_state WHERE planItemId = :planItemId")
    suspend fun delete(planItemId: String)
}
