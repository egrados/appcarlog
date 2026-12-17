package com.egrados.carlog.domain.usecase

import java.time.Instant
import java.time.LocalDate

/** Lectura de kilometraje de un vehículo. */
data class MileageReading(
    val id: String,
    val km: Int,
    val date: LocalDate,
    val recordedAt: Instant,
)

sealed interface MileageValidation {
    data object Valid : MileageValidation

    /** El kilometraje es menor que la lectura anterior a esa fecha. */
    data class TooLow(val minKm: Int) : MileageValidation

    /** El kilometraje es mayor que la lectura posterior a esa fecha. */
    data class TooHigh(val maxKm: Int) : MileageValidation
}

/**
 * Validación cronológica del kilometraje (sección 5): no puede ser menor que la lectura
 * anterior ni mayor que la posterior. Permite registrar mantenimientos pasados sin
 * romper la regla, e impide que el kilometraje actual retroceda por error.
 */
object MileageValidator {

    /**
     * @param existing lecturas ya registradas del vehículo.
     * @param candidate lectura que se quiere registrar. Si ya existe (corrección), se ignora
     * la lectura con el mismo [MileageReading.id] al comparar.
     */
    fun validate(existing: List<MileageReading>, candidate: MileageReading): MileageValidation {
        val others = existing.filter { it.id != candidate.id }

        // En la misma fecha, las lecturas ya registradas se consideran anteriores a la nueva.
        val previous = others
            .filter { it.date <= candidate.date }
            .maxWithOrNull(compareBy({ it.date }, { it.recordedAt }))
        val next = others
            .filter { it.date > candidate.date }
            .minWithOrNull(compareBy({ it.date }, { it.recordedAt }))

        if (previous != null && candidate.km < previous.km) {
            return MileageValidation.TooLow(previous.km)
        }
        if (next != null && candidate.km > next.km) {
            return MileageValidation.TooHigh(next.km)
        }
        return MileageValidation.Valid
    }
}
