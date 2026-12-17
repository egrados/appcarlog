package com.egrados.carlog.data.repository

import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.local.dao.ActivityDao
import com.egrados.carlog.data.local.dao.MileageDao
import com.egrados.carlog.data.local.dao.PlanDao
import com.egrados.carlog.data.local.dao.VehicleDao
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.VehiclePlanItemEntity
import com.egrados.carlog.data.sync.SyncTrigger
import com.egrados.carlog.data.sync.TransactionRunner
import com.egrados.carlog.domain.model.Activity
import com.egrados.carlog.domain.model.PlanItem
import com.egrados.carlog.domain.model.PlanItemConfig
import com.egrados.carlog.domain.model.PlanSaveResult
import com.egrados.carlog.domain.usecase.PlanValidator
import com.egrados.carlog.util.IdGenerator
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Plan de mantenimiento de cada vehículo (sección 8): qué actividades se controlan y cada cuánto. */
interface PlanRepository {
    /** Actividades activas del maestro que todavía no forman parte del plan del vehículo. */
    fun observeAddableActivities(vehicleId: String): Flow<List<Activity>>

    suspend fun getItem(itemId: String): PlanItem?

    suspend fun getActivity(activityId: String): Activity?

    /**
     * Crea el plan a partir de los valores por defecto de las [activityIds] elegidas (se copian; cambiar
     * después los valores por defecto de la actividad no altera este plan). Con [startFromToday], el
     * punto de partida es el kilometraje y la fecha de hoy. Devuelve cuántas actividades se agregaron.
     */
    suspend fun createFromDefaults(vehicleId: String, activityIds: Set<String>, startFromToday: Boolean): Int

    suspend fun addItem(vehicleId: String, activityId: String, config: PlanItemConfig): PlanSaveResult

    suspend fun updateItem(itemId: String, config: PlanItemConfig): PlanSaveResult

    /** Quita la actividad del plan (eliminación lógica; el historial de mantenimientos no se toca). */
    suspend fun removeItem(itemId: String)

    /** Ids de todos los elementos del plan de un vehículo (activos e inactivos), para poder recorrerlos. */
    suspend fun getAllItemIds(vehicleId: String): List<String>
}

@Singleton
class PlanRepositoryImpl @Inject constructor(
    private val planDao: PlanDao,
    private val activityDao: ActivityDao,
    private val mileageDao: MileageDao,
    private val vehicleDao: VehicleDao,
    private val auth: AuthRepository,
    private val transactions: TransactionRunner,
    private val syncTrigger: SyncTrigger,
    private val clock: Clock,
    private val ids: IdGenerator,
) : PlanRepository {

    override fun observeAddableActivities(vehicleId: String): Flow<List<Activity>> = combine(
        activityDao.observeActive(),
        planDao.observeActivityIdsInPlan(vehicleId),
    ) { activities, inPlan ->
        val taken = inPlan.toSet()
        activities.filter { it.id !in taken }.map { it.toDomain() }
    }

    override suspend fun getItem(itemId: String): PlanItem? {
        val entity = planDao.getById(itemId) ?: return null
        val activity = activityDao.getById(entity.activityId)
        return PlanItem(
            id = entity.id,
            vehicleId = entity.vehicleId,
            activityId = entity.activityId,
            activityName = activity?.name.orEmpty(),
            config = entity.toConfig(),
        )
    }

    override suspend fun getActivity(activityId: String): Activity? = activityDao.getById(activityId)?.toDomain()

    override suspend fun createFromDefaults(
        vehicleId: String,
        activityIds: Set<String>,
        startFromToday: Boolean,
    ): Int {
        if (vehicleDao.getById(vehicleId) == null || activityIds.isEmpty()) return 0
        val userId = requireUserId()
        val now = clock.instant()
        val today = LocalDate.now(clock)
        val currentKm = mileageDao.currentKm(vehicleId)
        val inPlan = planDao.activityIdsInPlan(vehicleId).toSet()

        val items = activityIds
            .mapNotNull { activityDao.getById(it) }
            .filter { it.isActive && it.id !in inPlan }
            .map { activity ->
                VehiclePlanItemEntity(
                    id = ids.newId(),
                    userId = userId,
                    vehicleId = vehicleId,
                    activityId = activity.id,
                    intervalKm = activity.defaultIntervalKm,
                    intervalTime = activity.defaultIntervalTime,
                    intervalUnit = activity.defaultIntervalUnit,
                    rule = activity.defaultRule,
                    alertKmType = null,
                    alertKmValue = null,
                    alertDaysBefore = null,
                    isActive = true,
                    baselineKm = if (startFromToday) currentKm else null,
                    baselineDate = if (startFromToday) today else null,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
                    syncState = SyncState.PENDING,
                )
            }
        if (items.isEmpty()) return 0
        transactions.run { planDao.upsertAll(items) }
        syncTrigger.requestSync()
        return items.size
    }

    override suspend fun addItem(vehicleId: String, activityId: String, config: PlanItemConfig): PlanSaveResult {
        if (vehicleDao.getById(vehicleId) == null || activityDao.getById(activityId) == null) return PlanSaveResult.NotFound
        if (activityId in planDao.activityIdsInPlan(vehicleId)) return PlanSaveResult.AlreadyInPlan

        val errors = PlanValidator.validate(config, mileageDao.currentKm(vehicleId), LocalDate.now(clock))
        if (errors.isNotEmpty()) return PlanSaveResult.Invalid(errors)

        val now = clock.instant()
        val id = ids.newId()
        planDao.upsert(
            VehiclePlanItemEntity(
                id = id,
                userId = requireUserId(),
                vehicleId = vehicleId,
                activityId = activityId,
                intervalKm = null,
                intervalTime = null,
                intervalUnit = null,
                rule = null,
                alertKmType = null,
                alertKmValue = null,
                alertDaysBefore = null,
                isActive = true,
                baselineKm = null,
                baselineDate = null,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                syncState = SyncState.PENDING,
            ).withConfig(config),
        )
        syncTrigger.requestSync()
        return PlanSaveResult.Saved(id)
    }

    override suspend fun updateItem(itemId: String, config: PlanItemConfig): PlanSaveResult {
        val existing = planDao.getById(itemId) ?: return PlanSaveResult.NotFound
        val errors = PlanValidator.validate(config, mileageDao.currentKm(existing.vehicleId), LocalDate.now(clock))
        if (errors.isNotEmpty()) return PlanSaveResult.Invalid(errors)

        planDao.upsert(
            existing.withConfig(config).copy(updatedAt = clock.instant(), syncState = SyncState.PENDING),
        )
        syncTrigger.requestSync()
        return PlanSaveResult.Saved(itemId)
    }

    override suspend fun removeItem(itemId: String) {
        val existing = planDao.getById(itemId) ?: return
        val now = clock.instant()
        planDao.upsert(existing.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING))
        syncTrigger.requestSync()
    }

    override suspend fun getAllItemIds(vehicleId: String): List<String> = planDao.idsForVehicle(vehicleId)

    private fun requireUserId(): String = requireNotNull(auth.currentUserId()) { "No hay una sesión iniciada" }
}
