package com.egrados.carlog.ui.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.CatalogRepository
import com.egrados.carlog.domain.model.DocumentTypeCatalogItem
import com.egrados.carlog.domain.model.DocumentTypeInput
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class DocumentTypeCatalogViewModel @Inject constructor(private val catalog: CatalogRepository) : ViewModel() {

    val types: StateFlow<List<DocumentTypeCatalogItem>> = catalog.observeDocumentTypes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(id: String?, input: DocumentTypeInput) {
        viewModelScope.launch {
            if (id != null) catalog.updateDocumentType(id, input) else catalog.addDocumentType(input)
        }
    }
}

/** Administración del maestro de tipos de documento (sección 18.1 y 21). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentTypeCatalogScreen(onBack: () -> Unit, viewModel: DocumentTypeCatalogViewModel = hiltViewModel()) {
    val types by viewModel.types.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<DocumentTypeCatalogItem?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.settings_catalog_document_types)) },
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
            items(types, key = { it.id }) { type ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { editing = type }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(type.name, style = MaterialTheme.typography.bodyLarge)
                        val subtitle = if (type.hasExpiry) {
                            stringResource(R.string.catalog_document_type_expiry_summary, type.alertDays.ifBlank { "—" })
                        } else {
                            stringResource(R.string.document_status_no_expiry)
                        }
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = type.isActive, onCheckedChange = { viewModel.save(type.id, type.toInput().copy(isActive = it)) })
                }
                HorizontalDivider()
            }
        }
    }

    if (showAdd) {
        DocumentTypeFormDialog(initial = null, onDismiss = { showAdd = false }, onSave = { input -> viewModel.save(null, input) })
    }
    editing?.let { type ->
        DocumentTypeFormDialog(initial = type, onDismiss = { editing = null }, onSave = { input -> viewModel.save(type.id, input) })
    }
}

private fun DocumentTypeCatalogItem.toInput() = DocumentTypeInput(name = name, hasExpiry = hasExpiry, alertDays = alertDays, isActive = isActive)

@Composable
private fun DocumentTypeFormDialog(initial: DocumentTypeCatalogItem?, onDismiss: () -> Unit, onSave: (DocumentTypeInput) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var hasExpiry by remember { mutableStateOf(initial?.hasExpiry ?: true) }
    var alertDays by remember { mutableStateOf(initial?.alertDays.orEmpty()) }
    var isActive by remember { mutableStateOf(initial?.isActive ?: true) }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.catalog_add_document_type_title else R.string.catalog_edit_document_type_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60); nameError = false },
                    label = { Text(stringResource(R.string.catalog_field_name)) },
                    singleLine = true,
                    isError = nameError,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.catalog_document_type_has_expiry), modifier = Modifier.weight(1f))
                    Switch(checked = hasExpiry, onCheckedChange = { hasExpiry = it })
                }
                if (hasExpiry) {
                    OutlinedTextField(
                        value = alertDays,
                        onValueChange = { alertDays = it.filter { c -> c.isDigit() || c == ',' }.take(20) },
                        label = { Text(stringResource(R.string.catalog_document_type_alert_days)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        stringResource(R.string.catalog_document_type_alert_days_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                    onSave(DocumentTypeInput(name = name, hasExpiry = hasExpiry, alertDays = if (hasExpiry) alertDays else "", isActive = isActive))
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
