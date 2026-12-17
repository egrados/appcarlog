package com.egrados.carlog.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.egrados.carlog.data.auth.AccountManager
import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.auth.AuthState
import com.egrados.carlog.data.auth.SignOutResult
import com.egrados.carlog.data.repository.SettingsRepository
import com.egrados.carlog.domain.model.KmAlertType
import com.egrados.carlog.domain.model.UserSettings
import com.egrados.carlog.ui.vehicles.ConfirmDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsFormState(
    val workspaceName: String = "",
    val alertKmType: KmAlertType = KmAlertType.REMAINING,
    val alertKmValue: String = "",
    val alertDaysBefore: String = "",
    val pendingRepeatDays: String = "",
    val kmReminderEveryDays: String = "",
    val kmReminderHour: String = "",
    val notificationsEnabled: Boolean = true,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
)

sealed interface SignOutUiState {
    data object Idle : SignOutUiState
    data object InProgress : SignOutUiState
    data class Confirm(val pendingCount: Int) : SignOutUiState
    data object Done : SignOutUiState
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepo: SettingsRepository,
    private val accountManager: AccountManager,
    auth: AuthRepository,
) : ViewModel() {

    val authState: StateFlow<AuthState> = auth.authState

    private var loadedOnce = false

    /** Snapshot state de Compose: los campos de texto necesitan `mutableStateOf`, no un StateFlow. */
    var state by mutableStateOf(SettingsFormState())
        private set
    var signOutState by mutableStateOf<SignOutUiState>(SignOutUiState.Idle)
        private set

    init {
        viewModelScope.launch {
            settingsRepo.observe().collect { settings ->
                if (settings != null && !loadedOnce) {
                    loadedOnce = true
                    state = settings.toFormState()
                } else if (settings != null) {
                    // Ya se cargó: solo se refleja isLoading (los campos los controla el usuario).
                    state = state.copy(isLoading = false)
                }
            }
        }
    }

    fun onWorkspaceNameChange(v: String) = update { it.copy(workspaceName = v.take(60)) }
    fun onAlertKmTypeChange(v: KmAlertType) = update { it.copy(alertKmType = v) }
    fun onAlertKmValueChange(v: String) = update { it.copy(alertKmValue = v.digits(6)) }
    fun onAlertDaysBeforeChange(v: String) = update { it.copy(alertDaysBefore = v.digits(3)) }
    fun onPendingRepeatDaysChange(v: String) = update { it.copy(pendingRepeatDays = v.digits(3)) }
    fun onKmReminderEveryDaysChange(v: String) = update { it.copy(kmReminderEveryDays = v.digits(3)) }
    fun onKmReminderHourChange(v: String) = update { it.copy(kmReminderHour = v.digits(2).let { h -> if ((h.toIntOrNull() ?: 0) > 23) "23" else h }) }
    fun onNotificationsEnabledChange(v: Boolean) = update { it.copy(notificationsEnabled = v) }

    private fun String.digits(max: Int) = filter(Char::isDigit).take(max)
    private fun update(transform: (SettingsFormState) -> SettingsFormState) {
        state = transform(state)
    }

    fun save() {
        val s = state
        if (s.isSaving) return
        viewModelScope.launch {
            state = s.copy(isSaving = true)
            settingsRepo.update(
                UserSettings(
                    workspaceName = s.workspaceName.trim().ifBlank { "Mantenimientos" },
                    alertKmType = s.alertKmType,
                    alertKmValue = s.alertKmValue.toIntOrNull() ?: 500,
                    alertDaysBefore = s.alertDaysBefore.toIntOrNull() ?: 15,
                    pendingRepeatDays = s.pendingRepeatDays.toIntOrNull() ?: 7,
                    kmReminderEveryDays = s.kmReminderEveryDays.toIntOrNull() ?: 0,
                    kmReminderHour = s.kmReminderHour.toIntOrNull() ?: 9,
                    notificationsEnabled = s.notificationsEnabled,
                ),
            )
            state = state.copy(isSaving = false)
        }
    }

    fun signOut(force: Boolean = false) {
        viewModelScope.launch {
            signOutState = SignOutUiState.InProgress
            signOutState = when (val result = accountManager.signOut(force)) {
                SignOutResult.Done -> SignOutUiState.Done
                is SignOutResult.PendingChanges -> SignOutUiState.Confirm(result.count)
            }
        }
    }

    fun dismissSignOutConfirm() {
        signOutState = SignOutUiState.Idle
    }
}

private fun UserSettings.toFormState() = SettingsFormState(
    workspaceName = workspaceName,
    alertKmType = alertKmType,
    alertKmValue = alertKmValue.toString(),
    alertDaysBefore = alertDaysBefore.toString(),
    pendingRepeatDays = pendingRepeatDays.toString(),
    kmReminderEveryDays = kmReminderEveryDays.toString(),
    kmReminderHour = kmReminderHour.toString(),
    notificationsEnabled = notificationsEnabled,
    isLoading = false,
)

/** Configuración del usuario (secciones 16, 17, 19) y cierre de sesión (sección 4, 25.16). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenActivities: () -> Unit = {},
    onOpenServices: () -> Unit = {},
    onOpenParts: () -> Unit = {},
    onOpenDocumentTypes: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state = viewModel.state
    val authState by viewModel.authState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = { Text(stringResource(R.string.nav_settings)) }) },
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
            Text(stringResource(R.string.settings_section_workspace), style = MaterialTheme.typography.titleMedium)
            LabeledField(state.workspaceName, viewModel::onWorkspaceNameChange, stringResource(R.string.settings_field_workspace_name))

            HorizontalDivider()

            Text(stringResource(R.string.settings_section_alerts), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_alerts_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.alertKmType == KmAlertType.REMAINING,
                    onClick = { viewModel.onAlertKmTypeChange(KmAlertType.REMAINING) },
                    label = { Text(stringResource(R.string.plan_alert_km_remaining)) },
                )
                FilterChip(
                    selected = state.alertKmType == KmAlertType.PERCENT,
                    onClick = { viewModel.onAlertKmTypeChange(KmAlertType.PERCENT) },
                    label = { Text(stringResource(R.string.plan_alert_km_percent)) },
                )
            }
            NumberField(
                state.alertKmValue, viewModel::onAlertKmValueChange,
                stringResource(if (state.alertKmType == KmAlertType.PERCENT) R.string.plan_alert_value_percent else R.string.plan_alert_value_km),
            )
            NumberField(state.alertDaysBefore, viewModel::onAlertDaysBeforeChange, stringResource(R.string.plan_alert_days))
            NumberField(state.pendingRepeatDays, viewModel::onPendingRepeatDaysChange, stringResource(R.string.settings_field_pending_repeat))

            HorizontalDivider()

            Text(stringResource(R.string.settings_section_km_reminder), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_km_reminder_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NumberField(state.kmReminderEveryDays, viewModel::onKmReminderEveryDaysChange, stringResource(R.string.settings_field_km_reminder_days))
            NumberField(state.kmReminderHour, viewModel::onKmReminderHourChange, stringResource(R.string.settings_field_km_reminder_hour))

            HorizontalDivider()

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_notifications_switch), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = state.notificationsEnabled, onCheckedChange = viewModel::onNotificationsEnabledChange)
            }

            Button(onClick = viewModel::save, enabled = !state.isSaving, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(stringResource(R.string.action_save))
            }

            HorizontalDivider(modifier = Modifier.padding(top = 8.dp))

            Text(stringResource(R.string.settings_section_catalogs), style = MaterialTheme.typography.titleMedium)
            CatalogRow(stringResource(R.string.settings_catalog_activities), onOpenActivities)
            CatalogRow(stringResource(R.string.settings_catalog_services), onOpenServices)
            CatalogRow(stringResource(R.string.settings_catalog_parts), onOpenParts)
            CatalogRow(stringResource(R.string.settings_catalog_document_types), onOpenDocumentTypes)

            HorizontalDivider(modifier = Modifier.padding(top = 8.dp))

            Text(stringResource(R.string.settings_section_account), style = MaterialTheme.typography.titleMedium)
            if (authState is AuthState.SignedIn) {
                (authState as AuthState.SignedIn).email?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = { viewModel.signOut() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_sign_out), color = MaterialTheme.colorScheme.error)
            }

            Text("", modifier = Modifier.padding(bottom = 24.dp))
        }
    }

    when (val signOut = viewModel.signOutState) {
        is SignOutUiState.Confirm -> ConfirmDialog(
            title = stringResource(R.string.settings_sign_out_pending_title),
            message = stringResource(R.string.settings_sign_out_pending_message, signOut.pendingCount),
            confirmLabel = stringResource(R.string.action_sign_out),
            onConfirm = { viewModel.signOut(force = true) },
            onDismiss = viewModel::dismissSignOutConfirm,
        )
        else -> Unit
    }
}

@Composable
private fun CatalogRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

@Composable
private fun LabeledField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}
