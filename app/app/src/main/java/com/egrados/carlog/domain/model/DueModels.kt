package com.egrados.carlog.domain.model

import java.time.LocalDate

/** Intervalo de tiempo de una actividad (por ejemplo, 6 meses o 90 días). */
data class TimeInterval(val value: Int, val unit: IntervalUnit)

/** Periodicidad de una actividad en el plan de un vehículo (sección 8). */
data class PlanSpec(
    val intervalKm: Int?,
    val interval: TimeInterval?,
    /** Si es null, se deduce de los intervalos definidos. */
    val rule: IntervalRule?,
)

/** Punto de referencia del cálculo: última vez que se realizó la actividad. */
data class Reference(val km: Int?, val date: LocalDate?)

/** Umbral de alerta por kilometraje (sección 16.2). */
sealed interface KmAlert {
    /** Alertar cuando falten [km] o menos. */
    data class Remaining(val km: Int) : KmAlert

    /** Alertar al consumir [percent]% del intervalo. */
    data class Percent(val percent: Int) : KmAlert
}

/** Configuración efectiva de alerta de un elemento del plan. */
data class AlertConfig(
    val km: KmAlert,
    val daysBefore: Int,
) {
    companion object {
        val DEFAULT = AlertConfig(km = KmAlert.Remaining(500), daysBefore = 15)
    }
}

/** Estado de una actividad del plan (sección 16.1). */
enum class DueStatus(val severity: Int) {
    OVERDUE(4),
    UPCOMING(3),
    OK(2),
    NO_DATA(1),
    NOT_PERIODIC(0),
}

/**
 * Resultado del cálculo de vencimiento de una actividad.
 *
 * [remainingKm] y [remainingDays] son negativos o cero cuando ya se alcanzó el vencimiento.
 */
data class DueResult(
    val status: DueStatus,
    val nextKm: Int? = null,
    val remainingKm: Int? = null,
    val nextDate: LocalDate? = null,
    val remainingDays: Long? = null,
)

/** Estado de una actividad para mostrar en el plan y el dashboard de un vehículo. */
data class PlanItemStatus(
    val planItemId: String,
    val activityId: String,
    val activityName: String,
    val due: DueResult,
    val config: PlanItemConfig,
)

/** Resumen del dashboard: cuántas actividades hay en cada estado. */
data class PlanSummary(
    val ok: Int,
    val upcoming: Int,
    val overdue: Int,
    val noData: Int,
) {
    companion object {
        fun of(statuses: List<PlanItemStatus>) = PlanSummary(
            ok = statuses.count { it.due.status == DueStatus.OK },
            upcoming = statuses.count { it.due.status == DueStatus.UPCOMING },
            overdue = statuses.count { it.due.status == DueStatus.OVERDUE },
            noData = statuses.count { it.due.status == DueStatus.NO_DATA },
        )
    }
}
