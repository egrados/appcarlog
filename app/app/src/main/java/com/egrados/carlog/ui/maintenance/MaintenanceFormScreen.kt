package com.egrados.carlog.ui.maintenance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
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
import com.egrados.carlog.data.repository.MaintenanceRepository
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.Activity
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.MaintenanceField
import com.egrados.carlog.domain.model.MaintenanceInput
import com.egrados.carlog.domain.model.MaintenanceSaveResult
import com.egrados.carlog.domain.model.MaintenanceType
import com.egrados.carlog.domain.model.Part
import com.egrados.carlog.domain.model.PartInput
import com.egrados.carlog.domain.model.Service
import com.egrados.carlog.util.Formatters
import com.egrados.carlog.util.MoneyInput
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import kotlinx.coroutines.launch

/** Una actividad del formulario: de la plantilla del servicio, o agregada a mano. */
data class ChecklistItem(
    val activityId: String,
    val name: String,
    val checked: Boolean,
    val fromTemplate: Boolean,
)

/** Un repuesto agregado al formulario, con una clave local para identificar la fila en la UI. */
data class PartRow(
    val key: String,
    val name: String = "",
    val quantity: String = "",
    val unitPrice: String = "",
    val brandUsed: String = "",
    val notes: String = "",
)

data class MaintenanceFormState(
    val date: LocalDate,
    val vehicleName: String = "",
    val type: MaintenanceType = MaintenanceType.PREVENTIVE,
    val services: List<Service> = emptyList(),
    val selectedService: Service? = null,
    val km: String = "",
    val description: String = "",
    val reason: String = "",
    val workDone: String = "",
    val checklist: List<ChecklistItem> = emptyList(),
    val addableActivities: List<Activity> = emptyList(),
    val parts: List<PartRow> = emptyList(),
    val partSuggestions: List<Part> = emptyList(),
    val placeName: String = "",
    val district: String = "",
    val laborCost: String = "",
    val partsCost: String = "",
    val otherCost: String = "",
    val errors: Map<MaintenanceField, FieldError> = emptyMap(),
    val kmTooLow: Int? = null,
    val kmTooHigh: Int? = null,
    val isEditing: Boolean = false,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
) {
    /** Suma de cantidad × precio de los repuestos que tienen ambos datos (sección 12.1). */
    val partsSuggestedCents: Long?
        get() {
            val amounts = parts.mapNotNull { row ->
                val qty = row.quantity.toDoubleOrNull() ?: return@mapNotNull null
                val price = MoneyInput.parseCents(row.unitPrice) ?: return@mapNotNull null
                Math.round(qty * price)
            }
            return amounts.takeIf { it.isNotEmpty() }?.sum()
        }

    val totalCents: Long
        get() = (MoneyInput.parseCents(laborCost) ?: 0L) +
            (MoneyInput.parseCents(partsCost) ?: 0L) +
            (MoneyInput.parseCents(otherCost) ?: 0L)
}

@HiltViewModel
class MaintenanceFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val vehicles: VehicleRepository,
    private val maintenance: MaintenanceRepository,
    private val clock: Clock,
) : ViewModel() {

    private val vehicleId: String = checkNotNull(savedStateHandle.get<String>("id"))
    private val maintenanceId: String? = savedStateHandle.get<String>("maintenanceId")
    val today: LocalDate = LocalDate.now(clock)
    private var partKeySeq = 0

    /** Snapshot state de Compose (síncrono): un StateFlow haría perder letras al teclear rápido. */
    var state by mutableStateOf(MaintenanceFormState(date = today, isEditing = maintenanceId != null))
        private set

    init {
        viewModelScope.launch {
            val vehicle = vehicles.getVehicle(vehicleId)
            if (vehicle == null) {
                update { it.copy(isLoading = false, saved = true) } // ya no existe: se cierra
                return@launch
            }
            val edit = maintenanceId?.let { maintenance.getForEdit(it) }
            if (maintenanceId != null && edit == null) {
                update { it.copy(isLoading = false, saved = true) } // ya no existe: se cierra
                return@launch
            }
            val type = edit?.type ?: state.type
            val services = maintenance.getServices(type)
            val activities = maintenance.getActivities()
            val parts = maintenance.getParts()
            update {
                if (edit == null) {
                    it.copy(
                        vehicleName = vehicle.displayName,
                        services = services,
                        addableActivities = activities,
                        partSuggestions = parts,
                        isLoading = false,
                    )
                } else {
                    it.copy(
                        vehicleName = vehicle.displayName,
                        type = edit.type,
                        services = services,
                        selectedService = edit.service,
                        date = edit.date,
                        km = edit.km.toString(),
                        description = edit.description.orEmpty(),
                        reason = edit.reason.orEmpty(),
                        workDone = edit.workDone.orEmpty(),
                        checklist = edit.activities.map { a -> ChecklistItem(a.id, a.name, checked = true, fromTemplate = a.fromTemplate) },
                        addableActivities = activities,
                        parts = edit.parts.map { p ->
                            PartRow(
                                key = "p${partKeySeq++}",
                                name = p.name,
                                quantity = p.quantity?.let(Formatters::quantity).orEmpty(),
                                unitPrice = p.unitPriceCents?.let(MoneyInput::centsToInput).orEmpty(),
                                brandUsed = p.brandUsed.orEmpty(),
                                notes = p.notes.orEmpty(),
                            )
                        },
                        partSuggestions = parts,
                        placeName = edit.placeName.orEmpty(),
                        district = edit.district.orEmpty(),
                        laborCost = MoneyInput.centsToInput(edit.laborCostCents),
                        partsCost = MoneyInput.centsToInput(edit.partsCostCents),
                        otherCost = MoneyInput.centsToInput(edit.otherCostCents),
                        isLoading = false,
                    )
                }
            }
        }
    }

    private fun update(transform: (MaintenanceFormState) -> MaintenanceFormState) {
        state = transform(state)
    }

    private fun change(vararg fields: MaintenanceField, transform: (MaintenanceFormState) -> MaintenanceFormState) {
        update { transform(it).copy(errors = it.errors - fields.toSet()) }
    }

    fun onTypeChange(type: MaintenanceType) {
        if (type == state.type) return
        change(MaintenanceField.REASON) { s ->
            s.copy(type = type, selectedService = null, checklist = s.checklist.filterNot { it.fromTemplate })
        }
        viewModelScope.launch {
            val services = maintenance.getServices(type)
            update { it.copy(services = services) }
        }
    }

    fun onDateChange(date: LocalDate) = change(MaintenanceField.DATE) { it.copy(date = date) }

    fun onKmChange(v: String) = change(MaintenanceField.KM) {
        it.copy(km = v.filter(Char::isDigit).take(7), kmTooLow = null, kmTooHigh = null)
    }

    fun onDescriptionChange(v: String) = update { it.copy(description = v.take(500)) }
    fun onReasonChange(v: String) = change(MaintenanceField.REASON) { it.copy(reason = v.take(200)) }
    fun onWorkDoneChange(v: String) = update { it.copy(workDone = v.take(500)) }
    fun onPlaceChange(v: String) = update { it.copy(placeName = v.take(60)) }
    fun onDistrictChange(v: String) = update { it.copy(district = v.take(60)) }
    fun onLaborCostChange(v: String) = update { it.copy(laborCost = MoneyInput.sanitize(v)) }
    fun onPartsCostChange(v: String) = update { it.copy(partsCost = MoneyInput.sanitize(v)) }
    fun onOtherCostChange(v: String) = update { it.copy(otherCost = MoneyInput.sanitize(v)) }

    fun useSuggestedPartsCost() = update { s ->
        s.partsSuggestedCents?.let { s.copy(partsCost = MoneyInput.centsToInput(it)) } ?: s
    }

    /** Elegir un servicio carga su plantilla sin marcar (sección 10); las actividades agregadas a mano se conservan. */
    fun selectService(service: Service?) {
        update { it.copy(selectedService = service) }
        if (service == null) {
            update { it.copy(checklist = it.checklist.filterNot { row -> row.fromTemplate }) }
            return
        }
        viewModelScope.launch {
            val templateActivities = maintenance.getTemplateActivities(service.id)
            update { s ->
                val extras = s.checklist.filterNot { it.fromTemplate }
                val extraIds = extras.map { it.activityId }.toSet()
                val templateRows = templateActivities
                    .filterNot { it.id in extraIds }
                    .map { ChecklistItem(it.id, it.name, checked = false, fromTemplate = true) }
                s.copy(checklist = templateRows + extras)
            }
        }
    }

    fun toggleActivity(activityId: String, checked: Boolean) = update { s ->
        s.copy(checklist = s.checklist.map { if (it.activityId == activityId) it.copy(checked = checked) else it })
    }

    fun markAllActivities() = update { s -> s.copy(checklist = s.checklist.map { it.copy(checked = true) }) }

    fun addExtraActivity(activity: Activity) = update { s ->
        if (s.checklist.any { it.activityId == activity.id }) {
            s
        } else {
            s.copy(checklist = s.checklist + ChecklistItem(activity.id, activity.name, checked = true, fromTemplate = false))
        }
    }

    fun removeExtraActivity(activityId: String) = update { s ->
        s.copy(checklist = s.checklist.filterNot { it.activityId == activityId && !it.fromTemplate })
    }

    /** Alta rápida de una actividad del maestro, sin salir del formulario (sección 9). */
    fun createAndAddActivity(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val activity = maintenance.createActivity(name)
            update { it.copy(addableActivities = it.addableActivities + activity) }
            addExtraActivity(activity)
        }
    }

    fun addPartRow() = update { it.copy(parts = it.parts + PartRow(key = "p${partKeySeq++}")) }
    fun removePartRow(key: String) = update { it.copy(parts = it.parts.filterNot { row -> row.key == key }) }
    fun onPartNameChange(key: String, v: String) = updatePart(key) { it.copy(name = v.take(60)) }
    fun onPartQuantityChange(key: String, v: String) = updatePart(key) { it.copy(quantity = MoneyInput.sanitize(v)) }
    fun onPartPriceChange(key: String, v: String) = updatePart(key) { it.copy(unitPrice = MoneyInput.sanitize(v)) }
    fun onPartBrandChange(key: String, v: String) = updatePart(key) { it.copy(brandUsed = v.take(40)) }
    fun onPartNotesChange(key: String, v: String) = updatePart(key) { it.copy(notes = v.take(200)) }

    private fun updatePart(key: String, transform: (PartRow) -> PartRow) = update { s ->
        s.copy(parts = s.parts.map { if (it.key == key) transform(it) else it })
    }

    fun save() {
        val s = state
        if (s.isSaving) return
        val input = MaintenanceInput(
            type = s.type,
            serviceId = s.selectedService?.id,
            date = s.date,
            km = s.km.toIntOrNull(),
            description = s.description.trim().ifBlank { null },
            reason = s.reason.trim().ifBlank { null },
            workDone = s.workDone.trim().ifBlank { null },
            activityIds = s.checklist.filter { it.checked }.map { it.activityId }.toSet(),
            parts = s.parts.filter { it.name.isNotBlank() }.map {
                PartInput(
                    name = it.name.trim(),
                    quantity = it.quantity.toDoubleOrNull(),
                    unitPriceCents = MoneyInput.parseCents(it.unitPrice),
                    brandUsed = it.brandUsed.trim().ifBlank { null },
                    notes = it.notes.trim().ifBlank { null },
                )
            },
            placeName = s.placeName.trim().ifBlank { null },
            district = s.district.trim().ifBlank { null },
            laborCostCents = MoneyInput.parseCents(s.laborCost) ?: 0L,
            partsCostCents = MoneyInput.parseCents(s.partsCost) ?: 0L,
            otherCostCents = MoneyInput.parseCents(s.otherCost) ?: 0L,
        )
        viewModelScope.launch {
            update { it.copy(isSaving = true) }
            val result = if (maintenanceId != null) maintenance.update(maintenanceId, input) else maintenance.add(vehicleId, input)
            update { st ->
                when (result) {
                    is MaintenanceSaveResult.Saved -> st.copy(isSaving = false, saved = true)
                    is MaintenanceSaveResult.Invalid -> st.copy(isSaving = false, errors = result.errors)
                    is MaintenanceSaveResult.KmTooLow -> st.copy(
                        isSaving = false,
                        errors = st.errors + (MaintenanceField.KM to FieldError.OUT_OF_RANGE),
                        kmTooLow = result.minKm,
                        kmTooHigh = null,
                    )
                    is MaintenanceSaveResult.KmTooHigh -> st.copy(
                        isSaving = false,
                        errors = st.errors + (MaintenanceField.KM to FieldError.OUT_OF_RANGE),
                        kmTooLow = null,
                        kmTooHigh = result.maxKm,
                    )
                    MaintenanceSaveResult.NotFound -> st.copy(isSaving = false, saved = true)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceFormScreen(
    onClose: () -> Unit,
    viewModel: MaintenanceFormViewModel = hiltViewModel(),
) {
    val state = viewModel.state

    LaunchedEffect(state.saved) {
        if (state.saved) onClose()
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(stringResource(if (state.isEditing) R.string.maintenance_edit_action else R.string.maintenance_register_action))
                },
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
            Text(state.vehicleName, style = MaterialTheme.typography.titleLarge)

            Text(stringResource(R.string.maintenance_field_type), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.type == MaintenanceType.PREVENTIVE,
                    onClick = { viewModel.onTypeChange(MaintenanceType.PREVENTIVE) },
                    label = { Text(stringResource(R.string.maintenance_type_preventive)) },
                )
                FilterChip(
                    selected = state.type == MaintenanceType.CORRECTIVE,
                    onClick = { viewModel.onTypeChange(MaintenanceType.CORRECTIVE) },
                    label = { Text(stringResource(R.string.maintenance_type_corrective)) },
                )
            }

            MaintenanceDateField(
                date = state.date,
                today = viewModel.today,
                label = stringResource(R.string.maintenance_field_date),
                error = state.errors[MaintenanceField.DATE]?.let { maintenanceErrorText(MaintenanceField.DATE, it) },
                onDateChange = viewModel::onDateChange,
            )

            NumberField(
                value = state.km,
                onChange = viewModel::onKmChange,
                label = stringResource(R.string.maintenance_field_km),
                error = when {
                    state.kmTooLow != null -> stringResource(R.string.km_error_too_low, Formatters.km(state.kmTooLow))
                    state.kmTooHigh != null -> stringResource(R.string.km_error_too_high, Formatters.km(state.kmTooHigh))
                    else -> state.errors[MaintenanceField.KM]?.let { maintenanceErrorText(MaintenanceField.KM, it) }
                },
            )

            ServiceField(services = state.services, selected = state.selectedService, onSelect = viewModel::selectService)

            if (state.type == MaintenanceType.CORRECTIVE) {
                LabeledField(
                    value = state.reason,
                    onChange = viewModel::onReasonChange,
                    label = stringResource(R.string.maintenance_field_reason),
                    error = state.errors[MaintenanceField.REASON]?.let { maintenanceErrorText(MaintenanceField.REASON, it) },
                )
                LabeledField(
                    value = state.workDone,
                    onChange = viewModel::onWorkDoneChange,
                    label = stringResource(R.string.maintenance_field_work_done),
                    singleLine = false,
                )
            }

            LabeledField(
                value = state.description,
                onChange = viewModel::onDescriptionChange,
                label = stringResource(R.string.maintenance_field_description),
                singleLine = false,
            )

            HorizontalDivider()

            ActivitiesSection(
                state = state,
                onToggle = viewModel::toggleActivity,
                onMarkAll = viewModel::markAllActivities,
                onRemoveExtra = viewModel::removeExtraActivity,
                onAddExisting = viewModel::addExtraActivity,
                onCreateAndAdd = viewModel::createAndAddActivity,
            )

            HorizontalDivider()

            PartsSection(
                state = state,
                onAddRow = viewModel::addPartRow,
                onRemoveRow = viewModel::removePartRow,
                onNameChange = viewModel::onPartNameChange,
                onQuantityChange = viewModel::onPartQuantityChange,
                onPriceChange = viewModel::onPartPriceChange,
                onBrandChange = viewModel::onPartBrandChange,
                onNotesChange = viewModel::onPartNotesChange,
            )

            HorizontalDivider()

            Text(stringResource(R.string.maintenance_section_place), style = MaterialTheme.typography.titleMedium)
            LabeledField(value = state.placeName, onChange = viewModel::onPlaceChange, label = stringResource(R.string.maintenance_field_place))
            LabeledField(value = state.district, onChange = viewModel::onDistrictChange, label = stringResource(R.string.maintenance_field_district))

            HorizontalDivider()

            CostsSection(
                state = state,
                onLaborChange = viewModel::onLaborCostChange,
                onPartsChange = viewModel::onPartsCostChange,
                onOtherChange = viewModel::onOtherCostChange,
                onUseSuggested = viewModel::useSuggestedPartsCost,
            )

            Button(
                onClick = viewModel::save,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text(stringResource(R.string.action_save)) }
            Text("", modifier = Modifier.padding(bottom = 24.dp))
        }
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

@Composable
private fun LabeledField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    error: String? = null,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = { error?.let { Text(it) } },
        singleLine = singleLine,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun MoneyField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        prefix = { Text("S/ ") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Selector de fecha sin fechas futuras (a diferencia del plan, aquí la fecha es obligatoria). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaintenanceDateField(date: LocalDate, today: LocalDate, label: String, error: String?, onDateChange: (LocalDate) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }

    Column {
        OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${Formatters.date(date)}")
        }
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }

    if (showPicker) {
        val todayMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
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

@Composable
private fun ServiceField(services: List<Service>, selected: Service?, onSelect: (Service?) -> Unit) {
    var showDialog by remember { mutableStateOf(false) }

    Column {
        Text(stringResource(R.string.maintenance_field_service), style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.name ?: stringResource(R.string.maintenance_service_none))
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.maintenance_pick_service_title)) },
            text = {
                LazyColumn {
                    item {
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.maintenance_service_none)) },
                            modifier = Modifier.clickable {
                                onSelect(null)
                                showDialog = false
                            },
                        )
                    }
                    items(services, key = { it.id }) { service ->
                        ListItem(
                            headlineContent = { Text(service.name) },
                            supportingContent = if (service.description != null) {
                                { Text(service.description) }
                            } else {
                                null
                            },
                            modifier = Modifier.clickable {
                                onSelect(service)
                                showDialog = false
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun ActivitiesSection(
    state: MaintenanceFormState,
    onToggle: (String, Boolean) -> Unit,
    onMarkAll: () -> Unit,
    onRemoveExtra: (String) -> Unit,
    onAddExisting: (Activity) -> Unit,
    onCreateAndAdd: (String) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.maintenance_section_activities),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (state.checklist.isNotEmpty()) {
                TextButton(onClick = onMarkAll) { Text(stringResource(R.string.maintenance_mark_all)) }
            }
        }
        if (state.checklist.isEmpty()) {
            Text(
                stringResource(R.string.maintenance_no_activities),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            state.checklist.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onToggle(item.activityId, !item.checked) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = item.checked, onCheckedChange = { onToggle(item.activityId, it) })
                    Text(
                        item.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    if (!item.fromTemplate) {
                        IconButton(onClick = { onRemoveExtra(item.activityId) }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.maintenance_remove_activity))
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(stringResource(R.string.maintenance_add_activity))
        }
    }

    if (showAddDialog) {
        AddActivityDialog(
            addable = state.addableActivities.filterNot { a -> state.checklist.any { it.activityId == a.id } },
            onDismiss = { showAddDialog = false },
            onPick = {
                onAddExisting(it)
                showAddDialog = false
            },
            onCreateAndAdd = {
                onCreateAndAdd(it)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun AddActivityDialog(
    addable: List<Activity>,
    onDismiss: () -> Unit,
    onPick: (Activity) -> Unit,
    onCreateAndAdd: (String) -> Unit,
) {
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.maintenance_pick_activity_title)) },
        text = {
            Column {
                if (addable.isEmpty()) {
                    Text(
                        stringResource(R.string.maintenance_no_more_activities),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        items(addable, key = { it.id }) { activity ->
                            ListItem(
                                headlineContent = { Text(activity.name) },
                                modifier = Modifier.clickable { onPick(activity) },
                            )
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(60) },
                    label = { Text(stringResource(R.string.maintenance_new_activity_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = { onCreateAndAdd(newName.trim()) },
                    modifier = Modifier.align(Alignment.End),
                ) { Text(stringResource(R.string.maintenance_create_and_add)) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun PartsSection(
    state: MaintenanceFormState,
    onAddRow: () -> Unit,
    onRemoveRow: (String) -> Unit,
    onNameChange: (String, String) -> Unit,
    onQuantityChange: (String, String) -> Unit,
    onPriceChange: (String, String) -> Unit,
    onBrandChange: (String, String) -> Unit,
    onNotesChange: (String, String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.maintenance_section_parts), style = MaterialTheme.typography.titleMedium)
        state.parts.forEach { row ->
            PartRowCard(
                row = row,
                suggestions = state.partSuggestions,
                onNameChange = { onNameChange(row.key, it) },
                onQuantityChange = { onQuantityChange(row.key, it) },
                onPriceChange = { onPriceChange(row.key, it) },
                onBrandChange = { onBrandChange(row.key, it) },
                onNotesChange = { onNotesChange(row.key, it) },
                onRemove = { onRemoveRow(row.key) },
            )
        }
        OutlinedButton(onClick = onAddRow, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.maintenance_add_part))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun PartRowCard(
    row: PartRow,
    suggestions: List<Part>,
    onNameChange: (String) -> Unit,
    onQuantityChange: (String) -> Unit,
    onPriceChange: (String) -> Unit,
    onBrandChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onRemove: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = row.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.maintenance_field_part_name)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.maintenance_remove_part))
                }
            }
            val matches = remember(row.name, suggestions) {
                if (row.name.isBlank()) emptyList() else suggestions.filter { it.name.contains(row.name, ignoreCase = true) }.take(5)
            }
            if (matches.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    matches.forEach { part -> AssistChip(onClick = { onNameChange(part.name) }, label = { Text(part.name) }) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = row.quantity,
                    onValueChange = onQuantityChange,
                    label = { Text(stringResource(R.string.maintenance_field_part_quantity)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = row.unitPrice,
                    onValueChange = onPriceChange,
                    label = { Text(stringResource(R.string.maintenance_field_part_price)) },
                    prefix = { Text("S/ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = row.brandUsed,
                onValueChange = onBrandChange,
                label = { Text(stringResource(R.string.maintenance_field_part_brand)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = row.notes,
                onValueChange = onNotesChange,
                label = { Text(stringResource(R.string.maintenance_field_part_notes)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CostsSection(
    state: MaintenanceFormState,
    onLaborChange: (String) -> Unit,
    onPartsChange: (String) -> Unit,
    onOtherChange: (String) -> Unit,
    onUseSuggested: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.maintenance_section_costs), style = MaterialTheme.typography.titleMedium)
        MoneyField(value = state.laborCost, onChange = onLaborChange, label = stringResource(R.string.maintenance_field_labor_cost))
        MoneyField(value = state.partsCost, onChange = onPartsChange, label = stringResource(R.string.maintenance_field_parts_cost))
        state.partsSuggestedCents?.let { suggested ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.maintenance_cost_suggested, Formatters.money(suggested)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onUseSuggested) { Text(stringResource(R.string.maintenance_cost_use_suggested)) }
            }
        }
        MoneyField(value = state.otherCost, onChange = onOtherChange, label = stringResource(R.string.maintenance_field_other_cost))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text(stringResource(R.string.maintenance_cost_total), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(Formatters.money(state.totalCents), style = MaterialTheme.typography.titleLarge)
        }
    }
}
