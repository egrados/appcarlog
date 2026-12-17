package com.egrados.carlog.domain.model

/**
 * Costos de un mantenimiento (sección 13). Los importes se guardan en céntimos (`Long`)
 * para evitar los errores de redondeo de los números decimales.
 */
data class CostBreakdown(
    val laborCents: Long = 0,
    val partsCents: Long = 0,
    val otherCents: Long = 0,
) {
    init {
        require(laborCents >= 0 && partsCents >= 0 && otherCents >= 0) {
            "Los costos no pueden ser negativos"
        }
    }

    /** Total = mano de obra + repuestos + otros. */
    val totalCents: Long get() = laborCents + partsCents + otherCents
}
