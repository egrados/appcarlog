package com.egrados.carlog.data.sync

import android.content.Context
import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.auth.AuthState
import com.egrados.carlog.data.auth.SignInResult
import com.egrados.carlog.data.local.entity.SyncState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncManagerTest {

    private class FakeAuth(var userId: String?) : AuthRepository {
        override val authState: StateFlow<AuthState> = MutableStateFlow(AuthState.Loading)
        override fun currentUserId() = userId
        override fun hasRemoteSession() = userId != null
        override suspend fun signInWithGoogle(activityContext: Context): SignInResult = SignInResult.Cancelled
        override suspend fun signOut() {
            userId = null
        }
    }

    private val remote = FakeRemote()
    private val vehicles = FakeTable("vehicles")

    private fun manager(userId: String?) = SyncManager(
        engine = SyncEngine(listOf(vehicles), remote, FakeCursorStore(), DirectTransactions()),
        auth = FakeAuth(userId),
    )

    @Test
    fun `sin sesion no sincroniza y pide iniciar sesion`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))

        val outcome = manager(userId = null).syncNow()

        assertEquals(SyncOutcome.AuthRequired, outcome)
        assertTrue(remote.upsertCalls.isEmpty())
        assertEquals(SyncState.PENDING, vehicles.state("v1"))
    }

    @Test
    fun `con sesion ejecuta la sincronizacion y guarda el resultado`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))
        val manager = manager(userId = "u-1")

        val outcome = manager.syncNow()

        assertEquals(SyncOutcome.Completed(pushed = 1, pulled = 1, rejected = 0), outcome)
        assertEquals(outcome, manager.lastOutcome.value)
        assertFalse(manager.running.value)
    }

    @Test
    fun `si ya hay una sincronizacion en curso la segunda se omite`() = runTest {
        vehicles.edit("v1", mapOf("plate" to "ABC-123"))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        remote.onUpsert = { _, _ ->
            started.complete(Unit)
            kotlinx.coroutines.runBlocking { release.await() }
            null
        }
        val manager = manager(userId = "u-1")

        val first = async(kotlinx.coroutines.Dispatchers.Default) { manager.syncNow() }
        started.await()
        assertTrue(manager.running.value)

        val second = manager.syncNow(wait = false)
        assertNull(second)

        release.complete(Unit)
        assertTrue(first.await() is SyncOutcome.Completed)
        assertFalse(manager.running.value)
    }

    @Test
    fun `tras terminar se puede volver a sincronizar`() = runTest {
        val manager = manager(userId = "u-1")
        manager.syncNow()

        vehicles.edit("v2", mapOf("plate" to "XYZ-456"))
        val outcome = manager.syncNow()

        assertEquals(1, (outcome as SyncOutcome.Completed).pushed)
        assertEquals(
            listOf("v2"),
            remote.upsertCalls.last().second,
        )
        assertEquals(JsonObject::class, remote.data.getValue("vehicles").getValue("v2")::class)
    }
}
