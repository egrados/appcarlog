package com.egrados.carlog.data.alerts

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Un destino pendiente de abrir al tocar una notificación (secciones 16.5 y 17): el detalle de un
 * vehículo, o la lista de vehículos para el recordatorio de kilometraje (aplica a todos).
 */
sealed interface PendingDestination {
    data class VehicleDetail(val vehicleId: String) : PendingDestination
    data object VehicleList : PendingDestination
}

/**
 * Puente entre `MainActivity` (que recibe el intent de la notificación) y la navegación de Compose.
 * Es un singleton en vez de pasar el intent directamente porque `onNewIntent` puede llegar antes
 * de que el `NavController` exista.
 */
@Singleton
class PendingNavigation @Inject constructor() {
    private val _destination = MutableStateFlow<PendingDestination?>(null)
    val destination: StateFlow<PendingDestination?> = _destination.asStateFlow()

    fun open(destination: PendingDestination) {
        _destination.value = destination
    }

    /** Se llama tras navegar, para no repetir la navegación en una recomposición posterior. */
    fun consume() {
        _destination.value = null
    }
}
