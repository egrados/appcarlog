package com.egrados.carlog.data.auth

import android.content.Context
import kotlinx.coroutines.flow.StateFlow

/** Estado de la sesión del usuario. */
sealed interface AuthState {
    /** Todavía se está leyendo la sesión guardada. */
    data object Loading : AuthState

    data object SignedOut : AuthState

    data class SignedIn(
        val userId: String,
        val email: String?,
        val displayName: String?,
    ) : AuthState
}

sealed interface SignInResult {
    data object Success : SignInResult

    /** El usuario cerró el selector de cuentas. */
    data object Cancelled : SignInResult

    data class Failure(val message: String) : SignInResult
}

/** Inicio de sesión con Google sobre Supabase Auth (sección 4 de la especificación). */
interface AuthRepository {
    val authState: StateFlow<AuthState>

    /** Identificador del usuario con sesión iniciada; disponible también sin conexión. */
    fun currentUserId(): String?

    /** true si hay una sesión válida para hablar con Supabase (necesaria para sincronizar). */
    fun hasRemoteSession(): Boolean

    /** Abre el selector de cuentas de Google y crea/abre la sesión en Supabase. */
    suspend fun signInWithGoogle(activityContext: Context): SignInResult

    /** Cierra la sesión. La limpieza de datos locales la hace [AccountManager]. */
    suspend fun signOut()
}
