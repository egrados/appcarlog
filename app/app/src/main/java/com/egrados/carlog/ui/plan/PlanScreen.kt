package com.egrados.carlog.ui.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.PlanRepository
import com.egrados.carlog.data.repository.PlanStatusRepository
import com.egrados.carlog.domain.model.Activity
import com.egrados.carlog.domain.model.PlanItemStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlanUiState(
    val items: List<PlanItemStatus> = emptyList(),
    val addable: List<Activity> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class PlanViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    planStatus: PlanStatusRepository,
    private val plan: PlanRepository,
) : ViewModel() {

    private val vehicleId: String = checkNotNull(savedStateHandle.get<String>("id"))

    val state: StateFlow<PlanUiState> = combine(
        planStatus.observePlan(vehicleId),
        plan.observeAddableActivities(vehicleId),
    ) { items, addable -> PlanUiState(items, addable, isLoading = false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlanUiState())

    fun createFromDefaults(activityIds: Set<String>, startFromToday: Boolean) {
        viewModelScope.launch { plan.createFromDefaults(vehicleId, activityIds, startFromToday) }
    }

    fun setActive(item: PlanItemStatus, active: Boolean) {
        viewModelScope.launch { plan.updateItem(item.planItemId, item.config.copy(isActive = active)) }
    }
}

/** Plan de mantenimiento de un vehículo: qué actividades se controlan y en qué estado están. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(
    onBack: () -> Unit,
    onOpenItem: (itemId: String) -> Unit,
    onAddActivity: (activityId: String) -> Unit,
    viewModel: PlanViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showDefaultsDialog by remember { mutableStateOf(false) }
    var showPickDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.plan_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        floatingActionButton = {
            if (state.addable.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showPickDialog = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.plan_add_activity)) },
                )
            }
        },
    ) { padding ->
        when {
            state.isLoading -> Unit
            state.items.isEmpty() -> EmptyPlan(
                canCreate = state.addable.isNotEmpty(),
                onCreateDefaults = { showDefaultsDialog = true },
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(state.items, key = { it.planItemId }) { item ->
                    PlanItemCard(item = item, onClick = { onOpenItem(item.planItemId) }, onToggle = { viewModel.setActive(item, it) })
                }
                if (state.addable.isNotEmpty()) {
                    item {
                        OutlinedButton(onClick = { showDefaultsDialog = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.plan_create_defaults))
                        }
                    }
                }
            }
        }
    }

    if (showDefaultsDialog) {
        DefaultsDialog(
            activities = state.addable,
            onDismiss = { showDefaultsDialog = false },
            onConfirm = { ids, startToday ->
                showDefaultsDialog = false
                viewModel.createFromDefaults(ids, startToday)
            },
        )
    }
    if (showPickDialog) {
        PickActivityDialog(
            activities = state.addable,
            onDismiss = { showPickDialog = false },
            onPick = {
                showPickDialog = false
                onAddActivity(it.id)
            },
        )
    }
}

@Composable
private fun EmptyPlan(canCreate: Boolean, onCreateDefaults: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.plan_empty_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.plan_empty_message),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
        if (canCreate) {
            Button(onClick = onCreateDefaults) { Text(stringResource(R.string.plan_create_defaults)) }
        } else {
            Text(stringResource(R.string.plan_defaults_none_available), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PlanItemCard(item: PlanItemStatus, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val color = StatusColors.of(item.due.status)
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.activityName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = intervalSummary(item.config),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.config.isActive) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        StatusDot(color)
                        Text(
                            text = statusLabel(item.due.status),
                            style = MaterialTheme.typography.labelLarge,
                            color = color,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                    val detail = dueDetail(item.due, item.config.isActive)
                    if (detail.isNotEmpty()) {
                        Text(detail, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
                    }
                } else {
                    Text(
                        stringResource(R.string.plan_inactive),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            Switch(checked = item.config.isActive, onCheckedChange = onToggle)
        }
    }
}

/** Elige varias actividades para crear el plan con sus valores sugeridos. */
@Composable
private fun DefaultsDialog(
    activities: List<Activity>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>, Boolean) -> Unit,
) {
    // Se preseleccionan las actividades que tienen intervalo sugerido.
    val selected = remember(activities) { activities.filter { it.hasDefaultInterval }.map { it.id }.toMutableStateList() }
    var startToday by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.plan_defaults_title)) },
        text = {
            Column {
                Text(stringResource(R.string.plan_defaults_message), style = MaterialTheme.typography.bodyMedium)
                LazyColumn(modifier = Modifier.weight(1f, fill = false).padding(top = 8.dp)) {
                    items(activities, key = { it.id }) { activity ->
                        val checked = activity.id in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (checked) selected.remove(activity.id) else selected.add(activity.id) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(activity.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = defaultIntervalSummary(activity),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.plan_defaults_start_today), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.plan_defaults_start_today_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = startToday, onCheckedChange = { startToday = it }, modifier = Modifier.padding(start = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty(), onClick = { onConfirm(selected.toSet(), startToday) }) {
                Text(stringResource(R.string.plan_defaults_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun PickActivityDialog(activities: List<Activity>, onDismiss: () -> Unit, onPick: (Activity) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.plan_pick_activity_title)) },
        text = {
            LazyColumn {
                items(activities, key = { it.id }) { activity ->
                    ListItem(
                        headlineContent = { Text(activity.name) },
                        supportingContent = { Text(defaultIntervalSummary(activity)) },
                        modifier = Modifier.clickable { onPick(activity) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Resumen del intervalo sugerido de una actividad del maestro. */
@Composable
private fun defaultIntervalSummary(activity: Activity): String = intervalSummary(
    com.egrados.carlog.domain.model.PlanItemConfig(
        intervalKm = activity.defaultIntervalKm,
        interval = activity.defaultInterval,
        rule = activity.defaultRule,
    ),
)
