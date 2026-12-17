package com.egrados.carlog.domain.model

import java.time.LocalDate

/** Actividad del maestro (sección 6), con su periodicidad por defecto. */
data class Activity(
    val id: String,
    val name: String,
    val description: String?,
    val isActive: Boolean,
    val defaultIntervalKm: Int?,
    val defaultInterval: TimeInterval?,
    val defaultRule: IntervalRule?,
) {
    /** true si tiene algún intervalo por defecto (se sugiere al crear un plan). */
    val hasDefaultInterval: Boolean get() = defaultIntervalKm != null || defaultInterval != null
}

/** Configuración editable de un elemento del plan de un vehículo (sección 8). */
data class PlanItemConfig(
    val intervalKm: Int? = null,
    val interval: TimeInterval? = null,
    /** Si es null se deduce de los intervalos definidos. */
    val rule: IntervalRule? = null,
    /** Alerta propia; si es null se usa la configuración por defecto del usuario. */
    val alertKm: KmAlert? = null,
    val alertDaysBefore: Int? = null,
    /** Punto de partida: última vez realizada. */
    val baselineKm: Int? = null,
    val baselineDate: LocalDate? = null,
    val isActive: Boolean = true,
) {
    val isPeriodic: Boolean get() = intervalKm != null || interval != null
}

/** Elemento del plan con lo necesario para mostrarlo y editarlo. */
data class PlanItem(
    val id: String,
    val vehicleId: String,
    val activityId: String,
    val activityName: String,
    val config: PlanItemConfig,
)

enum class PlanField { INTERVAL_KM, INTERVAL_TIME, RULE, ALERT_KM, ALERT_DAYS, BASELINE_KM, BASELINE_DATE }

sealed interface PlanSaveResult {
    data class Saved(val id: String) : PlanSaveResult
    data class Invalid(val errors: Map<PlanField, FieldError>) : PlanSaveResult

    /** La actividad ya forma parte del plan de ese vehículo. */
    data object AlreadyInPlan : PlanSaveResult

    data object NotFound : PlanSaveResult
}
