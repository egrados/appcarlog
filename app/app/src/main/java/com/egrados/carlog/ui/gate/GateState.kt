package com.egrados.carlog.ui.gate

import com.egrados.carlog.data.auth.AuthState

/** Estado de la preparación del espacio del usuario tras iniciar sesión. */
sealed interface PrepareState {
    data object Idle : PrepareState
    data object Running : PrepareState
    data object NoConnection : PrepareState
    data class Failed(val message: String) : PrepareState
}

/** Pantalla que corresponde mostrar al abrir la aplicación. */
sealed interface GateState {
    /** Leyendo la sesión guardada. */
    data object Loading : GateState

    /** Sin sesión: pantalla de inicio de sesión con Google. */
    data object SignedOut : GateState

    /** Con sesión pero sin datos locales: "Preparando tu espacio...". */
    data class Preparing(val prepare: PrepareState) : GateState

    /** Todo listo: dashboard y navegación principal. */
    data object Ready : GateState
}

/**
 * Decide qué pantalla mostrar (secciones 4 y 25.1): tras el primer inicio de sesión se prepara
 * el espacio; una vez que existen los datos locales, la aplicación funciona sin conexión.
 */
fun computeGate(auth: AuthState, hasLocalSettings: Boolean, prepare: PrepareState): GateState = when (auth) {
    AuthState.Loading -> GateState.Loading
    AuthState.SignedOut -> GateState.SignedOut
    is AuthState.SignedIn ->
        if (hasLocalSettings) GateState.Ready else GateState.Preparing(prepare)
}
