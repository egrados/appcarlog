package com.egrados.carlog.data.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.egrados.carlog.BuildConfig
import com.egrados.carlog.di.ApplicationScope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Singleton
class SupabaseAuthRepository @Inject constructor(
    private val client: SupabaseClient,
    @ApplicationScope scope: CoroutineScope,
) : AuthRepository {

    override val authState: StateFlow<AuthState> = client.auth.sessionStatus
        .map { status ->
            when (status) {
                is SessionStatus.Initializing -> AuthState.Loading
                is SessionStatus.Authenticated -> status.session.user.toSignedIn() ?: AuthState.SignedOut
                is SessionStatus.NotAuthenticated -> AuthState.SignedOut
                // No se pudo renovar la sesión (por ejemplo, sin conexión): si sigue guardada, se
                // conserva para poder trabajar sin conexión (sección 4).
                is SessionStatus.RefreshFailure ->
                    client.auth.currentUserOrNull().toSignedIn() ?: AuthState.SignedOut
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, AuthState.Loading)

    override fun currentUserId(): String? = client.auth.currentUserOrNull()?.id

    override fun hasRemoteSession(): Boolean = client.auth.currentSessionOrNull() != null

    override suspend fun signInWithGoogle(activityContext: Context): SignInResult {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
        if (webClientId.isBlank()) {
            return SignInResult.Failure(
                "Falta configurar el inicio de sesión con Google (google.webClientId en local.properties).",
            )
        }

        // Nonce: Google recibe su hash SHA-256 y Supabase el valor original, para que el token
        // de Google no pueda reutilizarse.
        val rawNonce = UUID.randomUUID().toString()
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(false)
            .setNonce(sha256Hex(rawNonce))
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()

        return try {
            val response = CredentialManager.create(activityContext).getCredential(activityContext, request)
            val credential = response.credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                return SignInResult.Failure("Tipo de credencial no compatible.")
            }
            val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
            client.auth.signInWith(IDToken) {
                idToken = googleToken.idToken
                provider = Google
                nonce = rawNonce
            }
            SignInResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            SignInResult.Cancelled
        } catch (e: NoCredentialException) {
            SignInResult.Failure("No hay una cuenta de Google en este dispositivo.")
        } catch (e: GetCredentialException) {
            SignInResult.Failure("No se pudo iniciar sesión con Google: ${e.message}")
        } catch (e: GoogleIdTokenParsingException) {
            SignInResult.Failure("Google entregó una credencial inválida.")
        } catch (e: RestException) {
            SignInResult.Failure("Supabase rechazó el inicio de sesión: ${e.description ?: e.error}")
        } catch (e: HttpRequestException) {
            SignInResult.Failure("Sin conexión. El primer inicio de sesión requiere Internet.")
        } catch (e: IOException) {
            SignInResult.Failure("Sin conexión. El primer inicio de sesión requiere Internet.")
        }
    }

    override suspend fun signOut() {
        client.auth.signOut()
    }

    private fun UserInfo?.toSignedIn(): AuthState.SignedIn? {
        val user = this ?: return null
        val metadata = user.userMetadata
        val name = listOf("full_name", "name")
            .firstNotNullOfOrNull { key -> (metadata?.get(key) as? JsonPrimitive)?.contentOrNull }
        return AuthState.SignedIn(userId = user.id, email = user.email, displayName = name)
    }

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
