package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.DueStatus
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertDeciderTest {

    private val now = Instant.parse("2026-09-21T12:00:00Z")

    @Test
    fun `la primera vez que entra en un estado siempre avisa`() {
        val action = AlertDecider.decide(DueStatus.UPCOMING, existing = null, now = now, pendingRepeatDays = 7)
        val notify = action as AlertAction.Notify
        assertEquals(DueStatus.UPCOMING, notify.newState.status)
        assertEquals(now, notify.newState.lastNotifiedAt)
    }

    @Test
    fun `proximo no se repite aunque pasen muchos dias`() {
        val existing = AlertState(DueStatus.UPCOMING, now.minusSeconds(60 * 60 * 24 * 30))
        val action = AlertDecider.decide(DueStatus.UPCOMING, existing, now, pendingRepeatDays = 7)
        assertEquals(AlertAction.NoOp, action)
    }

    @Test
    fun `pendiente se repite al cumplirse los dias configurados`() {
        val sevenDaysAgo = now.minusSeconds(7L * 24 * 3600)
        val existing = AlertState(DueStatus.OVERDUE, sevenDaysAgo)
        val action = AlertDecider.decide(DueStatus.OVERDUE, existing, now, pendingRepeatDays = 7)
        assertTrue(action is AlertAction.Notify)
    }

    @Test
    fun `pendiente no se repite antes de cumplirse los dias configurados`() {
        val threeDaysAgo = now.minusSeconds(3L * 24 * 3600)
        val existing = AlertState(DueStatus.OVERDUE, threeDaysAgo)
        val action = AlertDecider.decide(DueStatus.OVERDUE, existing, now, pendingRepeatDays = 7)
        assertEquals(AlertAction.NoOp, action)
    }

    @Test
    fun `pendiente no se repite si la repeticion esta desactivada`() {
        val longAgo = now.minusSeconds(100L * 24 * 3600)
        val existing = AlertState(DueStatus.OVERDUE, longAgo)
        val action = AlertDecider.decide(DueStatus.OVERDUE, existing, now, pendingRepeatDays = 0)
        assertEquals(AlertAction.NoOp, action)
    }

    @Test
    fun `pasar de proximo a pendiente avisa de nuevo (cambio de estado)`() {
        val existing = AlertState(DueStatus.UPCOMING, now.minusSeconds(60))
        val action = AlertDecider.decide(DueStatus.OVERDUE, existing, now, pendingRepeatDays = 7)
        val notify = action as AlertAction.Notify
        assertEquals(DueStatus.OVERDUE, notify.newState.status)
    }

    @Test
    fun `una alerta pospuesta no avisa hasta que pase la fecha`() {
        val existing = AlertState(DueStatus.OVERDUE, now.minusSeconds(3600), snoozedUntil = now.plusSeconds(3600))
        val action = AlertDecider.decide(DueStatus.OVERDUE, existing, now, pendingRepeatDays = 7)
        assertEquals(AlertAction.NoOp, action)
    }

    @Test
    fun `una alerta pospuesta vuelve a avisar una vez pasada la fecha si tambien toca repetir`() {
        val eightDaysAgo = now.minusSeconds(8L * 24 * 3600)
        val existing = AlertState(DueStatus.OVERDUE, eightDaysAgo, snoozedUntil = now.minusSeconds(60))
        val action = AlertDecider.decide(DueStatus.OVERDUE, existing, now, pendingRepeatDays = 7)
        assertTrue(action is AlertAction.Notify)
    }

    @Test
    fun `una alerta pospuesta que ya vencio no avisa si aun no toca repetir`() {
        val existing = AlertState(DueStatus.OVERDUE, now.minusSeconds(3600), snoozedUntil = now.minusSeconds(60))
        val action = AlertDecider.decide(DueStatus.OVERDUE, existing, now, pendingRepeatDays = 7)
        assertEquals(AlertAction.NoOp, action)
    }

    @Test
    fun `volver a un estado que no requiere atencion borra el aviso guardado`() {
        val existing = AlertState(DueStatus.OVERDUE, now.minusSeconds(60))
        assertEquals(AlertAction.Clear, AlertDecider.decide(DueStatus.OK, existing, now, pendingRepeatDays = 7))
        assertEquals(AlertAction.Clear, AlertDecider.decide(DueStatus.NO_DATA, existing, now, pendingRepeatDays = 7))
    }

    @Test
    fun `sin aviso previo, un estado que no requiere atencion no hace nada`() {
        assertEquals(AlertAction.NoOp, AlertDecider.decide(DueStatus.OK, existing = null, now = now, pendingRepeatDays = 7))
        assertEquals(AlertAction.NoOp, AlertDecider.decide(DueStatus.NOT_PERIODIC, existing = null, now = now, pendingRepeatDays = 7))
    }
}
