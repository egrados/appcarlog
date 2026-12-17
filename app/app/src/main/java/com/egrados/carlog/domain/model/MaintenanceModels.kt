package com.egrados.carlog.domain.model

import java.time.LocalDate

/** Servicio del maestro (sección 7): plantilla de actividades para registrar rápido. */
data class Service(
    val id: String,
    val name: String,
    val description: String?,
    val type: MaintenanceType,
)

/** Repuesto del maestro (sección 12). */
data class Part(
    val id: String,
    val name: String,
    val code: String?,
    val brand: String?,
)

/** Mantenimiento ya guardado, para el historial de un vehículo (sección 14). */
data class MaintenanceRecord(
    val id: String,
    val vehicleId: String,
    val type: MaintenanceType,
    val serviceName: String?,
    val reason: String?,
    val date: LocalDate,
    val km: Int,
    val cost: CostBreakdown,
    val placeName: String?,
    val isSynced: Boolean,
)

/** Mantenimiento con el vehículo ya resuelto, para el historial global (sección 21). */
data class GlobalMaintenanceRecord(
    val id: String,
    val vehicleId: String,
    val vehicleName: String,
    val type: MaintenanceType,
    val serviceName: String?,
    val reason: String?,
    val date: LocalDate,
    val km: Int,
    val cost: CostBreakdown,
    val placeName: String?,
    val isSynced: Boolean,
)

/** Un repuesto utilizado en un mantenimiento ya guardado, con su detalle opcional (sección 12.1). */
data class PartUsage(
    val name: String,
    val quantity: Double? = null,
    val unitPriceCents: Long? = null,
    val brandUsed: String? = null,
    val notes: String? = null,
) {
    /** Subtotal sugerido cuando se registraron cantidad y precio unitario. */
    val subtotalCents: Long? get() = unitPriceCents?.let { price -> quantity?.let { qty -> Math.round(qty * price) } }
}

/** Mantenimiento con todos sus datos, para la pantalla de detalle (sección 14). */
data class MaintenanceDetail(
    val id: String,
    val vehicleId: String,
    val type: MaintenanceType,
    val serviceName: String?,
    val date: LocalDate,
    val km: Int,
    val description: String?,
    val reason: String?,
    val workDone: String?,
    val placeName: String?,
    val district: String?,
    val cost: CostBreakdown,
    val activityNames: List<String>,
    val parts: List<PartUsage>,
    val isSynced: Boolean,
)

/** Un repuesto agregado al formulario, con su detalle opcional (sección 12.1). */
data class PartInput(
    val name: String,
    val quantity: Double? = null,
    val unitPriceCents: Long? = null,
    val brandUsed: String? = null,
    val notes: String? = null,
)

/** Una actividad marcada como realizada, para precargar el formulario al editar. */
data class MaintenanceEditActivity(
    val id: String,
    val name: String,
    /** true si forma parte de la plantilla del servicio elegido. */
    val fromTemplate: Boolean,
)

/** Datos de un mantenimiento ya guardado, para precargar el formulario al editar (sección 9). */
data class MaintenanceEditData(
    val id: String,
    val type: MaintenanceType,
    val service: Service?,
    val date: LocalDate,
    val km: Int,
    val description: String?,
    val reason: String?,
    val workDone: String?,
    val activities: List<MaintenanceEditActivity>,
    val parts: List<PartInput>,
    val placeName: String?,
    val district: String?,
    val laborCostCents: Long,
    val partsCostCents: Long,
    val otherCostCents: Long,
)

/** Datos para registrar un mantenimiento (sección 9). */
data class MaintenanceInput(
    val type: MaintenanceType,
    val serviceId: String?,
    val date: LocalDate,
    val km: Int?,
    val description: String? = null,
    val reason: String? = null,
    val workDone: String? = null,
    /** Solo las actividades marcadas como realizadas (sección 10, regla importante). */
    val activityIds: Set<String> = emptySet(),
    val parts: List<PartInput> = emptyList(),
    val placeName: String? = null,
    val district: String? = null,
    val laborCostCents: Long = 0,
    val partsCostCents: Long = 0,
    val otherCostCents: Long = 0,
)

enum class MaintenanceField { DATE, KM, REASON }

/** Máximo de imágenes por mantenimiento (boletas/fotos, sección 9): mismo criterio que documentos. */
const val MAX_IMAGES_PER_MAINTENANCE = 3

/** Una imagen adjunta a un mantenimiento (por ejemplo, la boleta o foto de un repuesto). */
data class MaintenanceImage(
    val id: String,
    val maintenanceId: String,
    /** Copia local: siempre existe, así se pueda ver sin conexión. */
    val localPath: String,
    /** true si ya se subió a Supabase Storage; si no, se reintentará en el próximo alta con red. */
    val isUploaded: Boolean,
)

sealed interface MaintenanceImageResult {
    data class Saved(val id: String) : MaintenanceImageResult
    data object LimitReached : MaintenanceImageResult
    data object NotFound : MaintenanceImageResult
}

sealed interface MaintenanceSaveResult {
    data class Saved(val id: String) : MaintenanceSaveResult
    data class Invalid(val errors: Map<MaintenanceField, FieldError>) : MaintenanceSaveResult

    /** El kilometraje es menor que la lectura anterior a esa fecha (sección 5). */
    data class KmTooLow(val minKm: Int) : MaintenanceSaveResult

    /** El kilometraje es mayor que una lectura posterior a esa fecha. */
    data class KmTooHigh(val maxKm: Int) : MaintenanceSaveResult

    data object NotFound : MaintenanceSaveResult
}
