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
import com.egrados.carlog.domain.model.PartCatalogInput
import com.egrados.carlog.domain.model.PartCatalogItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class PartCatalogViewModel @Inject constructor(private val catalog: CatalogRepository) : ViewModel() {

    val parts: StateFlow<List<PartCatalogItem>> = catalog.observeParts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(id: String?, input: PartCatalogInput) {
        viewModelScope.launch {
            if (id != null) catalog.updatePart(id, input) else catalog.addPart(input)
        }
    }
}

/** Administración del maestro de repuestos (sección 12 y 21). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartCatalogScreen(onBack: () -> Unit, viewModel: PartCatalogViewModel = hiltViewModel()) {
    val parts by viewModel.parts.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<PartCatalogItem?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.settings_catalog_parts)) },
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
            items(parts, key = { it.id }) { part ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { editing = part }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(part.name, style = MaterialTheme.typography.bodyLarge)
                        val subtitle = listOfNotNull(part.code, part.brand).joinToString(" · ")
                        if (subtitle.isNotBlank()) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(checked = part.isActive, onCheckedChange = { viewModel.save(part.id, part.toInput().copy(isActive = it)) })
                }
                HorizontalDivider()
            }
        }
    }

    if (showAdd) {
        PartFormDialog(initial = null, onDismiss = { showAdd = false }, onSave = { input -> viewModel.save(null, input) })
    }
    editing?.let { part ->
        PartFormDialog(initial = part, onDismiss = { editing = null }, onSave = { input -> viewModel.save(part.id, input) })
    }
}

private fun PartCatalogItem.toInput() = PartCatalogInput(name = name, code = code, brand = brand, description = description, isActive = isActive)

@Composable
private fun PartFormDialog(initial: PartCatalogItem?, onDismiss: () -> Unit, onSave: (PartCatalogInput) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var code by remember { mutableStateOf(initial?.code.orEmpty()) }
    var brand by remember { mutableStateOf(initial?.brand.orEmpty()) }
    var isActive by remember { mutableStateOf(initial?.isActive ?: true) }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.catalog_add_part_title else R.string.catalog_edit_part_title)) },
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
                    value = code,
                    onValueChange = { code = it.take(40) },
                    label = { Text(stringResource(R.string.catalog_field_code)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it.take(40) },
                    label = { Text(stringResource(R.string.catalog_field_brand)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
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
                    onSave(PartCatalogInput(name = name, code = code.ifBlank { null }, brand = brand.ifBlank { null }, isActive = isActive))
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
