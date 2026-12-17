package com.egrados.carlog.ui.gate

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.egrados.carlog.data.auth.AccountManager
import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.auth.AuthState
import com.egrados.carlog.data.auth.SignInResult
import com.egrados.carlog.data.bootstrap.BootstrapResult
import com.egrados.carlog.data.bootstrap.WorkspaceBootstrapper
import com.egrados.carlog.data.local.dao.SettingsDao
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Estado de la pantalla de inicio de sesión. */
data class SignInUi(
    val inProgress: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class AppGateViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val bootstrapper: WorkspaceBootstrapper,
    private val accountManager: AccountManager,
    settingsDao: SettingsDao,
) : ViewModel() {

    private val prepareState = MutableStateFlow<PrepareState>(PrepareState.Idle)
    private val hasLocalSettings = settingsDao.observe().map { it != null }.distinctUntilChanged()

    val gate: StateFlow<GateState> = combine(auth.authState, hasLocalSettings, prepareState, ::computeGate)
        .stateIn(viewModelScope, SharingStarted.Eagerly, GateState.Loading)

    private val _signIn = MutableStateFlow(SignInUi())
    val signIn: StateFlow<SignInUi> = _signIn

    init {
        // Al haber sesión pero no datos locales, se prepara el espacio automáticamente.
        viewModelScope.launch {
            combine(auth.authState, hasLocalSettings) { a, has -> a is AuthState.SignedIn && !has }
                .distinctUntilChanged()
                .collect { needsPrepare -> if (needsPrepare) prepare() }
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        if (_signIn.value.inProgress) return
        viewModelScope.launch {
            _signIn.value = SignInUi(inProgress = true)
            _signIn.value = when (val result = auth.signInWithGoogle(activityContext)) {
                SignInResult.Success, SignInResult.Cancelled -> SignInUi()
                is SignInResult.Failure -> SignInUi(error = result.message)
            }
        }
    }

    fun retryPrepare() {
        viewModelScope.launch { prepare() }
    }

    /** Cierra la sesión desde la pantalla de preparación (por ejemplo, tras un error). */
    fun signOut() {
        viewModelScope.launch {
            accountManager.signOut(force = true)
            prepareState.value = PrepareState.Idle
        }
    }

    private suspend fun prepare() {
        if (prepareState.value == PrepareState.Running) return
        prepareState.value = PrepareState.Running
        prepareState.value = when (val result = bootstrapper.prepare()) {
            BootstrapResult.Ready -> PrepareState.Idle
            BootstrapResult.NoConnection -> PrepareState.NoConnection
            is BootstrapResult.Failed -> PrepareState.Failed(result.message)
        }
    }
}
