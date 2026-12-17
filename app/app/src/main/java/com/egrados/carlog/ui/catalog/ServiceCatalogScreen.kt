package com.egrados.carlog.ui.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import com.egrados.carlog.data.repository.CatalogRepository
import com.egrados.carlog.domain.model.Activity
import com.egrados.carlog.domain.model.MaintenanceType
import com.egrados.carlog.domain.model.ServiceCatalogItem
import com.egrados.carlog.domain.model.ServiceInput
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ServiceCatalogViewModel @Inject constructor(private val catalog: CatalogRepository) : ViewModel() {

    val services: StateFlow<List<ServiceCatalogItem>> = catalog.observeServices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activities: StateFlow<List<Activity>> = catalog.observeActivities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(id: String?, input: ServiceInput) {
        viewModelScope.launch {
            if (id != null) catalog.updateService(id, input) else catalog.addService(input)
        }
    }
}

/** Administración del maestro de servicios/plantillas (sección 7 y 21). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceCatalogScreen(onBack: () -> Unit, viewModel: ServiceCatalogViewModel = hiltViewModel()) {
    val services by viewModel.services.collectAsStateWithLifecycle()
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<ServiceCatalogItem?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.settings_catalog_services)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAdd = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.catalog_add_action)) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        ) {
            items(services, key = { it.id }) { service ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { editing = service }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(service.name, style = MaterialTheme.typography.bodyLarge)
                        val typeLabel = stringResource(if (service.type == MaintenanceType.PREVENTIVE) R.string.maintenance_type_preventive else R.string.maintenance_type_corrective)
                        val activityCount = pluralStringResourceCompat(service.activityIds.size)
                        Text(
                            "$typeLabel · $activityCount",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = service.isActive, onCheckedChange = { viewModel.save(service.id, service.toInput().copy(isActive = it)) })
                }
                HorizontalDivider()
            }
        }
    }

    if (showAdd) {
        ServiceFormDialog(initial = null, activities = activities, onDismiss = { showAdd = false }, onSave = { input -> viewModel.save(null, input) })
    }
    editing?.let { service ->
        ServiceFormDialog(
            initial = service, activities = activities, onDismiss = { editing = null },
            onSave = { input -> viewModel.save(service.id, input) },
        )
    }
}

@Composable
private fun pluralStringResourceCompat(count: Int): String =
    if (count == 1) stringResource(R.string.catalog_service_activity_count_one) else stringResource(R.string.catalog_service_activity_count_other, count)

private fun ServiceCatalogItem.toInput() = ServiceInput(name = name, description = description, type = type, activityIds = activityIds, isActive = isActive)

@Composable
private fun ServiceFormDialog(
    initial: ServiceCatalogItem?,
    activities: List<Activity>,
    onDismiss: () -> Unit,
    onSave: (ServiceInput) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var type by remember { mutableStateOf(initial?.type ?: MaintenanceType.PREVENTIVE) }
    var isActive by remember { mutableStateOf(initial?.isActive ?: true) }
    var selected by remember { mutableStateOf<List<String>>(initial?.activityIds ?: emptyList()) }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.catalog_add_service_title else R.string.catalog_edit_service_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80); nameError = false },
                    label = { Text(stringResource(R.string.catalog_field_name)) },
                    singleLine = true,
                    isError = nameError,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == MaintenanceType.PREVENTIVE, onClick = { type = MaintenanceType.PREVENTIVE }, label = { Text(stringResource(R.string.maintenance_type_preventive)) })
                    FilterChip(selected = type == MaintenanceType.CORRECTIVE, onClick = { type = MaintenanceType.CORRECTIVE }, label = { Text(stringResource(R.string.maintenance_type_corrective)) })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.catalog_field_active), modifier = Modifier.weight(1f))
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
                Text(stringResource(R.string.catalog_service_activities_label), style = MaterialTheme.typography.labelLarge)
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(activities, key = { it.id }) { activity ->
                        val checked = selected.contains(activity.id)
                        ListItem(
                            headlineContent = { Text(activity.name) },
                            leadingContent = {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        selected = if (isChecked) selected + activity.id else selected - activity.id
                                    },
                                )
                            },
                            modifier = Modifier.clickable {
                                selected = if (checked) selected - activity.id else selected + activity.id
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isBlank()) {
                        nameError = true
                        return@TextButton
                    }
                    onSave(ServiceInput(name = name, type = type, activityIds = selected, isActive = isActive))
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
