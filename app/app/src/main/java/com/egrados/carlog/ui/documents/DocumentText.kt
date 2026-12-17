package com.egrados.carlog.ui.documents

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.egrados.carlog.R
import com.egrados.carlog.domain.model.DueResult
import com.egrados.carlog.domain.model.DueStatus

/** Etiqueta del estado de vencimiento de un documento (sección 19). */
@Composable
fun documentStatusLabel(status: DueStatus): String = when (status) {
    DueStatus.OK -> stringResource(R.string.document_status_ok)
    DueStatus.UPCOMING -> stringResource(R.string.document_status_upcoming)
    DueStatus.OVERDUE -> stringResource(R.string.document_status_overdue)
    DueStatus.NO_DATA, DueStatus.NOT_PERIODIC -> stringResource(R.string.document_status_no_expiry)
}

/** "Vence en 15 días", "Vence hoy", "Vencido hace 3 días"; vacío si el tipo no vence. */
@Composable
fun documentExpiryDetail(due: DueResult): String {
    val days = due.remainingDays ?: return ""
    val n = days.toInt()
    return when {
        days > 0 -> pluralStringResource(R.plurals.plan_due_days_left, n, n)
        days == 0L -> stringResource(R.string.plan_due_today)
        else -> pluralStringResource(R.plurals.plan_due_days_ago, -n, -n)
    }
}

/** "SOAT · Nº 12345" o solo "SOAT" si no se registró número. */
fun documentTitle(typeName: String, number: String?): String =
    if (number.isNullOrBlank()) typeName else "$typeName · Nº $number"
