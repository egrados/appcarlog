package com.egrados.carlog.domain.model

/** Tipo de mantenimiento (sección 3.1 de la especificación). */
enum class MaintenanceType { PREVENTIVE, CORRECTIVE }

/** Regla de un intervalo: solo kilometraje, solo tiempo, o lo que ocurra primero. */
enum class IntervalRule { KM, TIME, FIRST }

enum class IntervalUnit { DAYS, MONTHS }

/** Estrategia de alerta por kilometraje: kilómetros restantes o porcentaje del intervalo. */
enum class KmAlertType { REMAINING, PERCENT }

/** Origen de una lectura de kilometraje. */
enum class MileageSource { MANUAL, MAINTENANCE, INITIAL }

enum class VehicleStatus { ACTIVE, SOLD }

enum class FuelType { GASOLINE, DIESEL, LPG, CNG, HYBRID, ELECTRIC }

/** Tipo de archivo adjunto: foto, PDF, imagen de QR o boleta/factura. */
enum class FileKind { PHOTO, PDF, QR, RECEIPT }
