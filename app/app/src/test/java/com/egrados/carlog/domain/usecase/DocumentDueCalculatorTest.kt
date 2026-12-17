package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.DueStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentDueCalculatorTest {

    private val today = LocalDate.of(2026, 9, 22)
    private val alertDays = listOf(30, 15, 7, 1)

    @Test
    fun `un tipo sin vencimiento nunca genera estado`() {
        val result = DocumentDueCalculator.calculate(
            expiryDate = today.minusDays(10), hasExpiry = false, isHistorical = false, alertDays = alertDays, today = today,
        )
        assertEquals(DueStatus.NOT_PERIODIC, result.status)
    }

    @Test
    fun `un documento historico no genera estado aunque este vencido`() {
        val result = DocumentDueCalculator.calculate(
            expiryDate = today.minusDays(10), hasExpiry = true, isHistorical = true, alertDays = alertDays, today = today,
        )
        assertEquals(DueStatus.NOT_PERIODIC, result.status)
    }

    @Test
    fun `sin fecha de vencimiento registrada no genera estado`() {
        val result = DocumentDueCalculator.calculate(
            expiryDate = null, hasExpiry = true, isHistorical = false, alertDays = alertDays, today = today,
        )
        assertEquals(DueStatus.NOT_PERIODIC, result.status)
    }

    @Test
    fun `fuera del umbral de alerta esta OK`() {
        val result = DocumentDueCalculator.calculate(
            expiryDate = today.plusDays(60), hasExpiry = true, isHistorical = false, alertDays = alertDays, today = today,
        )
        assertEquals(DueStatus.OK, result.status)
        assertEquals(60L, result.remainingDays)
    }

    @Test
    fun `dentro del umbral mayor de alerta esta Proximo`() {
        val result = DocumentDueCalculator.calculate(
            expiryDate = today.plusDays(20), hasExpiry = true, isHistorical = false, alertDays = alertDays, today = today,
        )
        assertEquals(DueStatus.UPCOMING, result.status)
    }

    @Test
    fun `vencido hoy mismo esta Pendiente`() {
        val result = DocumentDueCalculator.calculate(
            expiryDate = today, hasExpiry = true, isHistorical = false, alertDays = alertDays, today = today,
        )
        assertEquals(DueStatus.OVERDUE, result.status)
    }

    @Test
    fun `vencido hace dias sigue Pendiente`() {
        val result = DocumentDueCalculator.calculate(
            expiryDate = today.minusDays(5), hasExpiry = true, isHistorical = false, alertDays = alertDays, today = today,
        )
        assertEquals(DueStatus.OVERDUE, result.status)
    }

    @Test
    fun `sin dias de anticipacion configurados nunca avisa Proximo, solo Pendiente al vencer`() {
        val soon = DocumentDueCalculator.calculate(
            expiryDate = today.plusDays(1), hasExpiry = true, isHistorical = false, alertDays = emptyList(), today = today,
        )
        assertEquals(DueStatus.OK, soon.status)

        val overdue = DocumentDueCalculator.calculate(
            expiryDate = today, hasExpiry = true, isHistorical = false, alertDays = emptyList(), today = today,
        )
        assertEquals(DueStatus.OVERDUE, overdue.status)
    }
}
