package com.egrados.carlog.ui

import androidx.lifecycle.ViewModel
import com.egrados.carlog.data.alerts.PendingDestination
import com.egrados.carlog.data.alerts.PendingNavigation
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** Expone el singleton [PendingNavigation] a Compose (los Composables no lo inyectan directamente). */
@HiltViewModel
class PendingNavigationViewModel @Inject constructor(
    private val pending: PendingNavigation,
) : ViewModel() {
    val destination: StateFlow<PendingDestination?> = pending.destination
    fun consume() = pending.consume()
}
