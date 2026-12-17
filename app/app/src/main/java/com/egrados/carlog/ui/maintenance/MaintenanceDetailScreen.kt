package com.egrados.carlog.ui.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.egrados.carlog.data.repository.MaintenanceRepository
import com.egrados.carlog.domain.model.MAX_IMAGES_PER_MAINTENANCE
import com.egrados.carlog.domain.model.MaintenanceDetail
import com.egrados.carlog.domain.model.MaintenanceImage
import com.egrados.carlog.domain.model.MaintenanceImageResult
import com.egrados.carlog.domain.model.MaintenanceType
import com.egrados.carlog.domain.model.PartUsage
import com.egrados.carlog.ui.components.ImageAttachmentRow
import com.egrados.carlog.ui.components.ImageAttachmentUi
import com.egrados.carlog.ui.components.ImageAttachmentViewerDialog
import com.egrados.carlog.ui.components.SectionCard
import com.egrados.carlog.ui.components.rememberImagePickerLauncher
import com.egrados.carlog.ui.vehicles.ConfirmDialog
import com.egrados.carlog.util.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MaintenanceDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val maintenance: MaintenanceRepository,
) : ViewModel() {

    private val maintenanceId: String = checkNotNull(savedStateHandle.get<String>("maintenanceId"))

    /** Snapshot state de Compose: no hace falta un StateFlow para una lectura única. */
    var detail by mutableStateOf<MaintenanceDetail?>(null)
        private set
    var isLoading by mutableStateOf(true)
        private set
    var deleted by mutableStateOf(false)
        private set
    var isAddingImage by mutableStateOf(false)
        private set
    var imageLimitReached by mutableStateOf(false)
        private set

    val images: StateFlow<List<MaintenanceImage>> = maintenance.observeImages(maintenanceId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            detail = maintenance.getDetail(maintenanceId)
            isLoading = false
        }
    }

    fun delete() {
        viewModelScope.launch {
            maintenance.delete(maintenanceId)
            deleted = true
        }
    }

    /** [bytes] ya se leyó en la UI a partir del Uri elegido (galería), fuera del ViewModel. */
    fun addImage(bytes: ByteArray, mimeType: String) {
        if (isAddingImage) return
        viewModelScope.launch {
            isAddingImage = true
            if (maintenance.addImage(maintenanceId, bytes, mimeType) is MaintenanceImageResult.LimitReached) {
                imageLimitReached = true
            }
            isAddingImage = false
        }
    }

    fun dismissImageLimitNotice() {
        imageLimitReached = false
    }

    fun deleteImage(imageId: String) {
        viewModelScope.launch { maintenance.deleteImage(imageId) }
    }
}

/** Detalle completo de un mantenimiento ya registrado (sección 14): se puede editar o eliminar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceDetailScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    viewModel: MaintenanceDetailViewModel = hiltViewModel(),
) {
    val detail = viewModel.detail
    val isLoading = viewModel.isLoading
    val images by viewModel.images.collectAsStateWithLifecycle()
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var viewerPath by remember { mutableStateOf<String?>(null) }

    val pickImage = rememberImagePickerLauncher(onPicked = viewModel::addImage)

    // Si el mantenimiento ya no existe (por ejemplo, se eliminó desde otro dispositivo), se vuelve al historial.
    LaunchedEffect(isLoading, detail == null) {
        if (!isLoading && detail == null) onBack()
    }
    LaunchedEffect(viewModel.deleted) {
        if (viewModel.deleted) onBack()
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(detail?.let { maintenanceTitle(it.type, it.serviceName, it.reason) }.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (detail != null) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
                        }
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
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
        if (isLoading || detail == null) {
            CircularProgressIndicator(modifier = Modifier.padding(padding).padding(24.dp))
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HeaderCard(detail)

            if (detail.type == MaintenanceType.CORRECTIVE) {
                SectionCard(title = stringResource(R.string.maintenance_field_reason)) {
                    Text(detail.reason.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                    detail.workDone?.let {
                        Text(
                            stringResource(R.string.maintenance_field_work_done),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Text(it, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            detail.description?.let { description ->
                SectionCard(title = stringResource(R.string.maintenance_field_description)) {
                    Text(description, style = MaterialTheme.typography.bodyLarge)
                }
            }

            SectionCard(title = stringResource(R.string.maintenance_detail_activities)) {
                if (detail.activityNames.isEmpty()) {
                    Text(
                        stringResource(R.string.maintenance_detail_no_activities),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    detail.activityNames.forEach { name -> Text("• $name", style = MaterialTheme.typography.bodyLarge) }
                }
            }

            SectionCard(title = stringResource(R.string.maintenance_section_parts)) {
                if (detail.parts.isEmpty()) {
                    Text(
                        stringResource(R.string.maintenance_detail_no_parts),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    detail.parts.forEach { PartUsageRow(it) }
                }
            }

            if (detail.placeName != null || detail.district != null) {
                SectionCard(title = stringResource(R.string.maintenance_section_place)) {
                    detail.placeName?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    detail.district?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            SectionCard(title = stringResource(R.string.maintenance_section_costs)) {
                CostRow(stringResource(R.string.maintenance_field_labor_cost), detail.cost.laborCents)
                CostRow(stringResource(R.string.maintenance_field_parts_cost), detail.cost.partsCents)
                CostRow(stringResource(R.string.maintenance_field_other_cost), detail.cost.otherCents)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                CostRow(stringResource(R.string.maintenance_cost_total), detail.cost.totalCents, emphasize = true)
            }

            SectionCard(title = stringResource(R.string.maintenance_images_section)) {
                Text(
                    stringResource(R.string.maintenance_images_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                ImageAttachmentRow(
                    images = images.map { ImageAttachmentUi(it.id, it.localPath, it.isUploaded) },
                    maxImages = MAX_IMAGES_PER_MAINTENANCE,
                    isAdding = viewModel.isAddingImage,
                    onAdd = pickImage,
                    onView = { viewerPath = it.localPath },
                    onDelete = { viewModel.deleteImage(it.id) },
                )
            }

            Text("", modifier = Modifier.padding(bottom = 24.dp))
        }
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = stringResource(R.string.maintenance_delete_title),
            message = stringResource(R.string.maintenance_delete_message),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                showDeleteDialog = false
                viewModel.delete()
            },
            onDismiss = { showDeleteDialog = false },
        )
    }

    if (viewModel.imageLimitReached) {
        ConfirmDialog(
            title = stringResource(R.string.document_images_limit_title),
            message = stringResource(R.string.maintenance_images_limit_message, MAX_IMAGES_PER_MAINTENANCE),
            confirmLabel = stringResource(R.string.action_accept),
            onConfirm = viewModel::dismissImageLimitNotice,
            onDismiss = viewModel::dismissImageLimitNotice,
        )
    }

    viewerPath?.let { path ->
        ImageAttachmentViewerDialog(localPath = path, onDismiss = { viewerPath = null })
    }
}

@Composable
private fun HeaderCard(detail: MaintenanceDetail) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(stringResource(detail.type.labelRes), style = MaterialTheme.typography.labelLarge)
            detail.serviceName?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
            }
            Text(Formatters.date(detail.date), style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 8.dp))
            Text(Formatters.km(detail.km), style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                Icon(
                    if (detail.isSynced) Icons.Outlined.CloudDone else Icons.Outlined.CloudQueue,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    stringResource(if (detail.isSynced) R.string.sync_synced else R.string.sync_item_pending),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun PartUsageRow(part: PartUsage) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(part.name, style = MaterialTheme.typography.bodyLarge)
        val details = buildList {
            part.quantity?.let { add(Formatters.quantity(it)) }
            part.unitPriceCents?.let { add(Formatters.money(it)) }
            part.brandUsed?.let { add(it) }
        }
        if (details.isNotEmpty()) {
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        part.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun CostRow(label: String, cents: Long, emphasize: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = if (emphasize) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            Formatters.money(cents),
            style = if (emphasize) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
        )
    }
}
