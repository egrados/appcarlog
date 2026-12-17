package com.egrados.carlog.ui.vehicles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.FuelType
import com.egrados.carlog.domain.model.VehicleField
import com.egrados.carlog.domain.model.VehicleInput
import com.egrados.carlog.domain.model.VehicleSaveResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

data class VehicleFormState(
    val plate: String = "",
    val brand: String = "",
    val model: String = "",
    val year: String = "",
    val fuelType: FuelType = FuelType.GASOLINE,
    val km: String = "",
    val notes: String = "",
    val errors: Map<VehicleField, FieldError> = emptyMap(),
    val isEditing: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
)

@HiltViewModel
class VehicleFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: VehicleRepository,
) : ViewModel() {

    /** Null al crear un vehículo nuevo. */
    private val vehicleId: String? = savedStateHandle.get<String>("id")

    /**
     * Estado del formulario como *snapshot state* de Compose y no como StateFlow: un campo de texto
     * necesita que el valor se actualice de inmediato; si llega un fotograma tarde, al teclear rápido
     * se pierden letras.
     */
    var state by mutableStateOf(VehicleFormState(isEditing = vehicleId != null, isLoading = vehicleId != null))
        private set

    private fun update(transform: (VehicleFormState) -> VehicleFormState) {
        state = transform(state)
    }

    init {
        vehicleId?.let { id ->
            viewModelScope.launch {
                val vehicle = repository.getVehicle(id)
                if (vehicle == null) {
                    update { it.copy(isLoading = false, saved = true) } // ya no existe: se cierra
                } else {
                    update {
                        it.copy(
                            plate = vehicle.plate,
                            brand = vehicle.brand,
                            model = vehicle.model,
                            year = vehicle.year?.toString().orEmpty(),
                            fuelType = vehicle.fuelType,
                            km = vehicle.currentKm?.toString().orEmpty(),
                            notes = vehicle.notes.orEmpty(),
                            isLoading = false,
                        )
                    }
                }
            }
        }
    }

    fun onPlateChange(value: String) = change(VehicleField.PLATE) { it.copy(plate = value) }
    fun onBrandChange(value: String) = change(VehicleField.BRAND) { it.copy(brand = value) }
    fun onModelChange(value: String) = change(VehicleField.MODEL) { it.copy(model = value) }
    fun onYearChange(value: String) = change(VehicleField.YEAR) { it.copy(year = value.filter(Char::isDigit).take(4)) }
    fun onKmChange(value: String) = change(VehicleField.KM) { it.copy(km = value.filter(Char::isDigit).take(7)) }
    fun onNotesChange(value: String) = change(VehicleField.NOTES) { it.copy(notes = value) }
    fun onFuelChange(value: FuelType) = update { it.copy(fuelType = value) }

    private fun change(field: VehicleField, transform: (VehicleFormState) -> VehicleFormState) {
        update { transform(it).copy(errors = it.errors - field) }
    }

    fun save() {
        val current = state
        if (current.isSaving) return

        val year = current.year.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
        val km = current.km.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
        val input = VehicleInput(
            plate = current.plate,
            brand = current.brand,
            model = current.model,
            year = year,
            fuelType = current.fuelType,
            notes = current.notes,
            initialKm = km,
        )
        viewModelScope.launch {
            update { it.copy(isSaving = true) }
            val result = if (vehicleId == null) repository.create(input) else repository.update(vehicleId, input)
            update {
                when (result) {
                    is VehicleSaveResult.Saved -> it.copy(isSaving = false, saved = true)
                    is VehicleSaveResult.Invalid -> it.copy(isSaving = false, errors = result.errors)
                    VehicleSaveResult.NotFound -> it.copy(isSaving = false, saved = true)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VehicleFormScreen(
    onClose: () -> Unit,
    viewModel: VehicleFormViewModel = hiltViewModel(),
) {
    val state = viewModel.state

    LaunchedEffect(state.saved) {
        if (state.saved) onClose()
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        stringResource(if (state.isEditing) R.string.vehicle_form_edit else R.string.vehicle_form_new),
                    )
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
            FormField(
                value = state.plate,
                onValueChange = viewModel::onPlateChange,
                label = stringResource(R.string.field_plate),
                field = VehicleField.PLATE,
                errors = state.errors,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                visualTransformation = UppercaseTransformation,
            )
            FormField(
                value = state.brand,
                onValueChange = viewModel::onBrandChange,
                label = stringResource(R.string.field_brand),
                field = VehicleField.BRAND,
                errors = state.errors,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            FormField(
                value = state.model,
                onValueChange = viewModel::onModelChange,
                label = stringResource(R.string.field_model),
                field = VehicleField.MODEL,
                errors = state.errors,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            FormField(
                value = state.year,
                onValueChange = viewModel::onYearChange,
                label = stringResource(R.string.field_year),
                field = VehicleField.YEAR,
                errors = state.errors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )

            Text(stringResource(R.string.field_fuel), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FuelType.entries.forEach { fuel ->
                    FilterChip(
                        selected = state.fuelType == fuel,
                        onClick = { viewModel.onFuelChange(fuel) },
                        label = { Text(stringResource(fuel.labelRes)) },
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }

            if (!state.isEditing) {
                FormField(
                    value = state.km,
                    onValueChange = viewModel::onKmChange,
                    label = stringResource(R.string.field_km),
                    field = VehicleField.KM,
                    errors = state.errors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    helper = stringResource(R.string.field_km_helper),
                )
            }

            FormField(
                value = state.notes,
                onValueChange = viewModel::onNotesChange,
                label = stringResource(R.string.field_notes),
                field = VehicleField.NOTES,
                errors = state.errors,
                singleLine = false,
            )

            Button(
                onClick = viewModel::save,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    field: VehicleField,
    errors: Map<VehicleField, FieldError>,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    helper: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val error = errors[field]
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = {
            when {
                error != null -> Text(fieldErrorText(field, error))
                helper != null -> Text(helper)
            }
        },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Muestra el texto en mayúsculas sin modificar lo que se escribió (mantiene el largo, letra por letra). */
private object UppercaseTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(AnnotatedString(text.text.map { it.uppercaseChar() }.joinToString("")), OffsetMapping.Identity)
}
