package com.egrados.carlog.data.alerts

import android.content.Context
import com.egrados.carlog.R
import com.egrados.carlog.domain.model.DueResult
import com.egrados.carlog.util.Formatters

/** Texto de detalle de vencimiento para notificaciones (sin Compose), compartido por mantenimientos y documentos. */
internal object AlertText {
    fun dueSummary(context: Context, due: DueResult): String = when {
        due.remainingKm != null && due.remainingKm > 0 -> context.getString(R.string.plan_due_remaining_km, Formatters.km(due.remainingKm))
        due.remainingKm != null -> context.getString(R.string.plan_due_exceeded_km, Formatters.km(-due.remainingKm))
        due.remainingDays != null && due.remainingDays > 0 -> context.resources.getQuantityString(
            R.plurals.plan_due_days_left, due.remainingDays.toInt(), due.remainingDays.toInt(),
        )
        due.remainingDays != null && due.remainingDays == 0L -> context.getString(R.string.plan_due_today)
        due.remainingDays != null -> context.resources.getQuantityString(
            R.plurals.plan_due_days_ago, (-due.remainingDays).toInt(), (-due.remainingDays).toInt(),
        )
        else -> ""
    }
}
