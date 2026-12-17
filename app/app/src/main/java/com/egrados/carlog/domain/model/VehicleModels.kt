package com.egrados.carlog.domain.model

import java.time.Instant
import java.time.LocalDate

/** Vehículo tal como lo ve la interfaz (sección 5 de la especificación). */
data class Vehicle(
    val id: String,
    val plate: String,
    val brand: String,
    val model: String,
    val year: Int?,
    val fuelType: FuelType,
    val status: VehicleStatus,
    val soldAt: LocalDate?,
    val notes: String?,
    /** Lectura de kilometraje más reciente; null si todavía no hay ninguna. */
    val currentKm: Int?,
    /** false mientras tenga cambios pendientes de enviar a Supabase. */
    val isSynced: Boolean,
) {
    val displayName: String get() = "$brand $model"
}

/** Datos que el usuario ingresa al crear o editar un vehículo. */
data class VehicleInput(
    val plate: String,
    val brand: String,
    val model: String,
    val year: Int?,
    val fuelType: FuelType,
    val notes: String?,
    /** Kilometraje actual; obligatorio al crear, no se usa al editar. */
    val initialKm: Int?,
)

enum class VehicleField { PLATE, BRAND, MODEL, YEAR, KM, NOTES }

enum class FieldError { REQUIRED, INVALID, TOO_LONG, DUPLICATE, OUT_OF_RANGE }

sealed interface VehicleSaveResult {
    data class Saved(val id: String) : VehicleSaveResult
    data class Invalid(val errors: Map<VehicleField, FieldError>) : VehicleSaveResult
    data object NotFound : VehicleSaveResult
}

/** Una lectura del historial de kilometraje de un vehículo. */
data class MileageEntry(
    val id: String,
    val km: Int,
    val date: LocalDate,
    val recordedAt: Instant,
    val source: MileageSource,
    val isSynced: Boolean,
) {
    /**
     * Las lecturas generadas por un mantenimiento se corrigen desde el mantenimiento, no desde
     * el historial de kilometraje.
     */
    val isEditable: Boolean get() = source != MileageSource.MAINTENANCE
}

sealed interface MileageResult {
    data object Saved : MileageResult

    /** El kilometraje es menor que la lectura anterior a esa fecha. */
    data class TooLow(val minKm: Int) : MileageResult

    /** El kilometraje es mayor que una lectura posterior. */
    data class TooHigh(val maxKm: Int) : MileageResult

    /** Valor no válido (negativo o fuera de rango). */
    data object Invalid : MileageResult

    /** La lectura pertenece a un mantenimiento y no se corrige desde aquí. */
    data object NotEditable : MileageResult

    data object NotFound : MileageResult
}
