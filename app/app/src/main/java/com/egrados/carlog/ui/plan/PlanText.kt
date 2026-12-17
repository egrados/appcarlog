package com.egrados.carlog.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.egrados.carlog.R
import com.egrados.carlog.domain.model.DueResult
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.PlanField
import com.egrados.carlog.domain.model.PlanItemConfig
import com.egrados.carlog.domain.model.TimeInterval
import com.egrados.carlog.util.Formatters

/** Colores de los estados de mantenimiento (sección 20): verde, ámbar, rojo y gris. */
object StatusColors {
    val Ok = Color(0xFF2E7D32)
    val Upcoming = Color(0xFFB26A00)

    @Composable
    fun of(status: DueStatus): Color = when (status) {
        DueStatus.OK -> Ok
        DueStatus.UPCOMING -> Upcoming
        DueStatus.OVERDUE -> MaterialTheme.colorScheme.error
        DueStatus.NO_DATA, DueStatus.NOT_PERIODIC -> MaterialTheme.colorScheme.outline
    }
}

/** Punto de color que acompaña a un estado. */
@Composable
fun StatusDot(color: Color, size: Dp = 10.dp, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(size).background(color, CircleShape))
}

@Composable
fun statusLabel(status: DueStatus): String = when (status) {
    DueStatus.OK -> stringResource(R.string.plan_status_ok)
    DueStatus.UPCOMING -> stringResource(R.string.plan_status_upcoming)
    DueStatus.OVERDUE -> stringResource(R.string.plan_status_overdue)
    DueStatus.NO_DATA -> stringResource(R.string.plan_status_no_data)
    DueStatus.NOT_PERIODIC -> stringResource(R.string.plan_no_interval)
}

@Composable
private fun timeIntervalText(interval: TimeInterval): String = when (interval.unit) {
    IntervalUnit.MONTHS -> pluralStringResource(R.plurals.interval_months, interval.value, interval.value)
    IntervalUnit.DAYS -> pluralStringResource(R.plurals.interval_days, interval.value, interval.value)
}

/** "Cada 5,000 km o 6 meses (lo que ocurra primero)", "Cada 12 meses", "Sin intervalo"... */
@Composable
fun intervalSummary(config: PlanItemConfig): String {
    val km = config.intervalKm?.takeIf { config.rule != IntervalRule.TIME }
    val time = config.interval?.takeIf { config.rule != IntervalRule.KM }
    val kmText = km?.let { Formatters.km(it) }
    val timeText = time?.let { timeIntervalText(it) }
    return when {
        kmText != null && timeText != null -> stringResource(R.string.plan_every_first, kmText, timeText)
        kmText != null -> stringResource(R.string.plan_every, kmText)
        timeText != null -> stringResource(R.string.plan_every, timeText)
        else -> stringResource(R.string.plan_no_interval)
    }
}

/** Detalle del vencimiento: "Faltan 2,500 km · Faltan 80 días", "Superado por 500 km"... */
@Composable
fun dueDetail(due: DueResult, isActive: Boolean): String {
    if (!isActive) return stringResource(R.string.plan_inactive)
    val parts = mutableListOf<String>()
    when (due.status) {
        DueStatus.NO_DATA -> parts += stringResource(R.string.plan_due_no_data_hint)
        DueStatus.NOT_PERIODIC -> Unit
        else -> {
            due.remainingKm?.let { km ->
                parts += if (km > 0) {
                    stringResource(R.string.plan_due_remaining_km, Formatters.km(km))
                } else {
                    stringResource(R.string.plan_due_exceeded_km, Formatters.km(-km))
                }
            }
            due.remainingDays?.let { days ->
                val n = days.toInt()
                parts += when {
                    days > 0 -> pluralStringResource(R.plurals.plan_due_days_left, n, n)
                    days == 0L -> stringResource(R.string.plan_due_today)
                    else -> pluralStringResource(R.plurals.plan_due_days_ago, -n, -n)
                }
            }
        }
    }
    return parts.joinToString(" · ")
}

/** Texto de un error de validación del formulario del plan. */
@Composable
fun planErrorText(field: PlanField, error: FieldError): String = when {
    field == PlanField.BASELINE_KM && error == FieldError.OUT_OF_RANGE -> stringResource(R.string.plan_error_baseline_km_high)
    field == PlanField.BASELINE_DATE && error == FieldError.OUT_OF_RANGE -> stringResource(R.string.plan_error_baseline_date_future)
    error == FieldError.REQUIRED -> stringResource(R.string.plan_error_interval_needed)
    error == FieldError.OUT_OF_RANGE -> stringResource(R.string.error_out_of_range)
    else -> stringResource(R.string.error_invalid)
}
