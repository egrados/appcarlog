package com.egrados.carlog.ui.gate

import com.egrados.carlog.data.auth.AuthState
import org.junit.Assert.assertEquals
import org.junit.Test

class GateStateTest {

    private val signedIn = AuthState.SignedIn(userId = "u-1", email = "a@b.com", displayName = "Erick")

    @Test
    fun `mientras se lee la sesion se muestra la pantalla de carga`() {
        assertEquals(GateState.Loading, computeGate(AuthState.Loading, false, PrepareState.Idle))
    }

    @Test
    fun `sin sesion se pide iniciar sesion`() {
        assertEquals(GateState.SignedOut, computeGate(AuthState.SignedOut, false, PrepareState.Idle))
    }

    @Test
    fun `sin sesion se pide iniciar sesion aunque queden datos locales`() {
        assertEquals(GateState.SignedOut, computeGate(AuthState.SignedOut, true, PrepareState.Idle))
    }

    @Test
    fun `con sesion y sin datos locales se prepara el espacio`() {
        assertEquals(
            GateState.Preparing(PrepareState.Running),
            computeGate(signedIn, false, PrepareState.Running),
        )
    }

    @Test
    fun `la preparacion muestra el error o la falta de conexion`() {
        assertEquals(
            GateState.Preparing(PrepareState.NoConnection),
            computeGate(signedIn, false, PrepareState.NoConnection),
        )
        assertEquals(
            GateState.Preparing(PrepareState.Failed("x")),
            computeGate(signedIn, false, PrepareState.Failed("x")),
        )
    }

    @Test
    fun `con sesion y datos locales la aplicacion esta lista, incluso sin conexion`() {
        assertEquals(GateState.Ready, computeGate(signedIn, true, PrepareState.Idle))
        // Aunque un intento de preparación anterior hubiera fallado, si ya hay datos se entra.
        assertEquals(GateState.Ready, computeGate(signedIn, true, PrepareState.NoConnection))
    }
}
