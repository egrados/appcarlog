package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.DueResult
import com.egrados.carlog.domain.model.DueStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Cálculo de vencimiento de un documento (sección 19), por fecha únicamente.
 *
 * Lógica pura, sin dependencias de Android, para poder probarla con pruebas unitarias.
 */
object DocumentDueCalculator {

    /**
     * @param isHistorical los documentos históricos y los renovados no generan alertas (sección 18.4, 19).
     * @param hasExpiry los tipos sin vencimiento (por ejemplo, tarjeta de propiedad) no generan alertas.
     * @param alertDays días de anticipación configurados (por defecto o del tipo); se usa el mayor
     * para decidir cuándo pasa a "Próximo".
     */
    fun calculate(
        expiryDate: LocalDate?,
        hasExpiry: Boolean,
        isHistorical: Boolean,
        alertDays: List<Int>,
        today: LocalDate,
    ): DueResult {
        if (!hasExpiry || isHistorical || expiryDate == null) {
            return DueResult(status = DueStatus.NOT_PERIODIC)
        }
        val remainingDays = ChronoUnit.DAYS.between(today, expiryDate)
        val daysBefore = alertDays.maxOrNull() ?: 0
        val status = when {
            remainingDays <= 0 -> DueStatus.OVERDUE
            remainingDays <= daysBefore -> DueStatus.UPCOMING
            else -> DueStatus.OK
        }
        return DueResult(status = status, nextDate = expiryDate, remainingDays = remainingDays)
    }
}
