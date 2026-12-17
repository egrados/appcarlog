package com.egrados.carlog.ui.maintenance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.MaintenanceRepository
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.GlobalMaintenanceRecord
import com.egrados.carlog.domain.model.MaintenanceType
import com.egrados.carlog.domain.model.Vehicle
import com.egrados.carlog.domain.model.VehicleStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class MaintenanceListViewModel @Inject constructor(
    private val maintenance: MaintenanceRepository,
    vehicleRepository: VehicleRepository,
) : ViewModel() {

    val vehicles: StateFlow<List<Vehicle>> = vehicleRepository.observeVehicles(VehicleStatus.ACTIVE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val selectedVehicleId = MutableStateFlow<String?>(null)
    private val selectedType = MutableStateFlow<MaintenanceType?>(null)

    val vehicleFilter: StateFlow<String?> = selectedVehicleId
    val typeFilter: StateFlow<MaintenanceType?> = selectedType

    @OptIn(ExperimentalCoroutinesApi::class)
    val records: StateFlow<List<GlobalMaintenanceRecord>> =
        combine(selectedVehicleId, selectedType) { vehicleId, type -> vehicleId to type }
            .flatMapLatest { (vehicleId, type) -> maintenance.observeAll(vehicleId, type) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setVehicleFilter(vehicleId: String?) {
        selectedVehicleId.value = vehicleId
    }

    fun setTypeFilter(type: MaintenanceType?) {
        selectedType.value = type
    }
}

/** Historial global de mantenimientos, con filtros por vehículo y por tipo (sección 21). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MaintenanceListScreen(
    onOpenDetail: (vehicleId: String, maintenanceId: String) -> Unit,
    onRegister: (vehicleId: String) -> Unit,
    viewModel: MaintenanceListViewModel = hiltViewModel(),
) {
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val vehicleFilter by viewModel.vehicleFilter.collectAsStateWithLifecycle()
    val typeFilter by viewModel.typeFilter.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()

    var showVehicleFilter by remember { mutableStateOf(false) }
    var showVehiclePickerToRegister by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(title = { Text(stringResource(R.string.nav_maintenance)) })
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    if (vehicles.size == 1) {
                        onRegister(vehicles.first().id)
                    } else {
                        showVehiclePickerToRegister = true
                    }
                },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.maintenance_register_action)) },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = vehicleFilter != null,
                    onClick = { showVehicleFilter = true },
                    label = {
                        Text(vehicles.firstOrNull { it.id == vehicleFilter }?.displayName ?: stringResource(R.string.maintenance_filter_vehicle_all))
                    },
                )
                FilterChip(
                    selected = typeFilter == MaintenanceType.PREVENTIVE,
                    onClick = {
                        viewModel.setTypeFilter(if (typeFilter == MaintenanceType.PREVENTIVE) null else MaintenanceType.PREVENTIVE)
                    },
                    label = { Text(stringResource(R.string.maintenance_type_preventive)) },
                )
                FilterChip(
                    selected = typeFilter == MaintenanceType.CORRECTIVE,
                    onClick = {
                        viewModel.setTypeFilter(if (typeFilter == MaintenanceType.CORRECTIVE) null else MaintenanceType.CORRECTIVE)
                    },
                    label = { Text(stringResource(R.string.maintenance_type_corrective)) },
                )
            }

            if (records.isEmpty()) {
                val message = if (vehicleFilter != null || typeFilter != null) {
                    R.string.maintenance_list_empty_filtered
                } else {
                    R.string.maintenance_list_empty
                }
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(message),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                ) {
                    items(records, key = { it.id }) { record ->
                        MaintenanceListRow(
                            record = record,
                            modifier = Modifier
                                .clickable { onOpenDetail(record.vehicleId, record.id) }
                                .padding(vertical = 12.dp),
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    if (showVehicleFilter) {
        VehiclePickerDialog(
            vehicles = vehicles,
            includeAllOption = true,
            onDismiss = { showVehicleFilter = false },
            onSelect = { vehicleId ->
                viewModel.setVehicleFilter(vehicleId)
                showVehicleFilter = false
            },
        )
    }

    if (showVehiclePickerToRegister) {
        VehiclePickerDialog(
            vehicles = vehicles,
            includeAllOption = false,
            onDismiss = { showVehiclePickerToRegister = false },
            onSelect = { vehicleId ->
                showVehiclePickerToRegister = false
                if (vehicleId != null) onRegister(vehicleId)
            },
        )
    }
}

@Composable
private fun VehiclePickerDialog(
    vehicles: List<Vehicle>,
    includeAllOption: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.maintenance_pick_vehicle_title)) },
        text = {
            if (vehicles.isEmpty()) {
                Text(stringResource(R.string.maintenance_no_vehicles_to_register))
            } else {
                LazyColumn {
                    if (includeAllOption) {
                        item {
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.maintenance_filter_vehicle_all)) },
                                modifier = Modifier.clickable { onSelect(null) },
                            )
                        }
                    }
                    items(vehicles, key = { it.id }) { vehicle ->
                        ListItem(
                            headlineContent = { Text(vehicle.displayName) },
                            supportingContent = { Text(vehicle.plate) },
                            modifier = Modifier.clickable { onSelect(vehicle.id) },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
