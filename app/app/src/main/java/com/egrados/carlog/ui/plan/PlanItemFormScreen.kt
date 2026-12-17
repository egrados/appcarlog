package com.egrados.carlog.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.PlanRepository
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.KmAlert
import com.egrados.carlog.domain.model.KmAlertType
import com.egrados.carlog.domain.model.PlanField
import com.egrados.carlog.domain.model.PlanItemConfig
import com.egrados.carlog.domain.model.PlanSaveResult
import com.egrados.carlog.domain.model.TimeInterval
import com.egrados.carlog.ui.vehicles.ConfirmDialog
import com.egrados.carlog.util.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import kotlinx.coroutines.launch

data class PlanFormState(
    val activityId: String = "",
    val activityName: String = "",
    val intervalKm: String = "",
    val timeValue: String = "",
    val timeUnit: IntervalUnit = IntervalUnit.MONTHS,
    /** Solo se usa cuando hay ambos intervalos. */
    val rule: IntervalRule = IntervalRule.FIRST,
    val alertType: KmAlertType? = null,
    val alertValue: String = "",
    val alertDays: String = "",
    val baselineKm: String = "",
    val baselineDate: LocalDate? = null,
    val isActive: Boolean = true,
    val errors: Map<PlanField, FieldError> = emptyMap(),
    val alreadyInPlan: Boolean = false,
    val isEditing: Boolean = false,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
) {
    val hasBothIntervals: Boolean get() = intervalKm.isNotBlank() && timeValue.isNotBlank()
}

@HiltViewModel
class PlanItemFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val plan: PlanRepository,
    private val vehicles: VehicleRepository,
    private val clock: Clock,
) : ViewModel() {

    private val vehicleId: String = checkNotNull(savedStateHandle.get<String>("id"))
    private val itemId: String? = savedStateHandle.get<String>("itemId")
    private val activityId: String? = savedStateHandle.get<String>("activityId")

    val today: LocalDate = LocalDate.now(clock)
    private var currentKm: Int? = null

    /** Snapshot state de Compose (síncrono): un StateFlow haría perder letras al teclear rápido. */
    var state by mutableStateOf(PlanFormState(isEditing = itemId != null))
        private set

    private fun update(transform: (PlanFormState) -> PlanFormState) {
        state = transform(state)
    }

    init {
        viewModelScope.launch {
            currentKm = vehicles.getVehicle(vehicleId)?.currentKm
            when {
                itemId != null -> {
                    val item = plan.getItem(itemId)
                    if (item == null) {
                        update { it.copy(isLoading = false, saved = true) } // ya no existe: se cierra
                    } else {
                        val c = item.config
                        update {
                            it.copy(
                                activityId = item.activityId,
                                activityName = item.activityName,
                                intervalKm = c.intervalKm?.toString().orEmpty(),
                                timeValue = c.interval?.value?.toString().orEmpty(),
                                timeUnit = c.interval?.unit ?: IntervalUnit.MONTHS,
                                rule = c.rule ?: IntervalRule.FIRST,
                                alertType = when (c.alertKm) {
                                    is KmAlert.Remaining -> KmAlertType.REMAINING
                                    is KmAlert.Percent -> KmAlertType.PERCENT
                                    null -> null
                                },
                                alertValue = when (val a = c.alertKm) {
                                    is KmAlert.Remaining -> a.km.toString()
                                    is KmAlert.Percent -> a.percent.toString()
                                    null -> ""
                                },
                                alertDays = c.alertDaysBefore?.toString().orEmpty(),
                                baselineKm = c.baselineKm?.toString().orEmpty(),
                                baselineDate = c.baselineDate,
                                isActive = c.isActive,
                                isLoading = false,
                            )
                        }
                    }
                }
                activityId != null -> {
                    val activity = plan.getActivity(activityId)
                    if (activity == null) {
                        update { it.copy(isLoading = false, saved = true) }
                    } else {
                        // Los valores por defecto de la actividad se copian como punto de partida.
                        update {
                            it.copy(
                                activityId = activityId,
                                activityName = activity.name,
                                intervalKm = activity.defaultIntervalKm?.toString().orEmpty(),
                                timeValue = activity.defaultInterval?.value?.toString().orEmpty(),
                                timeUnit = activity.defaultInterval?.unit ?: IntervalUnit.MONTHS,
                                rule = activity.defaultRule ?: IntervalRule.FIRST,
                                isLoading = false,
                            )
                        }
                    }
                }
                else -> update { it.copy(isLoading = false, saved = true) }
            }
        }
    }

    private fun change(vararg fields: PlanField, transform: (PlanFormState) -> PlanFormState) {
        update { transform(it).copy(errors = it.errors - fields.toSet(), alreadyInPlan = false) }
    }

    fun onIntervalKmChange(v: String) = change(PlanField.INTERVAL_KM, PlanField.RULE) { it.copy(intervalKm = v.digits(7)) }
    fun onTimeValueChange(v: String) = change(PlanField.INTERVAL_TIME, PlanField.RULE) { it.copy(timeValue = v.digits(4)) }
    fun onTimeUnitChange(v: IntervalUnit) = change(PlanField.INTERVAL_TIME) { it.copy(timeUnit = v) }
    fun onRuleChange(v: IntervalRule) = change(PlanField.RULE) { it.copy(rule = v) }
    fun onAlertTypeChange(v: KmAlertType?) = change(PlanField.ALERT_KM) { it.copy(alertType = v, alertValue = if (v == null) "" else it.alertValue) }
    fun onAlertValueChange(v: String) = change(PlanField.ALERT_KM) { it.copy(alertValue = v.digits(6)) }
    fun onAlertDaysChange(v: String) = change(PlanField.ALERT_DAYS) { it.copy(alertDays = v.digits(4)) }
    fun onBaselineKmChange(v: String) = change(PlanField.BASELINE_KM) { it.copy(baselineKm = v.digits(7)) }
    fun onBaselineDateChange(v: LocalDate?) = change(PlanField.BASELINE_DATE) { it.copy(baselineDate = v) }
    fun onActiveChange(v: Boolean) = update { it.copy(isActive = v) }

    /** "Empezar a contar desde hoy": kilometraje actual y fecha de hoy como última vez realizada. */
    fun startFromToday() = change(PlanField.BASELINE_KM, PlanField.BASELINE_DATE) {
        it.copy(baselineKm = currentKm?.toString().orEmpty(), baselineDate = today)
    }

    private fun String.digits(max: Int) = filter(Char::isDigit).take(max)

    private fun buildConfig(s: PlanFormState): PlanItemConfig {
        val km = s.intervalKm.toIntOrNull()
        val time = s.timeValue.toIntOrNull()?.let { TimeInterval(it, s.timeUnit) }
        val alertValue = s.alertValue.toIntOrNull()
        return PlanItemConfig(
            intervalKm = km,
            interval = time,
            rule = if (km != null && time != null) s.rule else null,
            alertKm = when {
                s.alertType == null || alertValue == null -> null
                s.alertType == KmAlertType.REMAINING -> KmAlert.Remaining(alertValue)
                else -> KmAlert.Percent(alertValue)
            },
            alertDaysBefore = s.alertDays.toIntOrNull(),
            baselineKm = s.baselineKm.toIntOrNull(),
            baselineDate = s.baselineDate,
            isActive = s.isActive,
        )
    }

    fun save() {
        val current = state
        if (current.isSaving) return
        // Si se eligió un tipo de aviso, el valor es obligatorio.
        if (current.alertType != null && current.alertValue.isBlank()) {
            update { it.copy(errors = it.errors + (PlanField.ALERT_KM to FieldError.REQUIRED)) }
            return
        }
        val config = buildConfig(current)
        viewModelScope.launch {
            update { it.copy(isSaving = true) }
            val result = if (itemId != null) plan.updateItem(itemId, config) else plan.addItem(vehicleId, requireNotNull(activityId), config)
            update {
                when (result) {
                    is PlanSaveResult.Saved -> it.copy(isSaving = false, saved = true)
                    is PlanSaveResult.Invalid -> it.copy(isSaving = false, errors = result.errors)
                    PlanSaveResult.AlreadyInPlan -> it.copy(isSaving = false, alreadyInPlan = true)
                    PlanSaveResult.NotFound -> it.copy(isSaving = false, saved = true)
                }
            }
        }
    }

    fun remove() {
        val id = itemId ?: return
        viewModelScope.launch {
            plan.removeItem(id)
            update { it.copy(saved = true) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlanItemFormScreen(
    onClose: () -> Unit,
    onOpenHistory: (activityId: String) -> Unit,
    viewModel: PlanItemFormViewModel = hiltViewModel(),
) {
    val state = viewModel.state
    var showRemoveDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.saved) {
        if (state.saved) onClose()
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(if (state.isEditing) R.string.plan_form_edit else R.string.plan_form_new)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            CircularProgressIndicator(modifier = Modifier.padding(padding).padding(24.dp))
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(state.activityName, style = MaterialTheme.typography.titleLarge)
            if (state.activityId.isNotEmpty()) {
                TextButton(onClick = { onOpenHistory(state.activityId) }) {
                    Text(stringResource(R.string.plan_view_activity_history))
                }
            }
            if (state.alreadyInPlan) {
                Text(
                    stringResource(R.string.plan_error_already_in_plan),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            // --- Periodicidad ---
            NumberField(
                value = state.intervalKm,
                onChange = viewModel::onIntervalKmChange,
                label = stringResource(R.string.plan_field_interval_km),
                error = state.errors[PlanField.INTERVAL_KM]?.let { planErrorText(PlanField.INTERVAL_KM, it) },
            )
            NumberField(
                value = state.timeValue,
                onChange = viewModel::onTimeValueChange,
                label = stringResource(R.string.plan_field_interval_time),
                error = state.errors[PlanField.INTERVAL_TIME]?.let { planErrorText(PlanField.INTERVAL_TIME, it) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.timeUnit == IntervalUnit.DAYS,
                    onClick = { viewModel.onTimeUnitChange(IntervalUnit.DAYS) },
                    label = { Text(stringResource(R.string.plan_unit_days)) },
                )
                FilterChip(
                    selected = state.timeUnit == IntervalUnit.MONTHS,
                    onClick = { viewModel.onTimeUnitChange(IntervalUnit.MONTHS) },
                    label = { Text(stringResource(R.string.plan_unit_months)) },
                )
            }
            Text(
                stringResource(R.string.plan_interval_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.errors[PlanField.RULE]?.let {
                Text(planErrorText(PlanField.RULE, it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            if (state.hasBothIntervals) {
                Text(stringResource(R.string.plan_rule_title), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        IntervalRule.FIRST to R.string.plan_rule_first,
                        IntervalRule.KM to R.string.plan_rule_km,
                        IntervalRule.TIME to R.string.plan_rule_time,
                    ).forEach { (rule, label) ->
                        FilterChip(
                            selected = state.rule == rule,
                            onClick = { viewModel.onRuleChange(rule) },
                            label = { Text(stringResource(label)) },
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }
            }

            HorizontalDivider()

            // --- Última vez realizada ---
            Text(stringResource(R.string.plan_baseline_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.plan_baseline_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NumberField(
                value = state.baselineKm,
                onChange = viewModel::onBaselineKmChange,
                label = stringResource(R.string.plan_baseline_km),
                error = state.errors[PlanField.BASELINE_KM]?.let { planErrorText(PlanField.BASELINE_KM, it) },
            )
            DateField(
                date = state.baselineDate,
                today = viewModel.today,
                error = state.errors[PlanField.BASELINE_DATE]?.let { planErrorText(PlanField.BASELINE_DATE, it) },
                onDateChange = viewModel::onBaselineDateChange,
            )
            OutlinedButton(onClick = viewModel::startFromToday, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.plan_baseline_today))
            }

            HorizontalDivider()

            // --- Aviso anticipado ---
            Text(stringResource(R.string.plan_alert_title), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.alertType == null,
                    onClick = { viewModel.onAlertTypeChange(null) },
                    label = { Text(stringResource(R.string.plan_alert_default)) },
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                FilterChip(
                    selected = state.alertType == KmAlertType.REMAINING,
                    onClick = { viewModel.onAlertTypeChange(KmAlertType.REMAINING) },
                    label = { Text(stringResource(R.string.plan_alert_km_remaining)) },
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                FilterChip(
                    selected = state.alertType == KmAlertType.PERCENT,
                    onClick = { viewModel.onAlertTypeChange(KmAlertType.PERCENT) },
                    label = { Text(stringResource(R.string.plan_alert_km_percent)) },
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            if (state.alertType != null) {
                NumberField(
                    value = state.alertValue,
                    onChange = viewModel::onAlertValueChange,
                    label = stringResource(
                        if (state.alertType == KmAlertType.PERCENT) R.string.plan_alert_value_percent else R.string.plan_alert_value_km,
                    ),
                    error = state.errors[PlanField.ALERT_KM]?.let { planErrorText(PlanField.ALERT_KM, it) },
                )
            }
            NumberField(
                value = state.alertDays,
                onChange = viewModel::onAlertDaysChange,
                label = stringResource(R.string.plan_alert_days),
                error = state.errors[PlanField.ALERT_DAYS]?.let { planErrorText(PlanField.ALERT_DAYS, it) },
            )

            HorizontalDivider()

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.plan_active_switch), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = state.isActive, onCheckedChange = viewModel::onActiveChange)
            }

            Button(
                onClick = viewModel::save,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text(stringResource(R.string.action_save)) }

            if (state.isEditing) {
                TextButton(onClick = { showRemoveDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.plan_remove_action), color = MaterialTheme.colorScheme.error)
                }
            }
            Text("", modifier = Modifier.padding(bottom = 24.dp))
        }
    }

    if (showRemoveDialog) {
        ConfirmDialog(
            title = stringResource(R.string.plan_remove_title),
            message = stringResource(R.string.plan_remove_message),
            confirmLabel = stringResource(R.string.plan_remove_action),
            onConfirm = {
                showRemoveDialog = false
                viewModel.remove()
            },
            onDismiss = { showRemoveDialog = false },
        )
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, error: String?) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = { error?.let { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Selector de fecha (no permite fechas futuras). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(date: LocalDate?, today: LocalDate, error: String?, onDateChange: (LocalDate?) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.weight(1f)) {
                Text(
                    if (date != null) {
                        stringResource(R.string.plan_baseline_date) + ": " + Formatters.date(date)
                    } else {
                        stringResource(R.string.plan_baseline_pick_date)
                    },
                )
            }
            if (date != null) {
                TextButton(onClick = { onDateChange(null) }) { Text(stringResource(R.string.plan_baseline_clear)) }
            }
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
        }
    }

    if (showPicker) {
        val todayMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis
            },
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            onDateChange(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showPicker = false
                    },
                ) { Text(stringResource(R.string.action_accept)) }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
