package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.KmAlert
import com.egrados.carlog.domain.model.PlanField
import com.egrados.carlog.domain.model.PlanItemConfig
import java.time.LocalDate

/** Reglas de validación de un elemento del plan de mantenimiento (sección 8). */
object PlanValidator {

    const val MAX_INTERVAL_KM = 1_000_000
    const val MAX_INTERVAL_DAYS = 3_650
    const val MAX_INTERVAL_MONTHS = 120
    const val MAX_ALERT_KM = 100_000
    const val MAX_ALERT_DAYS = 3_650

    /**
     * @param currentKm kilometraje actual del vehículo (el punto de partida no puede superarlo).
     * @param today fecha actual (el punto de partida no puede ser futuro).
     */
    fun validate(config: PlanItemConfig, currentKm: Int?, today: LocalDate): Map<PlanField, FieldError> {
        val errors = linkedMapOf<PlanField, FieldError>()

        config.intervalKm?.let { km ->
            when {
                km <= 0 -> errors[PlanField.INTERVAL_KM] = FieldError.INVALID
                km > MAX_INTERVAL_KM -> errors[PlanField.INTERVAL_KM] = FieldError.OUT_OF_RANGE
            }
        }

        config.interval?.let { interval ->
            val max = when (interval.unit) {
                IntervalUnit.DAYS -> MAX_INTERVAL_DAYS
                IntervalUnit.MONTHS -> MAX_INTERVAL_MONTHS
            }
            when {
                interval.value <= 0 -> errors[PlanField.INTERVAL_TIME] = FieldError.INVALID
                interval.value > max -> errors[PlanField.INTERVAL_TIME] = FieldError.OUT_OF_RANGE
            }
        }

        // La regla debe tener el intervalo que necesita.
        when (config.rule) {
            IntervalRule.KM -> if (config.intervalKm == null) errors.putIfAbsent(PlanField.INTERVAL_KM, FieldError.REQUIRED)
            IntervalRule.TIME -> if (config.interval == null) errors.putIfAbsent(PlanField.INTERVAL_TIME, FieldError.REQUIRED)
            IntervalRule.FIRST ->
                if (config.intervalKm == null && config.interval == null) errors.putIfAbsent(PlanField.RULE, FieldError.REQUIRED)
            null -> Unit
        }

        when (val alert = config.alertKm) {
            is KmAlert.Remaining -> if (alert.km <= 0 || alert.km > MAX_ALERT_KM) errors[PlanField.ALERT_KM] = FieldError.OUT_OF_RANGE
            is KmAlert.Percent -> if (alert.percent !in 1..100) errors[PlanField.ALERT_KM] = FieldError.OUT_OF_RANGE
            null -> Unit
        }
        config.alertDaysBefore?.let { days ->
            if (days < 0 || days > MAX_ALERT_DAYS) errors[PlanField.ALERT_DAYS] = FieldError.OUT_OF_RANGE
        }

        config.baselineKm?.let { km ->
            when {
                km < 0 -> errors[PlanField.BASELINE_KM] = FieldError.INVALID
                currentKm != null && km > currentKm -> errors[PlanField.BASELINE_KM] = FieldError.OUT_OF_RANGE
            }
        }
        config.baselineDate?.let { date ->
            if (date.isAfter(today)) errors[PlanField.BASELINE_DATE] = FieldError.OUT_OF_RANGE
        }

        return errors
    }
}
