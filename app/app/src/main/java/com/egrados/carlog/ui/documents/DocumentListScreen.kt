package com.egrados.carlog.ui.documents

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
import com.egrados.carlog.data.repository.DocumentRepository
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.DocumentType
import com.egrados.carlog.domain.model.GlobalDocumentRecord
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
import kotlinx.coroutines.launch

@HiltViewModel
class DocumentListViewModel @Inject constructor(
    private val documents: DocumentRepository,
    vehicleRepository: VehicleRepository,
) : ViewModel() {

    val vehicles: StateFlow<List<Vehicle>> = vehicleRepository.observeVehicles(VehicleStatus.ACTIVE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val selectedVehicleId = MutableStateFlow<String?>(null)
    private val selectedTypeId = MutableStateFlow<String?>(null)
    private val showHistorical = MutableStateFlow(false)

    val vehicleFilter: StateFlow<String?> = selectedVehicleId
    val typeFilter: StateFlow<String?> = selectedTypeId
    val historicalFilter: StateFlow<Boolean> = showHistorical

    var documentTypes: List<DocumentType> = emptyList()
        private set

    init {
        viewModelScope.launch { documentTypes = documents.getDocumentTypes() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val records: StateFlow<List<GlobalDocumentRecord>> =
        combine(selectedVehicleId, selectedTypeId, showHistorical) { v, t, h -> Triple(v, t, h) }
            .flatMapLatest { (v, t, h) -> documents.observeAll(v, t, h) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setVehicleFilter(vehicleId: String?) {
        selectedVehicleId.value = vehicleId
    }

    fun setTypeFilter(typeId: String?) {
        selectedTypeId.value = typeId
    }

    fun setShowHistorical(show: Boolean) {
        showHistorical.value = show
    }
}

/** Historial global de documentos, con filtros por vehículo y por tipo (sección 21). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DocumentListScreen(
    onOpenDetail: (vehicleId: String, documentId: String) -> Unit,
    onRegister: (vehicleId: String) -> Unit,
    viewModel: DocumentListViewModel = hiltViewModel(),
) {
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val vehicleFilter by viewModel.vehicleFilter.collectAsStateWithLifecycle()
    val typeFilter by viewModel.typeFilter.collectAsStateWithLifecycle()
    val showHistorical by viewModel.historicalFilter.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()
    val types = viewModel.documentTypes

    var showVehicleFilter by remember { mutableStateOf(false) }
    var showTypeFilter by remember { mutableStateOf(false) }
    var showVehiclePickerToRegister by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(title = { Text(stringResource(R.string.nav_documents)) })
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
                text = { Text(stringResource(R.string.document_register_action)) },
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
                        Text(vehicles.firstOrNull { it.id == vehicleFilter }?.displayName ?: stringResource(R.string.document_filter_vehicle_all))
                    },
                )
                FilterChip(
                    selected = typeFilter != null,
                    onClick = { showTypeFilter = true },
                    label = {
                        Text(types.firstOrNull { it.id == typeFilter }?.name ?: stringResource(R.string.document_filter_type_all))
                    },
                )
                FilterChip(
                    selected = showHistorical,
                    onClick = { viewModel.setShowHistorical(!showHistorical) },
                    label = { Text(stringResource(R.string.document_filter_historical)) },
                )
            }

            if (records.isEmpty()) {
                val message = if (vehicleFilter != null || typeFilter != null || showHistorical) {
                    R.string.document_list_empty_filtered
                } else {
                    R.string.document_list_empty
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
                        DocumentListRow(
                            document = record,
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

    if (showTypeFilter) {
        AlertDialog(
            onDismissRequest = { showTypeFilter = false },
            title = { Text(stringResource(R.string.document_pick_type_title)) },
            text = {
                LazyColumn {
                    item {
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.document_filter_type_all)) },
                            modifier = Modifier.clickable {
                                viewModel.setTypeFilter(null)
                                showTypeFilter = false
                            },
                        )
                    }
                    items(types, key = { it.id }) { type ->
                        ListItem(
                            headlineContent = { Text(type.name) },
                            modifier = Modifier.clickable {
                                viewModel.setTypeFilter(type.id)
                                showTypeFilter = false
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showTypeFilter = false }) { Text(stringResource(R.string.action_cancel)) } },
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
        title = { Text(stringResource(R.string.document_pick_vehicle_title)) },
        text = {
            if (vehicles.isEmpty()) {
                Text(stringResource(R.string.document_no_vehicles_to_register))
            } else {
                LazyColumn {
                    if (includeAllOption) {
                        item {
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.document_filter_vehicle_all)) },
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
