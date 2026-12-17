package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.AlertConfig
import com.egrados.carlog.domain.model.DueResult
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.KmAlert
import com.egrados.carlog.domain.model.PlanSpec
import com.egrados.carlog.domain.model.Reference
import com.egrados.carlog.domain.model.TimeInterval
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Cálculo de vencimientos por actividad (sección 15 de la especificación).
 *
 * Es lógica pura, sin dependencias de Android, para poder probarla con pruebas unitarias.
 */
object DueCalculator {

    /**
     * Elige la referencia del cálculo (sección 15.1): la última ejecución registrada
     * (la más reciente por fecha y kilometraje). Si no hay ejecuciones, se usa el punto de
     * partida del plan. Si tampoco existe, no hay referencia.
     */
    fun latestReference(executions: List<Reference>, baseline: Reference?): Reference? {
        val latest = executions.maxWithOrNull(
            compareBy<Reference>({ it.date ?: LocalDate.MIN }, { it.km ?: Int.MIN_VALUE }),
        )
        if (latest != null) return latest
        return baseline?.takeIf { it.km != null || it.date != null }
    }

    /** Suma un intervalo de tiempo a una fecha. Los meses usan calendario (31 ene + 1 mes = 28/29 feb). */
    fun addInterval(date: LocalDate, interval: TimeInterval): LocalDate = when (interval.unit) {
        IntervalUnit.DAYS -> date.plusDays(interval.value.toLong())
        IntervalUnit.MONTHS -> date.plusMonths(interval.value.toLong())
    }

    fun calculate(
        plan: PlanSpec,
        reference: Reference?,
        currentKm: Int?,
        today: LocalDate,
        alert: AlertConfig = AlertConfig.DEFAULT,
    ): DueResult {
        val kmInterval = plan.intervalKm?.takeIf { it > 0 && usesKm(plan) }
        val timeInterval = plan.interval?.takeIf { it.value > 0 && usesTime(plan) }

        // Sin intervalo: actividad no periódica, no genera estados ni alertas (sección 15.6).
        if (kmInterval == null && timeInterval == null) {
            return DueResult(status = DueStatus.NOT_PERIODIC)
        }

        var nextKm: Int? = null
        var remainingKm: Int? = null
        var nextDate: LocalDate? = null
        var remainingDays: Long? = null
        val statuses = mutableListOf<DueStatus>()

        if (kmInterval != null && reference?.km != null) {
            nextKm = reference.km + kmInterval
            if (currentKm != null) {
                remainingKm = nextKm - currentKm
                statuses += classifyKm(kmInterval, remainingKm, alert.km)
            }
        }

        if (timeInterval != null && reference?.date != null) {
            nextDate = addInterval(reference.date, timeInterval)
            remainingDays = ChronoUnit.DAYS.between(today, nextDate)
            statuses += classifyTime(remainingDays, alert.daysBefore)
        }

        // Con varios criterios, el estado es el más urgente de los que se pueden calcular.
        val status = statuses.maxByOrNull { it.severity } ?: DueStatus.NO_DATA
        return DueResult(status, nextKm, remainingKm, nextDate, remainingDays)
    }

    private fun usesKm(plan: PlanSpec) = plan.rule != IntervalRule.TIME

    private fun usesTime(plan: PlanSpec) = plan.rule != IntervalRule.KM

    private fun classifyKm(intervalKm: Int, remainingKm: Int, alert: KmAlert): DueStatus {
        if (remainingKm <= 0) return DueStatus.OVERDUE
        val upcoming = when (alert) {
            is KmAlert.Remaining -> remainingKm <= alert.km
            is KmAlert.Percent -> {
                val consumed = (intervalKm - remainingKm).toLong()
                consumed * 100 >= alert.percent.toLong() * intervalKm
            }
        }
        return if (upcoming) DueStatus.UPCOMING else DueStatus.OK
    }

    private fun classifyTime(remainingDays: Long, daysBefore: Int): DueStatus = when {
        remainingDays <= 0 -> DueStatus.OVERDUE
        remainingDays <= daysBefore -> DueStatus.UPCOMING
        else -> DueStatus.OK
    }
}
