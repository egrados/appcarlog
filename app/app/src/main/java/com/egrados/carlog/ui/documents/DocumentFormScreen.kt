package com.egrados.carlog.ui.documents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.DocumentRepository
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.domain.model.DocumentField
import com.egrados.carlog.domain.model.DocumentInput
import com.egrados.carlog.domain.model.DocumentSaveResult
import com.egrados.carlog.domain.model.DocumentType
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.ui.components.DateField
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import kotlinx.coroutines.launch

data class DocumentFormState(
    val vehicleName: String = "",
    val types: List<DocumentType> = emptyList(),
    val selectedType: DocumentType? = null,
    val number: String = "",
    val issueDate: LocalDate? = null,
    val expiryDate: LocalDate? = null,
    val notes: String = "",
    val errors: Map<DocumentField, FieldError> = emptyMap(),
    val isEditing: Boolean = false,
    val isRenewing: Boolean = false,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
)

@HiltViewModel
class DocumentFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val vehicles: VehicleRepository,
    private val documents: DocumentRepository,
) : ViewModel() {

    private val vehicleId: String = checkNotNull(savedStateHandle.get<String>("id"))
    private val documentId: String? = savedStateHandle.get<String>("documentId")
    private val renewId: String? = savedStateHandle.get<String>("renewId")

    /** Snapshot state de Compose (síncrono): un StateFlow haría perder letras al teclear rápido. */
    var state by mutableStateOf(DocumentFormState(isEditing = documentId != null, isRenewing = renewId != null))
        private set

    init {
        viewModelScope.launch {
            val vehicle = vehicles.getVehicle(vehicleId)
            if (vehicle == null) {
                update { it.copy(isLoading = false, saved = true) } // ya no existe: se cierra
                return@launch
            }
            val types = documents.getDocumentTypes()
            val sourceId = documentId ?: renewId
            val source = sourceId?.let { documents.getDetail(it) }
            if (sourceId != null && source == null) {
                update { it.copy(isLoading = false, saved = true) } // ya no existe: se cierra
                return@launch
            }
            update {
                if (source == null) {
                    it.copy(vehicleName = vehicle.displayName, types = types, isLoading = false)
                } else {
                    it.copy(
                        vehicleName = vehicle.displayName,
                        types = types,
                        selectedType = types.firstOrNull { t -> t.id == source.documentTypeId },
                        number = source.number.orEmpty(),
                        issueDate = source.issueDate,
                        expiryDate = source.expiryDate,
                        notes = source.notes.orEmpty(),
                        isLoading = false,
                    )
                }
            }
        }
    }

    private fun update(transform: (DocumentFormState) -> DocumentFormState) {
        state = transform(state)
    }

    fun selectType(type: DocumentType) = update {
        it.copy(
            selectedType = type,
            expiryDate = if (type.hasExpiry) it.expiryDate else null,
            errors = it.errors - DocumentField.DOCUMENT_TYPE,
        )
    }

    fun onNumberChange(v: String) = update { it.copy(number = v.take(40)) }
    fun onIssueDateChange(v: LocalDate?) = update { it.copy(issueDate = v) }
    fun onExpiryDateChange(v: LocalDate?) = update { it.copy(expiryDate = v) }
    fun onNotesChange(v: String) = update { it.copy(notes = v.take(500)) }

    fun save() {
        val s = state
        if (s.isSaving) return
        val type = s.selectedType
        if (type == null) {
            update { it.copy(errors = mapOf(DocumentField.DOCUMENT_TYPE to FieldError.REQUIRED)) }
            return
        }
        val input = DocumentInput(
            documentTypeId = type.id,
            number = s.number.trim().ifBlank { null },
            issueDate = s.issueDate,
            expiryDate = s.expiryDate,
            notes = s.notes.trim().ifBlank { null },
        )
        viewModelScope.launch {
            update { it.copy(isSaving = true) }
            val result = when {
                documentId != null -> documents.update(documentId, input)
                renewId != null -> documents.renew(renewId, input)
                else -> documents.add(vehicleId, input)
            }
            update { st ->
                when (result) {
                    is DocumentSaveResult.Saved -> st.copy(isSaving = false, saved = true)
                    is DocumentSaveResult.Invalid -> st.copy(isSaving = false, errors = result.errors)
                    DocumentSaveResult.NotFound -> st.copy(isSaving = false, saved = true)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentFormScreen(
    onClose: () -> Unit,
    viewModel: DocumentFormViewModel = hiltViewModel(),
) {
    val state = viewModel.state

    LaunchedEffect(state.saved) {
        if (state.saved) onClose()
    }

    val titleRes = when {
        state.isRenewing -> R.string.document_renew_title
        state.isEditing -> R.string.document_edit_action
        else -> R.string.document_register_action
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(titleRes)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Column(
                modifier = Modifier.padding(padding).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { CircularProgressIndicator(modifier = Modifier.padding(24.dp)) }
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

            DocumentTypeField(
                types = state.types,
                selected = state.selectedType,
                error = state.errors[DocumentField.DOCUMENT_TYPE],
                onSelect = viewModel::selectType,
            )

            OutlinedTextField(
                value = state.number,
                onValueChange = viewModel::onNumberChange,
                label = { Text(stringResource(R.string.document_field_number)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            DateField(
                date = state.issueDate,
                label = stringResource(R.string.document_field_issue_date),
                selectableDates = object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                        utcTimeMillis <= System.currentTimeMillis()
                },
                onDateChange = viewModel::onIssueDateChange,
            )

            if (state.selectedType?.hasExpiry != false) {
                DateField(
                    date = state.expiryDate,
                    label = stringResource(R.string.document_field_expiry_date),
                    onDateChange = viewModel::onExpiryDateChange,
                )
            } else {
                Text(
                    stringResource(R.string.document_no_expiry_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = state.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.document_field_notes)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )

            Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth(), enabled = !state.isSaving) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
private fun DocumentTypeField(
    types: List<DocumentType>,
    selected: DocumentType?,
    error: FieldError?,
    onSelect: (DocumentType) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }

    Column {
        Text(stringResource(R.string.document_field_type), style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.name ?: stringResource(R.string.document_field_type))
        }
        if (error != null) {
            Text(
                stringResource(R.string.error_required),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.document_pick_type_title)) },
            text = {
                LazyColumn {
                    items(types, key = { it.id }) { type ->
                        ListItem(
                            headlineContent = { Text(type.name) },
                            modifier = Modifier.clickable {
                                onSelect(type)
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
