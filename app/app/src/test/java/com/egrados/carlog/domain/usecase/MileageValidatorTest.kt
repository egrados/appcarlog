package com.egrados.carlog.domain.usecase

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class MileageValidatorTest {

    private fun reading(id: String, km: Int, date: String, at: Long = 0) =
        MileageReading(id, km, LocalDate.parse(date), Instant.ofEpochSecond(at))

    private val existing = listOf(
        reading("a", 120_000, "2026-01-10"),
        reading("b", 125_000, "2026-06-10"),
        reading("c", 130_250, "2026-09-21"),
    )

    @Test
    fun `sin lecturas previas cualquier kilometraje es valido`() {
        val r = MileageValidator.validate(emptyList(), reading("n", 5, "2026-09-21"))
        assertEquals(MileageValidation.Valid, r)
    }

    @Test
    fun `un kilometraje mayor al ultimo es valido`() {
        val r = MileageValidator.validate(existing, reading("n", 130_800, "2026-09-25"))
        assertEquals(MileageValidation.Valid, r)
    }

    @Test
    fun `un kilometraje menor a la lectura anterior se rechaza`() {
        val r = MileageValidator.validate(existing, reading("n", 130_000, "2026-09-25"))
        assertEquals(MileageValidation.TooLow(130_250), r)
    }

    @Test
    fun `un mantenimiento historico entre dos lecturas es valido`() {
        val r = MileageValidator.validate(existing, reading("n", 122_000, "2026-03-15"))
        assertEquals(MileageValidation.Valid, r)
    }

    @Test
    fun `un mantenimiento historico mayor a la lectura posterior se rechaza`() {
        val r = MileageValidator.validate(existing, reading("n", 126_000, "2026-03-15"))
        assertEquals(MileageValidation.TooHigh(125_000), r)
    }

    @Test
    fun `un mantenimiento historico menor a la lectura anterior se rechaza`() {
        val r = MileageValidator.validate(existing, reading("n", 119_000, "2026-03-15"))
        assertEquals(MileageValidation.TooLow(120_000), r)
    }

    @Test
    fun `un kilometraje anterior a todas las lecturas solo debe ser menor que la primera`() {
        assertEquals(
            MileageValidation.Valid,
            MileageValidator.validate(existing, reading("n", 100_000, "2025-12-01")),
        )
        assertEquals(
            MileageValidation.TooHigh(120_000),
            MileageValidator.validate(existing, reading("n", 121_000, "2025-12-01")),
        )
    }

    @Test
    fun `el mismo kilometraje es valido`() {
        val r = MileageValidator.validate(existing, reading("n", 130_250, "2026-09-22"))
        assertEquals(MileageValidation.Valid, r)
    }

    @Test
    fun `en la misma fecha las lecturas existentes se consideran anteriores`() {
        val r = MileageValidator.validate(existing, reading("n", 130_000, "2026-09-21", at = 10))
        assertEquals(MileageValidation.TooLow(130_250), r)
    }

    @Test
    fun `al corregir una lectura se ignora a si misma`() {
        // Corregir la lectura "c" de 130250 a 130100: sin ignorarse, chocaria consigo misma.
        val r = MileageValidator.validate(existing, reading("c", 130_100, "2026-09-21"))
        assertEquals(MileageValidation.Valid, r)
    }

    @Test
    fun `al corregir una lectura sigue respetando a las vecinas`() {
        val r = MileageValidator.validate(existing, reading("c", 124_000, "2026-09-21"))
        assertEquals(MileageValidation.TooLow(125_000), r)
    }
}
