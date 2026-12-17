package com.egrados.carlog.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.egrados.carlog.ui.gate.AppGateViewModel
import com.egrados.carlog.ui.gate.GateState
import com.egrados.carlog.ui.gate.LoginScreen
import com.egrados.carlog.ui.gate.PreparingScreen
import com.egrados.carlog.ui.gate.SplashScreen

/** Raíz de la interfaz: decide entre inicio de sesión, preparación del espacio y la aplicación. */
@Composable
fun AppRoot(viewModel: AppGateViewModel = hiltViewModel()) {
    val gate by viewModel.gate.collectAsStateWithLifecycle()
    val signIn by viewModel.signIn.collectAsStateWithLifecycle()
    val activity = LocalActivity.current

    when (val state = gate) {
        GateState.Loading -> SplashScreen()
        GateState.SignedOut -> LoginScreen(
            state = signIn,
            onSignInClick = { activity?.let(viewModel::signInWithGoogle) },
        )
        is GateState.Preparing -> PreparingScreen(
            state = state.prepare,
            onRetry = viewModel::retryPrepare,
            onSignOut = viewModel::signOut,
        )
        GateState.Ready -> CarLogApp()
    }
}
