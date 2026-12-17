package com.egrados.carlog.domain.model

import java.time.LocalDate

/** Tipo de documento del maestro (sección 18.1): SOAT, revisión técnica, seguro, etc. */
data class DocumentType(
    val id: String,
    val name: String,
    val hasExpiry: Boolean,
    /** Días de anticipación de alerta configurados para este tipo; vacío usa los valores por defecto. */
    val alertDays: List<Int>,
)

/** Documento de un vehículo, con el tipo ya resuelto (sección 18.2). */
data class VehicleDocument(
    val id: String,
    val vehicleId: String,
    val documentTypeId: String,
    val documentTypeName: String,
    val hasExpiry: Boolean,
    val number: String?,
    val issueDate: LocalDate?,
    val expiryDate: LocalDate?,
    val notes: String?,
    /** true si fue renovado (sección 18.4): ya no genera alertas y se muestra solo como histórico. */
    val isHistorical: Boolean,
    val due: DueResult,
    val isSynced: Boolean,
)

/** Documento con el vehículo y su vencimiento ya resueltos, para el listado global (sección 21). */
data class GlobalDocumentRecord(
    val id: String,
    val vehicleId: String,
    val vehicleName: String,
    val documentTypeId: String,
    val documentTypeName: String,
    val number: String?,
    val expiryDate: LocalDate?,
    val isHistorical: Boolean,
    val due: DueResult,
    val isSynced: Boolean,
)

/** Datos para registrar, editar o renovar un documento (sección 18.2). */
data class DocumentInput(
    val documentTypeId: String,
    val number: String? = null,
    val issueDate: LocalDate? = null,
    val expiryDate: LocalDate? = null,
    val notes: String? = null,
)

enum class DocumentField { DOCUMENT_TYPE }

sealed interface DocumentSaveResult {
    data class Saved(val id: String) : DocumentSaveResult
    data class Invalid(val errors: Map<DocumentField, FieldError>) : DocumentSaveResult
    data object NotFound : DocumentSaveResult
}

/** Máximo de imágenes por documento (sección 18.3): suficiente para el QR y una o dos fotos más. */
const val MAX_IMAGES_PER_DOCUMENT = 3

/** Una imagen adjunta a un documento (por ejemplo, el QR del SOAT o la tarjeta de propiedad). */
data class DocumentImage(
    val id: String,
    val documentId: String,
    /** Copia local: siempre existe, así se pueda mostrar sin conexión (sección 18.3). */
    val localPath: String,
    /** true si ya se subió a Supabase Storage; si no, se reintentará en el próximo alta/edición con red. */
    val isUploaded: Boolean,
)

sealed interface DocumentImageResult {
    data class Saved(val id: String) : DocumentImageResult
    data object LimitReached : DocumentImageResult
    data object NotFound : DocumentImageResult
}
