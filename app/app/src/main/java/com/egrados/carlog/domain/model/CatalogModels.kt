package com.egrados.carlog.domain.model

/** Servicio del maestro con su detalle completo, para administrarlo en Configuración (sección 21). */
data class ServiceCatalogItem(
    val id: String,
    val name: String,
    val description: String?,
    val type: MaintenanceType,
    val isActive: Boolean,
    /** Actividades de la plantilla, en su orden configurado (sección 7). */
    val activityIds: List<String>,
)

/** Repuesto del maestro con su detalle completo, para administrarlo en Configuración. */
data class PartCatalogItem(
    val id: String,
    val name: String,
    val code: String?,
    val brand: String?,
    val description: String?,
    val isActive: Boolean,
)

/** Tipo de documento con su detalle completo, para administrarlo en Configuración. */
data class DocumentTypeCatalogItem(
    val id: String,
    val name: String,
    val hasExpiry: Boolean,
    /** Días de anticipación de las alertas, sin parsear (por ejemplo "30,15,7,1"). */
    val alertDays: String,
    val isActive: Boolean,
)

data class ActivityInput(
    val name: String,
    val description: String? = null,
    val defaultIntervalKm: Int? = null,
    val defaultInterval: TimeInterval? = null,
    val defaultRule: IntervalRule? = null,
    val isActive: Boolean = true,
)

data class ServiceInput(
    val name: String,
    val description: String? = null,
    val type: MaintenanceType,
    val activityIds: List<String> = emptyList(),
    val isActive: Boolean = true,
)

data class PartCatalogInput(
    val name: String,
    val code: String? = null,
    val brand: String? = null,
    val description: String? = null,
    val isActive: Boolean = true,
)

data class DocumentTypeInput(
    val name: String,
    val hasExpiry: Boolean,
    val alertDays: String = "",
    val isActive: Boolean = true,
)

/** Resultado de guardar en cualquiera de los catálogos del maestro (sección 21): validación mínima, solo el nombre. */
sealed interface CatalogSaveResult {
    data class Saved(val id: String) : CatalogSaveResult
    data object NameRequired : CatalogSaveResult
    data object NotFound : CatalogSaveResult
}
