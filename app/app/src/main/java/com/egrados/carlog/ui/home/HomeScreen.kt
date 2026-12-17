package com.egrados.carlog.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.DocumentRepository
import com.egrados.carlog.data.repository.PlanStatusRepository
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.DueResult
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.PlanItemStatus
import com.egrados.carlog.domain.model.VehicleDocument
import com.egrados.carlog.domain.model.VehicleStatus
import com.egrados.carlog.ui.components.SectionCard
import com.egrados.carlog.ui.components.SyncIndicator
import com.egrados.carlog.ui.plan.StatusColors
import com.egrados.carlog.ui.plan.StatusDot
import com.egrados.carlog.ui.plan.dueDetail
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Algo que requiere atención en Inicio (sección 20.2): una actividad de mantenimiento o un
 * documento, de cualquier vehículo activo.
 */
sealed interface AttentionItem {
    val vehicleId: String
    val vehicleName: String
    val due: DueResult

    data class Maintenance(
        override val vehicleId: String,
        override val vehicleName: String,
        val status: PlanItemStatus,
    ) : AttentionItem {
        override val due: DueResult get() = status.due
    }

    data class Document(
        override val vehicleId: String,
        override val vehicleName: String,
        val document: VehicleDocument,
    ) : AttentionItem {
        override val due: DueResult get() = document.due
    }
}

data class HomeState(
    val hasVehicles: Boolean = true,
    val items: List<AttentionItem> = emptyList(),
    val isLoading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    vehicles: VehicleRepository,
    planStatus: PlanStatusRepository,
    documents: DocumentRepository,
) : ViewModel() {

    val state: StateFlow<HomeState> = vehicles.observeVehicles(VehicleStatus.ACTIVE)
        .flatMapLatest { activeVehicles ->
            if (activeVehicles.isEmpty()) {
                flowOf(HomeState(hasVehicles = false, isLoading = false))
            } else {
                val maintenanceFlows = activeVehicles.map { vehicle ->
                    planStatus.observeStatuses(vehicle.id).map { statuses ->
                        statuses.map<PlanItemStatus, AttentionItem> {
                            AttentionItem.Maintenance(vehicle.id, vehicle.displayName, it)
                        }
                    }
                }
                val documentFlows = activeVehicles.map { vehicle ->
                    documents.observeByVehicle(vehicle.id).map { docs ->
                        docs.map<VehicleDocument, AttentionItem> {
                            AttentionItem.Document(vehicle.id, vehicle.displayName, it)
                        }
                    }
                }
                combine(maintenanceFlows + documentFlows) { arrays -> arrays.toList().flatten() }
                    .map { items -> HomeState(hasVehicles = true, items = HomeAttentionBuilder.build(items), isLoading = false) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())
}

/** Construcción pura del listado "Requiere atención" (sección 20.2), para poder probarla. */
internal object HomeAttentionBuilder {
    fun build(all: List<AttentionItem>): List<AttentionItem> = all
        .filter { it.due.status == DueStatus.OVERDUE || it.due.status == DueStatus.UPCOMING }
        // Más urgente primero; a igual estado, el que tiene menos margen (sección 20.1: "se ordenan por urgencia").
        .sortedWith(
            compareByDescending<AttentionItem> { it.due.status.severity }
                .thenBy { it.due.remainingKm ?: Int.MAX_VALUE }
                .thenBy { it.due.remainingDays ?: Long.MAX_VALUE },
        )
}

/** Pantalla de Inicio: "Requiere atención" reúne lo pendiente/próximo de todos los vehículos activos (sección 20.2). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenVehicle: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.nav_home)) },
                actions = { SyncIndicator() },
            )
        },
    ) { padding ->
        when {
            state.isLoading -> Box(modifier = Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            !state.hasVehicles -> EmptyHome(modifier = Modifier.padding(padding))
            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp),
            ) {
                item {
                    SectionCard(title = stringResource(R.string.home_attention_title)) {
                        if (state.items.isEmpty()) {
                            Text(
                                stringResource(R.string.home_attention_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            state.items.forEach { item ->
                                AttentionRow(item, onClick = { onOpenVehicle(item.vehicleId) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttentionRow(item: AttentionItem, onClick: () -> Unit) {
    val label = when (item) {
        is AttentionItem.Maintenance -> item.status.activityName
        is AttentionItem.Document -> item.document.documentTypeName
    }
    val isActive = when (item) {
        is AttentionItem.Maintenance -> item.status.config.isActive
        is AttentionItem.Document -> true
    }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(StatusColors.of(item.due.status))
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                item.vehicleName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                dueDetail(item.due, isActive),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyHome(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.DirectionsCar,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
        Text(
            text = stringResource(R.string.home_empty_vehicles),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}
