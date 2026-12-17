package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.MaintenanceField
import com.egrados.carlog.domain.model.MaintenanceType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaintenanceValidatorTest {

    private val today = LocalDate.of(2026, 9, 21)

    private fun validate(
        type: MaintenanceType = MaintenanceType.PREVENTIVE,
        date: LocalDate = today,
        km: Int? = 130_250,
        reason: String = "",
    ) = MaintenanceValidator.validate(type, date, km, reason, today)

    @Test
    fun `un preventivo tipico es valido sin motivo`() {
        assertTrue(validate(type = MaintenanceType.PREVENTIVE).isEmpty())
    }

    @Test
    fun `un correctivo requiere motivo`() {
        val errors = validate(type = MaintenanceType.CORRECTIVE, reason = "")
        assertEquals(FieldError.REQUIRED, errors.getValue(MaintenanceField.REASON))
    }

    @Test
    fun `un correctivo con motivo en blanco tambien falla`() {
        val errors = validate(type = MaintenanceType.CORRECTIVE, reason = "   ")
        assertEquals(FieldError.REQUIRED, errors.getValue(MaintenanceField.REASON))
    }

    @Test
    fun `un correctivo con motivo es valido`() {
        assertTrue(validate(type = MaintenanceType.CORRECTIVE, reason = "Falla del alternador").isEmpty())
    }

    @Test
    fun `la fecha no puede ser futura`() {
        val errors = validate(date = today.plusDays(1))
        assertEquals(FieldError.OUT_OF_RANGE, errors.getValue(MaintenanceField.DATE))
    }

    @Test
    fun `hoy es una fecha valida`() {
        assertTrue(validate(date = today).isEmpty())
    }

    @Test
    fun `el kilometraje es obligatorio`() {
        val errors = validate(km = null)
        assertEquals(FieldError.REQUIRED, errors.getValue(MaintenanceField.KM))
    }

    @Test
    fun `el kilometraje no puede ser negativo ni exceder el maximo`() {
        assertEquals(FieldError.OUT_OF_RANGE, validate(km = -1).getValue(MaintenanceField.KM))
        assertEquals(FieldError.OUT_OF_RANGE, validate(km = VehicleValidator.MAX_KM + 1).getValue(MaintenanceField.KM))
        assertTrue(validate(km = VehicleValidator.MAX_KM).isEmpty())
    }

    @Test
    fun `varios errores se acumulan a la vez`() {
        val errors = validate(type = MaintenanceType.CORRECTIVE, date = today.plusDays(1), km = null, reason = "")
        assertEquals(3, errors.size)
    }
}
