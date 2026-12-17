package com.egrados.carlog.ui.maintenance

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.egrados.carlog.data.repository.MaintenanceRepository
import com.egrados.carlog.data.repository.PlanRepository
import com.egrados.carlog.domain.model.MaintenanceRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ActivityHistoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    maintenance: MaintenanceRepository,
    private val plan: PlanRepository,
) : ViewModel() {

    private val vehicleId: String = checkNotNull(savedStateHandle.get<String>("id"))
    private val activityId: String = checkNotNull(savedStateHandle.get<String>("activityId"))

    var activityName by mutableStateOf("")
        private set

    val records: StateFlow<List<MaintenanceRecord>> = maintenance.observeByActivity(vehicleId, activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            activityName = plan.getActivity(activityId)?.name.orEmpty()
        }
    }
}

/** Historial de una actividad puntual (sección 14): cuándo fue la última vez y las anteriores. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityHistoryScreen(
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    viewModel: ActivityHistoryViewModel = hiltViewModel(),
) {
    val records by viewModel.records.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(viewModel.activityName) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        if (records.isEmpty()) {
            Text(
                stringResource(R.string.activity_history_empty),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(padding).padding(24.dp),
            )
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            items(records, key = { it.id }) { record ->
                MaintenanceListRow(
                    record = record,
                    modifier = Modifier.clickable { onOpenDetail(record.id) }.padding(vertical = 12.dp),
                )
                HorizontalDivider()
            }
        }
    }
}
