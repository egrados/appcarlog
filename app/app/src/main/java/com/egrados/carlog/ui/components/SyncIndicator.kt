package com.egrados.carlog.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.R
import com.egrados.carlog.data.sync.SyncIndicator
import com.egrados.carlog.data.sync.SyncStatus
import com.egrados.carlog.data.sync.SyncStatusRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class SyncStatusViewModel @Inject constructor(
    repository: SyncStatusRepository,
) : ViewModel() {
    val status: StateFlow<SyncStatus?> = repository.status
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Indicador pequeño y discreto del estado de sincronización (sección 25.3). */
@Composable
fun SyncIndicator(modifier: Modifier = Modifier, viewModel: SyncStatusViewModel = hiltViewModel()) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    status?.let { SyncIndicatorContent(it, modifier) }
}

@Composable
fun SyncIndicatorContent(status: SyncStatus, modifier: Modifier = Modifier) {
    val offlineWithPending = !status.isOnline && status.indicator != SyncIndicator.SYNCED
    val (icon, label, tint) = when {
        status.indicator == SyncIndicator.SYNCING ->
            Triple(Icons.Outlined.CloudSync, stringResource(R.string.sync_syncing), MaterialTheme.colorScheme.primary)
        status.indicator == SyncIndicator.ERROR ->
            Triple(Icons.Outlined.ErrorOutline, stringResource(R.string.sync_error), MaterialTheme.colorScheme.error)
        offlineWithPending ->
            Triple(Icons.Outlined.CloudOff, stringResource(R.string.sync_pending, status.pendingCount), WARNING)
        !status.isOnline ->
            Triple(Icons.Outlined.CloudOff, stringResource(R.string.sync_offline), MaterialTheme.colorScheme.outline)
        status.indicator == SyncIndicator.PENDING ->
            Triple(Icons.Outlined.CloudQueue, stringResource(R.string.sync_pending, status.pendingCount), WARNING)
        else ->
            Triple(Icons.Outlined.CloudDone, stringResource(R.string.sync_synced), SUCCESS)
    }
    SyncBadge(icon = icon, label = label, tint = tint, modifier = modifier)
}

@Composable
private fun SyncBadge(icon: ImageVector, label: String, tint: Color, modifier: Modifier) {
    Row(
        modifier = modifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

private val SUCCESS = Color(0xFF2E7D32)
private val WARNING = Color(0xFFB26A00)
