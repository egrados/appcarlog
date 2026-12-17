package com.egrados.carlog.domain.usecase

import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.MaintenanceField
import com.egrados.carlog.domain.model.MaintenanceType
import java.time.LocalDate

/** Reglas de validación de un registro de mantenimiento (secciones 9 a 11). */
object MaintenanceValidator {

    /**
     * @param reason motivo de la intervención; solo es obligatorio en los correctivos (sección 11).
     * @param today fecha actual (el mantenimiento no puede ser futuro).
     */
    fun validate(type: MaintenanceType, date: LocalDate, km: Int?, reason: String, today: LocalDate): Map<MaintenanceField, FieldError> {
        val errors = linkedMapOf<MaintenanceField, FieldError>()

        if (date.isAfter(today)) errors[MaintenanceField.DATE] = FieldError.OUT_OF_RANGE

        when {
            km == null -> errors[MaintenanceField.KM] = FieldError.REQUIRED
            km < 0 || km > VehicleValidator.MAX_KM -> errors[MaintenanceField.KM] = FieldError.OUT_OF_RANGE
        }

        if (type == MaintenanceType.CORRECTIVE && reason.isBlank()) {
            errors[MaintenanceField.REASON] = FieldError.REQUIRED
        }

        return errors
    }
}
