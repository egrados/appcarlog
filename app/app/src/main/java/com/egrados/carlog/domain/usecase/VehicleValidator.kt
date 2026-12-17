package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.VehicleField
import com.egrados.carlog.domain.model.VehicleInput

/** Reglas de validación de los datos de un vehículo (sección 5). */
object VehicleValidator {

    const val MAX_TEXT_LENGTH = 40
    const val MAX_NOTES_LENGTH = 500
    const val MIN_YEAR = 1900
    const val MAX_KM = 9_999_999

    private val plateRegex = Regex("^[A-Z0-9][A-Z0-9-]{2,9}$")

    /** Mayúsculas y sin espacios: "abc 123" y "ABC123" cuentan como la misma placa que "ABC-123" solo si se escribe igual. */
    fun normalizePlate(raw: String): String = raw.trim().uppercase().replace(" ", "")

    /**
     * @param otherPlates placas de los demás vehículos del usuario, para evitar duplicados.
     * @param requireKm true al crear (el kilometraje actual es obligatorio), false al editar.
     */
    fun validate(
        input: VehicleInput,
        otherPlates: Collection<String>,
        requireKm: Boolean,
        currentYear: Int,
    ): Map<VehicleField, FieldError> {
        val errors = linkedMapOf<VehicleField, FieldError>()

        val plate = normalizePlate(input.plate)
        when {
            plate.isEmpty() -> errors[VehicleField.PLATE] = FieldError.REQUIRED
            !plateRegex.matches(plate) -> errors[VehicleField.PLATE] = FieldError.INVALID
            otherPlates.any { normalizePlate(it) == plate } -> errors[VehicleField.PLATE] = FieldError.DUPLICATE
        }

        validateText(input.brand, VehicleField.BRAND, errors)
        validateText(input.model, VehicleField.MODEL, errors)

        input.year?.let { year ->
            if (year !in MIN_YEAR..(currentYear + 1)) errors[VehicleField.YEAR] = FieldError.OUT_OF_RANGE
        }

        if (requireKm) {
            val km = input.initialKm
            when {
                km == null -> errors[VehicleField.KM] = FieldError.REQUIRED
                km < 0 -> errors[VehicleField.KM] = FieldError.INVALID
                km > MAX_KM -> errors[VehicleField.KM] = FieldError.OUT_OF_RANGE
            }
        }

        if ((input.notes?.length ?: 0) > MAX_NOTES_LENGTH) errors[VehicleField.NOTES] = FieldError.TOO_LONG

        return errors
    }

    private fun validateText(
        raw: String,
        field: VehicleField,
        errors: MutableMap<VehicleField, FieldError>,
    ) {
        val text = raw.trim()
        when {
            text.isEmpty() -> errors[field] = FieldError.REQUIRED
            text.length > MAX_TEXT_LENGTH -> errors[field] = FieldError.TOO_LONG
        }
    }

    /** Validación de un kilometraje ingresado manualmente. */
    fun isValidKm(km: Int): Boolean = km in 0..MAX_KM
}
