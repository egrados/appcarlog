package com.egrados.carlog.ui.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.CatalogRepository
import com.egrados.carlog.domain.model.Activity
import com.egrados.carlog.domain.model.ActivityInput
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.TimeInterval
import com.egrados.carlog.util.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ActivityCatalogViewModel @Inject constructor(private val catalog: CatalogRepository) : ViewModel() {

    val activities: StateFlow<List<Activity>> = catalog.observeActivities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(id: String?, input: ActivityInput) {
        viewModelScope.launch {
            if (id != null) catalog.updateActivity(id, input) else catalog.addActivity(input)
        }
    }
}

/** Administración del maestro de actividades (sección 6 y 21). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityCatalogScreen(onBack: () -> Unit, viewModel: ActivityCatalogViewModel = hiltViewModel()) {
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Activity?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.settings_catalog_activities)) },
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
            items(activities, key = { it.id }) { activity ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { editing = activity }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activity.name, style = MaterialTheme.typography.bodyLarge)
                        val summary = activityIntervalSummary(activity)
                        if (summary != null) {
                            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = activity.isActive,
                        onCheckedChange = { viewModel.save(activity.id, activity.toInput().copy(isActive = it)) },
                    )
                }
                HorizontalDivider()
            }
        }
    }

    if (showAdd) {
        ActivityFormDialog(initial = null, onDismiss = { showAdd = false }, onSave = { input -> viewModel.save(null, input) })
    }
    editing?.let { activity ->
        ActivityFormDialog(
            initial = activity,
            onDismiss = { editing = null },
            onSave = { input -> viewModel.save(activity.id, input) },
        )
    }
}

@Composable
private fun activityIntervalSummary(activity: Activity): String? {
    val parts = buildList {
        activity.defaultIntervalKm?.let { add(Formatters.km(it)) }
        activity.defaultInterval?.let {
            val unit = if (it.unit == IntervalUnit.MONTHS) stringResource(R.string.plan_unit_months) else stringResource(R.string.plan_unit_days)
            add("${it.value} $unit")
        }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private fun Activity.toInput() = ActivityInput(
    name = name, description = description, defaultIntervalKm = defaultIntervalKm, defaultInterval = defaultInterval,
    defaultRule = defaultRule, isActive = isActive,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityFormDialog(initial: Activity?, onDismiss: () -> Unit, onSave: (ActivityInput) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var km by remember { mutableStateOf(initial?.defaultIntervalKm?.toString().orEmpty()) }
    var timeValue by remember { mutableStateOf(initial?.defaultInterval?.value?.toString().orEmpty()) }
    var timeUnit by remember { mutableStateOf(initial?.defaultInterval?.unit ?: IntervalUnit.MONTHS) }
    var rule by remember { mutableStateOf(initial?.defaultRule) }
    var isActive by remember { mutableStateOf(initial?.isActive ?: true) }
    var nameError by remember { mutableStateOf(false) }

    val hasBoth = km.toIntOrNull() != null && timeValue.toIntOrNull() != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.catalog_add_activity_title else R.string.catalog_edit_activity_title)) },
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
                OutlinedTextField(
                    value = km,
                    onValueChange = { km = it.filter(Char::isDigit).take(6) },
                    label = { Text(stringResource(R.string.plan_field_interval_km)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = timeValue,
                    onValueChange = { timeValue = it.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(R.string.plan_field_interval_time)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = timeUnit == IntervalUnit.DAYS, onClick = { timeUnit = IntervalUnit.DAYS }, label = { Text(stringResource(R.string.plan_unit_days)) })
                    FilterChip(selected = timeUnit == IntervalUnit.MONTHS, onClick = { timeUnit = IntervalUnit.MONTHS }, label = { Text(stringResource(R.string.plan_unit_months)) })
                }
                if (hasBoth) {
                    Text(stringResource(R.string.plan_rule_title), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = rule == IntervalRule.FIRST, onClick = { rule = IntervalRule.FIRST }, label = { Text(stringResource(R.string.plan_rule_first)) }, modifier = Modifier.padding(bottom = 4.dp))
                        FilterChip(selected = rule == IntervalRule.KM, onClick = { rule = IntervalRule.KM }, label = { Text(stringResource(R.string.plan_rule_km)) }, modifier = Modifier.padding(bottom = 4.dp))
                        FilterChip(selected = rule == IntervalRule.TIME, onClick = { rule = IntervalRule.TIME }, label = { Text(stringResource(R.string.plan_rule_time)) }, modifier = Modifier.padding(bottom = 4.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.catalog_field_active), modifier = Modifier.weight(1f))
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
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
                    onSave(
                        ActivityInput(
                            name = name,
                            defaultIntervalKm = km.toIntOrNull(),
                            defaultInterval = timeValue.toIntOrNull()?.let { TimeInterval(it, timeUnit) },
                            defaultRule = if (hasBoth) rule else null,
                            isActive = isActive,
                        ),
                    )
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
