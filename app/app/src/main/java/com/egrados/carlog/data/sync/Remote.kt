package com.egrados.carlog.data.sync

import kotlinx.serialization.json.JsonObject

/** Hasta dónde se descargó una tabla: la última fila recibida, ordenada por (updated_at, id). */
data class SyncCursor(val updatedAt: String, val id: String)

/** Errores del servidor remoto, clasificados según lo que debe hacer la sincronización. */
sealed class RemoteException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Sin conexión o tiempo agotado: los datos se conservan y se reintenta más tarde. */
    class Network(cause: Throwable) : RemoteException("Sin conexión con el servidor", cause)

    /** Sesión inválida o expirada: hay que volver a iniciar sesión. */
    class Auth(message: String) : RemoteException(message)

    /** El servidor rechazó los datos (validación, seguridad, integridad): reintentar igual no sirve. */
    class Rejected(val statusCode: Int, message: String) : RemoteException(message)

    /** Error temporal del servidor: se reintenta más tarde. */
    class Server(val statusCode: Int, message: String) : RemoteException(message)
}

/** Acceso remoto a las tablas de Supabase; se abstrae para poder probar la sincronización. */
interface RemoteDataSource {
    /**
     * Envía las filas (upsert por `id`) y devuelve las filas tal como quedaron en el servidor,
     * con su `updated_at` definitivo.
     */
    suspend fun upsert(table: String, rows: List<JsonObject>): List<JsonObject>

    /** Filas modificadas después de [after], ordenadas por (updated_at, id), hasta [limit]. */
    suspend fun fetchChanges(table: String, after: SyncCursor?, limit: Int): List<JsonObject>
}

/** Guarda el cursor de descarga de cada tabla. */
interface CursorStore {
    suspend fun get(table: String): SyncCursor?
    suspend fun set(table: String, cursor: SyncCursor)
    suspend fun clear()
}

/** Ejecuta un bloque de forma atómica (en Room, una transacción). */
interface TransactionRunner {
    suspend fun <T> run(block: suspend () -> T): T
}
