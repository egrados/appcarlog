package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.FuelType
import com.egrados.carlog.domain.model.VehicleField
import com.egrados.carlog.domain.model.VehicleInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleValidatorTest {

    private fun input(
        plate: String = "ABC-123",
        brand: String = "Hyundai",
        model: String = "Refine",
        year: Int? = 2015,
        km: Int? = 130_250,
        notes: String? = null,
    ) = VehicleInput(plate, brand, model, year, FuelType.DIESEL, notes, km)

    private fun validate(
        input: VehicleInput,
        others: List<String> = emptyList(),
        requireKm: Boolean = true,
    ) = VehicleValidator.validate(input, others, requireKm, currentYear = 2026)

    @Test
    fun `datos correctos no tienen errores`() {
        assertTrue(validate(input()).isEmpty())
    }

    @Test
    fun `la placa se normaliza a mayusculas y sin espacios`() {
        assertEquals("ABC-123", VehicleValidator.normalizePlate("  abc-123 "))
        assertEquals("ABC123", VehicleValidator.normalizePlate("abc 123"))
    }

    @Test
    fun `la placa es obligatoria`() {
        assertEquals(FieldError.REQUIRED, validate(input(plate = "  ")).getValue(VehicleField.PLATE))
    }

    @Test
    fun `formatos de placa validos`() {
        listOf("ABC-123", "A1B-234", "ABC123", "1234-AB", "AB1").forEach {
            assertTrue("$it debería ser válida", VehicleField.PLATE !in validate(input(plate = it)))
        }
    }

    @Test
    fun `formatos de placa invalidos`() {
        listOf("A", "AB", "ABC_123", "ABC-123-XYZ-9", "-ABC123", "ABC*123").forEach {
            assertEquals("$it debería ser inválida", FieldError.INVALID, validate(input(plate = it))[VehicleField.PLATE])
        }
    }

    @Test
    fun `una placa repetida se rechaza sin importar mayusculas ni espacios`() {
        val errors = validate(input(plate = "abc-123"), others = listOf("XYZ-456", "ABC-123"))
        assertEquals(FieldError.DUPLICATE, errors.getValue(VehicleField.PLATE))
    }

    @Test
    fun `marca y modelo son obligatorios y tienen largo maximo`() {
        val errors = validate(input(brand = " ", model = "x".repeat(41)))
        assertEquals(FieldError.REQUIRED, errors.getValue(VehicleField.BRAND))
        assertEquals(FieldError.TOO_LONG, errors.getValue(VehicleField.MODEL))
    }

    @Test
    fun `el anio es opcional pero debe estar en rango`() {
        assertTrue(VehicleField.YEAR !in validate(input(year = null)))
        assertTrue(VehicleField.YEAR !in validate(input(year = 2027))) // el año siguiente se permite
        assertEquals(FieldError.OUT_OF_RANGE, validate(input(year = 2028)).getValue(VehicleField.YEAR))
        assertEquals(FieldError.OUT_OF_RANGE, validate(input(year = 1899)).getValue(VehicleField.YEAR))
    }

    @Test
    fun `el kilometraje es obligatorio al crear y no al editar`() {
        assertEquals(FieldError.REQUIRED, validate(input(km = null)).getValue(VehicleField.KM))
        assertTrue(VehicleField.KM !in validate(input(km = null), requireKm = false))
    }

    @Test
    fun `el kilometraje no puede ser negativo ni exagerado`() {
        assertEquals(FieldError.INVALID, validate(input(km = -1)).getValue(VehicleField.KM))
        assertEquals(FieldError.OUT_OF_RANGE, validate(input(km = 10_000_000)).getValue(VehicleField.KM))
        assertTrue(VehicleField.KM !in validate(input(km = 0)))
    }

    @Test
    fun `las observaciones tienen largo maximo`() {
        assertEquals(
            FieldError.TOO_LONG,
            validate(input(notes = "x".repeat(501))).getValue(VehicleField.NOTES),
        )
    }

    @Test
    fun `se reportan todos los errores a la vez`() {
        val errors = validate(input(plate = "", brand = "", model = "", km = null))
        assertEquals(setOf(VehicleField.PLATE, VehicleField.BRAND, VehicleField.MODEL, VehicleField.KM), errors.keys)
    }
}
