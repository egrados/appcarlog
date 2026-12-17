package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.DueStatus
import java.time.Duration
import java.time.Instant

/** El último aviso enviado por un elemento del plan, tal como se guarda localmente (sección 16.5). */
data class AlertState(
    val status: DueStatus,
    val lastNotifiedAt: Instant,
    val snoozedUntil: Instant? = null,
)

sealed interface AlertAction {
    /** Hay que avisar y guardar este nuevo estado. */
    data class Notify(val newState: AlertState) : AlertAction

    /** Ya no requiere atención: se borra el estado guardado (si había) para reiniciar el ciclo. */
    data object Clear : AlertAction

    data object NoOp : AlertAction
}

/**
 * Decide si corresponde avisar por un elemento del plan (sección 16.5):
 * - "Próximo" se avisa una sola vez, al entrar en ese estado.
 * - "Pendiente" se avisa al entrar en ese estado y se repite cada cierto número de días configurable.
 * - Una alerta pospuesta no vuelve a avisar hasta que pase la fecha de postergación.
 * - No se envían avisos duplicados para el mismo estado.
 */
object AlertDecider {

    fun decide(
        status: DueStatus,
        existing: AlertState?,
        now: Instant,
        pendingRepeatDays: Int,
    ): AlertAction {
        if (status != DueStatus.OVERDUE && status != DueStatus.UPCOMING) {
            return if (existing != null) AlertAction.Clear else AlertAction.NoOp
        }
        if (existing?.snoozedUntil != null && now.isBefore(existing.snoozedUntil)) {
            return AlertAction.NoOp
        }
        return when {
            // Cambió de estado (o es la primera vez): se avisa.
            existing == null || existing.status != status -> AlertAction.Notify(AlertState(status, now))
            // "Próximo" solo se avisa una vez por entrada al estado.
            status == DueStatus.UPCOMING -> AlertAction.NoOp
            // "Pendiente" se repite cada [pendingRepeatDays] días; 0 o menos lo desactiva.
            pendingRepeatDays <= 0 -> AlertAction.NoOp
            Duration.between(existing.lastNotifiedAt, now).toDays() >= pendingRepeatDays ->
                AlertAction.Notify(AlertState(status, now))
            else -> AlertAction.NoOp
        }
    }
}
