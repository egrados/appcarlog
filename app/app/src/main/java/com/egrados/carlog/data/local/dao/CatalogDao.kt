package com.egrados.carlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.PartEntity
import com.egrados.carlog.data.local.entity.ServiceActivityEntity
import com.egrados.carlog.data.local.entity.ServiceEntity
import com.egrados.carlog.data.local.entity.UserSettingsEntity
import com.egrados.carlog.domain.model.MaintenanceType
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityDao {

    @Query("SELECT * FROM activities WHERE deletedAt IS NULL ORDER BY name")
    fun observeAll(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities WHERE deletedAt IS NULL AND isActive = 1 ORDER BY name")
    fun observeActive(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities WHERE deletedAt IS NULL AND isActive = 1 ORDER BY name")
    suspend fun getActive(): List<ActivityEntity>

    @Query("SELECT * FROM activities WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): ActivityEntity?

    @Upsert
    suspend fun upsert(activity: ActivityEntity)
}

/** Maestro de servicios/plantillas (sección 7), usado al elegir la plantilla de un mantenimiento. */
@Dao
interface ServiceDao {

    @Query("SELECT * FROM services WHERE deletedAt IS NULL AND isActive = 1 AND type = :type ORDER BY name")
    suspend fun getActiveByType(type: MaintenanceType): List<ServiceEntity>

    /** Todos los servicios (activos e inactivos), para administrarlos en Configuración. */
    @Query("SELECT * FROM services WHERE deletedAt IS NULL ORDER BY name")
    fun observeAll(): Flow<List<ServiceEntity>>

    @Query("SELECT * FROM services WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): ServiceEntity?

    /** Actividades esperadas de la plantilla, en el orden configurado (sección 7). */
    @Query(
        "SELECT a.* FROM service_activities sa " +
            "JOIN activities a ON a.id = sa.activityId " +
            "WHERE sa.serviceId = :serviceId AND sa.deletedAt IS NULL AND a.deletedAt IS NULL " +
            "ORDER BY sa.sortOrder",
    )
    suspend fun getTemplateActivities(serviceId: String): List<ActivityEntity>

    /** Los vínculos crudos de la plantilla (sin resolver), para poder reemplazarlos al editar. */
    @Query("SELECT * FROM service_activities WHERE serviceId = :serviceId AND deletedAt IS NULL")
    suspend fun getTemplateLinks(serviceId: String): List<ServiceActivityEntity>

    @Upsert
    suspend fun upsert(service: ServiceEntity)

    @Upsert
    suspend fun upsertLinks(links: List<ServiceActivityEntity>)
}

/** Maestro de repuestos (sección 12). */
@Dao
interface PartDao {

    @Query("SELECT * FROM parts WHERE deletedAt IS NULL AND isActive = 1 ORDER BY name")
    suspend fun getActive(): List<PartEntity>

    /** Todos los repuestos (activos e inactivos), para administrarlos en Configuración. */
    @Query("SELECT * FROM parts WHERE deletedAt IS NULL ORDER BY name")
    fun observeAll(): Flow<List<PartEntity>>

    @Query("SELECT * FROM parts WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): PartEntity?

    /** Para reutilizar un repuesto existente en vez de duplicarlo al escribir su nombre. */
    @Query("SELECT * FROM parts WHERE deletedAt IS NULL AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): PartEntity?

    @Upsert
    suspend fun upsert(part: PartEntity)
}

@Dao
interface SettingsDao {

    /** Configuración del usuario; null hasta que se descargue tras el primer inicio de sesión. */
    @Query("SELECT * FROM user_settings WHERE deletedAt IS NULL LIMIT 1")
    fun observe(): Flow<UserSettingsEntity?>

    @Upsert
    suspend fun upsert(settings: UserSettingsEntity)
}
