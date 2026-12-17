package com.egrados.carlog.data.repository

import com.egrados.carlog.data.local.dao.ExecutionRow
import com.egrados.carlog.data.local.dao.MaintenanceDao
import com.egrados.carlog.data.local.dao.MileageDao
import com.egrados.carlog.data.local.dao.PlanDao
import com.egrados.carlog.data.local.dao.PlanItemWithActivity
import com.egrados.carlog.data.local.dao.SettingsDao
import com.egrados.carlog.data.local.entity.VehiclePlanItemEntity
import com.egrados.carlog.domain.model.AlertConfig
import com.egrados.carlog.domain.model.DueResult
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.PlanItemStatus
import com.egrados.carlog.domain.model.PlanSpec
import com.egrados.carlog.domain.model.Reference
import com.egrados.carlog.domain.usecase.DueCalculator
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Estado de cada actividad del plan de un vehículo. Combina el plan, el historial de
 * ejecuciones, el kilometraje actual y la configuración de alertas, y calcula el resultado
 * con [DueCalculator]. Solo lee de Room: funciona sin conexión.
 */
@Singleton
class PlanStatusRepository @Inject constructor(
    private val planDao: PlanDao,
    private val maintenanceDao: MaintenanceDao,
    private val mileageDao: MileageDao,
    private val settingsDao: SettingsDao,
    private val clock: Clock,
) {

    /** Solo las actividades activas: es lo que cuenta el dashboard. */
    fun observeStatuses(vehicleId: String): Flow<List<PlanItemStatus>> =
        observe(planDao.observeActive(vehicleId), vehicleId, includeInactive = false)

    /** Todas las actividades del plan (también las desactivadas), para la pantalla del plan. */
    fun observePlan(vehicleId: String): Flow<List<PlanItemStatus>> =
        observe(planDao.observeAll(vehicleId), vehicleId, includeInactive = true)

    private fun observe(
        plan: Flow<List<PlanItemWithActivity>>,
        vehicleId: String,
        includeInactive: Boolean,
    ): Flow<List<PlanItemStatus>> = combine(
        plan,
        maintenanceDao.observeExecutions(vehicleId),
        mileageDao.observeCurrentKm(vehicleId),
        settingsDao.observe(),
    ) { items, executions, currentKm, settings ->
        val today = LocalDate.now(clock)
        val defaultAlert = settings?.toAlertConfig() ?: AlertConfig.DEFAULT
        PlanStatusBuilder.build(items, executions, currentKm, today, defaultAlert, includeInactive)
    }
}

/** Construcción de los estados a partir de datos ya leídos; es pura, para poder probarla. */
internal object PlanStatusBuilder {

    fun build(
        plan: List<PlanItemWithActivity>,
        executions: List<ExecutionRow>,
        currentKm: Int?,
        today: LocalDate,
        defaultAlert: AlertConfig,
        includeInactive: Boolean = false,
    ): List<PlanItemStatus> {
        val executionsByActivity = executions.groupBy { it.activityId }
        return plan
            .mapNotNull { row ->
                // Si la actividad aún no se descargó, se omite hasta que llegue.
                val activity = row.activity ?: return@mapNotNull null
                val item = row.item
                if (!item.isActive && !includeInactive) return@mapNotNull null

                val due = if (!item.isActive) {
                    // Una actividad desactivada no genera estados ni alertas.
                    DueResult(status = DueStatus.NOT_PERIODIC)
                } else {
                    val reference = DueCalculator.latestReference(
                        executions = executionsByActivity[item.activityId].orEmpty()
                            .map { Reference(it.km, it.date) },
                        baseline = Reference(item.baselineKm, item.baselineDate),
                    )
                    DueCalculator.calculate(
                        plan = item.toPlanSpec(),
                        reference = reference,
                        currentKm = currentKm,
                        today = today,
                        alert = item.toAlertConfig(defaultAlert),
                    )
                }
                PlanItemStatus(item.id, item.activityId, activity.name, due, item.toConfig())
            }
            // Activas primero; lo más urgente primero; a igual estado, el que tiene menos margen.
            .sortedWith(
                compareByDescending<PlanItemStatus> { it.config.isActive }
                    .thenByDescending { it.due.status.severity }
                    .thenBy { it.due.remainingKm ?: Int.MAX_VALUE }
                    .thenBy { it.due.remainingDays ?: Long.MAX_VALUE }
                    .thenBy { it.activityName },
            )
    }
}

private fun VehiclePlanItemEntity.toPlanSpec(): PlanSpec {
    val config = toConfig()
    return PlanSpec(intervalKm = config.intervalKm, interval = config.interval, rule = config.rule)
}

private fun VehiclePlanItemEntity.toAlertConfig(default: AlertConfig): AlertConfig {
    val config = toConfig()
    return AlertConfig(
        km = config.alertKm ?: default.km,
        daysBefore = config.alertDaysBefore ?: default.daysBefore,
    )
}
