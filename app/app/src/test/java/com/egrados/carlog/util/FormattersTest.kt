package com.egrados.carlog.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun `money formatea centimos con separador de miles y dos decimales`() {
        assertEquals("S/ 300.00", Formatters.money(30_000))
        assertEquals("S/ 1,250.05", Formatters.money(125_005))
        assertEquals("S/ 0.00", Formatters.money(0))
    }

    @Test
    fun `quantity omite ceros decimales innecesarios`() {
        assertEquals("1", Formatters.quantity(1.0))
        assertEquals("4.5", Formatters.quantity(4.5))
        assertEquals("2.25", Formatters.quantity(2.25))
        assertEquals("0", Formatters.quantity(0.0))
    }
}
