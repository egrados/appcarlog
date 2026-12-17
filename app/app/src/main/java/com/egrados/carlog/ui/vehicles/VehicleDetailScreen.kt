package com.egrados.carlog.ui.vehicles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.DocumentRepository
import com.egrados.carlog.data.repository.MaintenanceRepository
import com.egrados.carlog.data.repository.MileageRepository
import com.egrados.carlog.data.repository.PlanStatusRepository
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.MaintenanceRecord
import com.egrados.carlog.domain.model.MileageEntry
import com.egrados.carlog.domain.model.MileageResult
import com.egrados.carlog.domain.model.PlanItemStatus
import com.egrados.carlog.domain.model.PlanSummary
import com.egrados.carlog.domain.model.Vehicle
import com.egrados.carlog.domain.model.VehicleDocument
import com.egrados.carlog.domain.model.VehicleStatus
import com.egrados.carlog.ui.components.SectionCard
import com.egrados.carlog.ui.documents.DocumentListRow
import com.egrados.carlog.ui.maintenance.MaintenanceListRow
import com.egrados.carlog.ui.plan.StatusColors
import com.egrados.carlog.ui.plan.StatusDot
import com.egrados.carlog.ui.plan.dueDetail
import com.egrados.carlog.util.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VehicleDetailState(
    val vehicle: Vehicle? = null,
    val readings: List<MileageEntry> = emptyList(),
    val plan: List<PlanItemStatus> = emptyList(),
    val maintenances: List<MaintenanceRecord> = emptyList(),
    val documents: List<VehicleDocument> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class VehicleDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val vehicles: VehicleRepository,
    private val mileage: MileageRepository,
    planStatus: PlanStatusRepository,
    maintenance: MaintenanceRepository,
    documents: DocumentRepository,
) : ViewModel() {

    private val vehicleId: String = checkNotNull(savedStateHandle.get<String>("id"))

    val state: StateFlow<VehicleDetailState> = combine(
        vehicles.observeVehicle(vehicleId),
        mileage.observeReadings(vehicleId),
        planStatus.observeStatuses(vehicleId),
        maintenance.observeByVehicle(vehicleId),
        documents.observeByVehicle(vehicleId),
    ) { vehicle, readings, plan, maintenances, docs -> VehicleDetailState(vehicle, readings, plan, maintenances, docs, isLoading = false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VehicleDetailState())

    suspend fun addReading(km: Int): MileageResult = mileage.addReading(vehicleId, km)

    fun setSold(sold: Boolean) {
        viewModelScope.launch { vehicles.setSold(vehicleId, sold) }
    }

    fun delete() {
        viewModelScope.launch { vehicles.delete(vehicleId) }
    }
}

private const val PREVIEW_READINGS = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleDetailScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenMileageHistory: (String) -> Unit,
    onOpenPlan: (String) -> Unit,
    onRegisterMaintenance: (String) -> Unit,
    onOpenMaintenanceHistory: (String) -> Unit,
    onOpenMaintenanceDetail: (vehicleId: String, maintenanceId: String) -> Unit,
    onRegisterDocument: (String) -> Unit,
    onOpenDocumentDetail: (vehicleId: String, documentId: String) -> Unit,
    viewModel: VehicleDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val vehicle = state.vehicle

    // Si el vehículo se elimina (o ya no existe), se vuelve a la lista.
    LaunchedEffect(state.isLoading, vehicle == null) {
        if (!state.isLoading && vehicle == null) onBack()
    }

    var showKmDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showSoldDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(vehicle?.displayName.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (vehicle != null) {
                        IconButton(onClick = { onEdit(vehicle.id) }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                        }
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (vehicle.status == VehicleStatus.ACTIVE) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.vehicle_mark_sold)) },
                                    onClick = {
                                        showMenu = false
                                        showSoldDialog = true
                                    },
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.vehicle_reactivate)) },
                                    onClick = {
                                        showMenu = false
                                        viewModel.setSold(false)
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete)) },
                                onClick = {
                                    showMenu = false
                                    showDeleteDialog = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (vehicle == null) return@Scaffold
        LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { SummaryCard(vehicle) }
            item {
                Button(onClick = { showKmDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.vehicle_update_km), modifier = Modifier.padding(start = 8.dp))
                }
            }
            item {
                SectionCard(title = stringResource(R.string.vehicle_section_km_history)) {
                    if (state.readings.isEmpty()) {
                        Text(stringResource(R.string.vehicle_no_readings), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        state.readings.take(PREVIEW_READINGS).forEach { MileageRow(it) }
                        TextButton(onClick = { onOpenMileageHistory(vehicle.id) }) {
                            Text(stringResource(R.string.action_view_history))
                        }
                    }
                }
            }
            item { PlanSummaryCard(plan = state.plan, onOpen = { onOpenPlan(vehicle.id) }) }
            item {
                Button(onClick = { onRegisterMaintenance(vehicle.id) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.maintenance_register_action), modifier = Modifier.padding(start = 8.dp))
                }
            }
            item {
                MaintenanceSummaryCard(
                    maintenances = state.maintenances,
                    onOpenHistory = { onOpenMaintenanceHistory(vehicle.id) },
                    onOpenDetail = { maintenanceId -> onOpenMaintenanceDetail(vehicle.id, maintenanceId) },
                )
            }
            item {
                Button(onClick = { onRegisterDocument(vehicle.id) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.document_register_action), modifier = Modifier.padding(start = 8.dp))
                }
            }
            item {
                DocumentSummaryCard(
                    documents = state.documents,
                    onOpenDetail = { documentId -> onOpenDocumentDetail(vehicle.id, documentId) },
                )
            }
        }
    }

    if (showKmDialog) {
        KmInputDialog(
            title = stringResource(R.string.km_dialog_update_title),
            initialKm = vehicle?.currentKm,
            onDismiss = { showKmDialog = false },
            onConfirm = viewModel::addReading,
        )
    }
    if (showDeleteDialog) {
        ConfirmDialog(
            title = stringResource(R.string.vehicle_delete_title),
            message = stringResource(R.string.vehicle_delete_message),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                showDeleteDialog = false
                viewModel.delete()
            },
            onDismiss = { showDeleteDialog = false },
        )
    }
    if (showSoldDialog) {
        ConfirmDialog(
            title = stringResource(R.string.vehicle_sold_title),
            message = stringResource(R.string.vehicle_sold_message),
            confirmLabel = stringResource(R.string.vehicle_mark_sold),
            onConfirm = {
                showSoldDialog = false
                viewModel.setSold(true)
            },
            onDismiss = { showSoldDialog = false },
        )
    }
}

/** Resumen del plan de mantenimiento: cuántas actividades hay en cada estado y las más urgentes. */
@Composable
private fun PlanSummaryCard(plan: List<PlanItemStatus>, onOpen: () -> Unit) {
    SectionCard(title = stringResource(R.string.vehicle_section_plan)) {
        if (plan.isEmpty()) {
            Text(
                stringResource(R.string.plan_summary_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onOpen) { Text(stringResource(R.string.plan_configure)) }
            return@SectionCard
        }

        val summary = PlanSummary.of(plan)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            SummaryCount(DueStatus.OK, summary.ok)
            SummaryCount(DueStatus.UPCOMING, summary.upcoming)
            SummaryCount(DueStatus.OVERDUE, summary.overdue)
            SummaryCount(DueStatus.NO_DATA, summary.noData)
        }
        // Las actividades con algo que atender (pendientes y próximas), las más urgentes primero.
        val attention = plan.filter { it.due.status == DueStatus.OVERDUE || it.due.status == DueStatus.UPCOMING }
        attention.take(3).forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(StatusColors.of(item.due.status))
                Column(modifier = Modifier.padding(start = 10.dp)) {
                    Text(item.activityName, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        dueDetail(item.due, item.config.isActive),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (attention.size > 3) {
            Text(
                stringResource(R.string.plan_summary_more, attention.size - 3),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onOpen) { Text(stringResource(R.string.plan_view_full)) }
    }
}

private const val PREVIEW_MAINTENANCES = 3

/** Vista previa del historial de mantenimientos (sección 14): los más recientes de este vehículo. */
@Composable
private fun MaintenanceSummaryCard(
    maintenances: List<MaintenanceRecord>,
    onOpenHistory: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    SectionCard(title = stringResource(R.string.vehicle_section_maintenance)) {
        if (maintenances.isEmpty()) {
            Text(stringResource(R.string.vehicle_no_maintenance), style = MaterialTheme.typography.bodyMedium)
        } else {
            maintenances.take(PREVIEW_MAINTENANCES).forEach { record ->
                MaintenanceListRow(
                    record = record,
                    modifier = Modifier.clickable { onOpenDetail(record.id) }.padding(vertical = 4.dp),
                )
            }
            TextButton(onClick = onOpenHistory) { Text(stringResource(R.string.action_view_history)) }
        }
    }
}

/** Vista previa de los documentos vigentes del vehículo (sección 18). */
@Composable
private fun DocumentSummaryCard(documents: List<VehicleDocument>, onOpenDetail: (String) -> Unit) {
    SectionCard(title = stringResource(R.string.vehicle_section_documents)) {
        if (documents.isEmpty()) {
            Text(stringResource(R.string.document_vehicle_summary_empty), style = MaterialTheme.typography.bodyMedium)
        } else {
            documents.forEach { document ->
                DocumentListRow(
                    document = document,
                    modifier = Modifier.clickable { onOpenDetail(document.id) }.padding(vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SummaryCount(status: DueStatus, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(StatusColors.of(status))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun SummaryCard(vehicle: Vehicle) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                text = listOfNotNull(vehicle.plate, vehicle.year?.toString(), stringResource(vehicle.fuelType.labelRes))
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.vehicle_detail_km),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                text = Formatters.km(vehicle.currentKm),
                style = MaterialTheme.typography.displaySmall,
            )
            vehicle.soldAt?.let {
                Text(
                    text = stringResource(R.string.vehicle_sold_on, Formatters.date(it)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            vehicle.notes?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
fun MileageRow(entry: MileageEntry, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(Formatters.km(entry.km), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "${Formatters.date(entry.date)} · ${stringResource(entry.source.labelRes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!entry.isSynced) {
            Icon(
                Icons.Outlined.CloudQueue,
                contentDescription = stringResource(R.string.sync_item_pending),
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
