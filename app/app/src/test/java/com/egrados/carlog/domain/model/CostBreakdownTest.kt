package com.egrados.carlog.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class CostBreakdownTest {

    @Test
    fun `el total es mano de obra mas repuestos mas otros`() {
        // Ejemplo de la especificación: 100 + 180 + 20 = 300 soles.
        val cost = CostBreakdown(laborCents = 10_000, partsCents = 18_000, otherCents = 2_000)
        assertEquals(30_000L, cost.totalCents)
    }

    @Test
    fun `los costos pueden ser cero`() {
        assertEquals(0L, CostBreakdown().totalCents)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `un costo negativo no es valido`() {
        CostBreakdown(laborCents = -1)
    }
}
