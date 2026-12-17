package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.KmAlert
import com.egrados.carlog.domain.model.PlanField
import com.egrados.carlog.domain.model.PlanItemConfig
import com.egrados.carlog.domain.model.TimeInterval
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanValidatorTest {

    private val today = LocalDate.of(2026, 9, 21)

    private fun validate(config: PlanItemConfig, currentKm: Int? = 130_250) =
        PlanValidator.validate(config, currentKm, today)

    @Test
    fun `una configuracion tipica es valida`() {
        val config = PlanItemConfig(
            intervalKm = 5_000,
            interval = TimeInterval(6, IntervalUnit.MONTHS),
            rule = IntervalRule.FIRST,
            baselineKm = 125_000,
            baselineDate = LocalDate.of(2026, 6, 10),
        )
        assertTrue(validate(config).isEmpty())
    }

    @Test
    fun `una actividad sin intervalo es valida (no periodica)`() {
        assertTrue(validate(PlanItemConfig()).isEmpty())
    }

    @Test
    fun `los intervalos deben ser positivos y razonables`() {
        assertEquals(FieldError.INVALID, validate(PlanItemConfig(intervalKm = 0)).getValue(PlanField.INTERVAL_KM))
        assertEquals(FieldError.INVALID, validate(PlanItemConfig(intervalKm = -5)).getValue(PlanField.INTERVAL_KM))
        assertEquals(FieldError.OUT_OF_RANGE, validate(PlanItemConfig(intervalKm = 2_000_000)).getValue(PlanField.INTERVAL_KM))
        assertEquals(
            FieldError.INVALID,
            validate(PlanItemConfig(interval = TimeInterval(0, IntervalUnit.MONTHS))).getValue(PlanField.INTERVAL_TIME),
        )
        assertEquals(
            FieldError.OUT_OF_RANGE,
            validate(PlanItemConfig(interval = TimeInterval(121, IntervalUnit.MONTHS))).getValue(PlanField.INTERVAL_TIME),
        )
        assertTrue(PlanField.INTERVAL_TIME !in validate(PlanItemConfig(interval = TimeInterval(3_650, IntervalUnit.DAYS))))
    }

    @Test
    fun `la regla exige el intervalo que necesita`() {
        assertEquals(FieldError.REQUIRED, validate(PlanItemConfig(rule = IntervalRule.KM)).getValue(PlanField.INTERVAL_KM))
        assertEquals(FieldError.REQUIRED, validate(PlanItemConfig(rule = IntervalRule.TIME)).getValue(PlanField.INTERVAL_TIME))
        assertEquals(FieldError.REQUIRED, validate(PlanItemConfig(rule = IntervalRule.FIRST)).getValue(PlanField.RULE))
        // Con un solo intervalo, "lo que ocurra primero" equivale a ese intervalo.
        assertTrue(validate(PlanItemConfig(intervalKm = 5_000, rule = IntervalRule.FIRST)).isEmpty())
    }

    @Test
    fun `las alertas propias tienen limites`() {
        assertEquals(FieldError.OUT_OF_RANGE, validate(PlanItemConfig(alertKm = KmAlert.Percent(0))).getValue(PlanField.ALERT_KM))
        assertEquals(FieldError.OUT_OF_RANGE, validate(PlanItemConfig(alertKm = KmAlert.Percent(101))).getValue(PlanField.ALERT_KM))
        assertEquals(FieldError.OUT_OF_RANGE, validate(PlanItemConfig(alertKm = KmAlert.Remaining(0))).getValue(PlanField.ALERT_KM))
        assertEquals(FieldError.OUT_OF_RANGE, validate(PlanItemConfig(alertDaysBefore = -1)).getValue(PlanField.ALERT_DAYS))
        assertTrue(validate(PlanItemConfig(alertKm = KmAlert.Percent(90), alertDaysBefore = 0)).isEmpty())
    }

    @Test
    fun `el punto de partida no puede estar en el futuro ni superar el kilometraje actual`() {
        assertEquals(
            FieldError.OUT_OF_RANGE,
            validate(PlanItemConfig(baselineKm = 131_000)).getValue(PlanField.BASELINE_KM),
        )
        assertEquals(FieldError.INVALID, validate(PlanItemConfig(baselineKm = -1)).getValue(PlanField.BASELINE_KM))
        assertEquals(
            FieldError.OUT_OF_RANGE,
            validate(PlanItemConfig(baselineDate = today.plusDays(1))).getValue(PlanField.BASELINE_DATE),
        )
        assertTrue(validate(PlanItemConfig(baselineDate = today)).isEmpty())
        assertTrue(validate(PlanItemConfig(baselineKm = 130_250)).isEmpty())
    }

    @Test
    fun `sin kilometraje actual conocido no se compara el punto de partida`() {
        assertTrue(validate(PlanItemConfig(baselineKm = 999_999), currentKm = null).isEmpty())
    }
}
