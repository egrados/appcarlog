package com.egrados.carlog.ui.vehicles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.repository.MileageRepository
import com.egrados.carlog.domain.model.MileageEntry
import com.egrados.carlog.domain.model.MileageResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MileageHistoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val mileage: MileageRepository,
) : ViewModel() {

    private val vehicleId: String = checkNotNull(savedStateHandle.get<String>("id"))

    val readings: StateFlow<List<MileageEntry>> = mileage.observeReadings(vehicleId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun updateReading(id: String, km: Int): MileageResult = mileage.updateReading(id, km)

    fun deleteReading(id: String) {
        viewModelScope.launch { mileage.deleteReading(id) }
    }
}

/** Historial completo de kilometraje, con corrección y eliminación de lecturas manuales (sección 5). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MileageHistoryScreen(
    onBack: () -> Unit,
    viewModel: MileageHistoryViewModel = hiltViewModel(),
) {
    val readings by viewModel.readings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<MileageEntry?>(null) }
    var deleting by remember { mutableStateOf<MileageEntry?>(null) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.km_history_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            items(readings, key = { it.id }) { entry ->
                MileageRow(
                    entry = entry,
                    modifier = Modifier
                        .clickable(enabled = entry.isEditable) { editing = entry }
                        .padding(vertical = 12.dp),
                )
                HorizontalDivider()
            }
        }
    }

    editing?.let { entry ->
        KmInputDialog(
            title = stringResource(R.string.km_dialog_edit_title),
            initialKm = entry.km,
            onDismiss = { editing = null },
            onConfirm = { km -> viewModel.updateReading(entry.id, km) },
            onDelete = {
                editing = null
                deleting = entry
            },
        )
    }
    deleting?.let { entry ->
        ConfirmDialog(
            title = stringResource(R.string.km_reading_delete_title),
            message = stringResource(R.string.km_reading_delete_message),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                viewModel.deleteReading(entry.id)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}
