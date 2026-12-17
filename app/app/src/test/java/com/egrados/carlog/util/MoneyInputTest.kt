package com.egrados.carlog.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyInputTest {

    // --- sanitize: lo que se permite mientras se teclea ---

    @Test
    fun `sanitize deja solo digitos y un punto decimal`() {
        assertEquals("180.50", MoneyInput.sanitize("180.50"))
        assertEquals("180.50", MoneyInput.sanitize("180,50")) // admite coma
        assertEquals("18050", MoneyInput.sanitize("18a0b5c0")) // letras fuera
    }

    @Test
    fun `sanitize se queda con el primer punto y descarta los demas`() {
        assertEquals("1.23", MoneyInput.sanitize("1.2.3"))
    }

    @Test
    fun `sanitize limita a 2 cifras decimales y 7 enteras`() {
        assertEquals("180.55", MoneyInput.sanitize("180.555"))
        assertEquals("1234567", MoneyInput.sanitize("12345678"))
    }

    // --- parseCents: texto ingresado -> centimos ---

    @Test
    fun `un texto vacio se trata como cero`() {
        assertEquals(0L, MoneyInput.parseCents(""))
    }

    @Test
    fun `importes enteros y decimales se convierten a centimos exactos`() {
        assertEquals(18_000L, MoneyInput.parseCents("180"))
        assertEquals(18_050L, MoneyInput.parseCents("180.5"))
        assertEquals(18_050L, MoneyInput.parseCents("180.50"))
        assertEquals(1L, MoneyInput.parseCents("0.01"))
    }

    @Test
    fun `un importe negativo no es valido`() {
        assertNull(MoneyInput.parseCents("-5"))
    }

    @Test
    fun `un texto que no es un numero no es valido`() {
        assertNull(MoneyInput.parseCents("abc"))
    }

    // --- centsToInput: para prellenar un campo con un valor sugerido ---

    @Test
    fun `centsToInput muestra siempre dos decimales`() {
        assertEquals("180.00", MoneyInput.centsToInput(18_000))
        assertEquals("0.01", MoneyInput.centsToInput(1))
        assertEquals("0.00", MoneyInput.centsToInput(0))
    }

    @Test
    fun `centsToInput y parseCents son inversas`() {
        assertEquals(12_345L, MoneyInput.parseCents(MoneyInput.centsToInput(12_345)))
    }
}
