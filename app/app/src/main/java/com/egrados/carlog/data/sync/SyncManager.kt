package com.egrados.carlog.data.sync

import com.egrados.carlog.data.auth.AuthRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Garantiza que solo haya una sincronización a la vez (el motor no es reentrante) y expone su
 * estado a la interfaz. Sin sesión iniciada no sincroniza.
 */
@Singleton
class SyncManager @Inject constructor(
    private val engine: SyncEngine,
    private val auth: AuthRepository,
) {
    private val mutex = Mutex()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _lastOutcome = MutableStateFlow<SyncOutcome?>(null)
    val lastOutcome: StateFlow<SyncOutcome?> = _lastOutcome.asStateFlow()

    /**
     * Ejecuta una sincronización.
     *
     * @param wait si ya hay una en curso: `true` espera a que termine y ejecuta otra (para
     * cuando se necesita el resultado, como al preparar el espacio del usuario); `false`
     * la omite y devuelve null.
     */
    suspend fun syncNow(wait: Boolean = false): SyncOutcome? {
        if (!auth.hasRemoteSession()) return SyncOutcome.AuthRequired
        if (!wait && !mutex.tryLock()) return null
        if (wait) mutex.lock()
        try {
            _running.value = true
            val outcome = engine.run()
            _lastOutcome.value = outcome
            return outcome
        } finally {
            _running.value = false
            mutex.unlock()
        }
    }
}
