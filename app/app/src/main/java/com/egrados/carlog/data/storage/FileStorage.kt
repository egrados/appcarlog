package com.egrados.carlog.data.storage

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.storage.storage
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Almacenamiento remoto de archivos (sección 26.1 de la especificación): una capa reemplazable
 * detrás de la cual está Supabase Storage hoy, para poder cambiar de servicio sin tocar el resto
 * de la aplicación.
 */
interface FileStorage {
    /** Sube [bytes] a [path] dentro del bucket privado del usuario; no lanza si falla (ver [Result]). */
    suspend fun upload(path: String, bytes: ByteArray, mimeType: String): Result<Unit>

    /** Elimina el archivo remoto; no lanza si ya no existe o falla (mejor esfuerzo). */
    suspend fun delete(path: String)
}

/** Bucket privado "documents" (creado por la migración SQL), con política RLS por carpeta de usuario. */
@Singleton
class SupabaseFileStorage @Inject constructor(private val client: SupabaseClient) : FileStorage {

    private val bucket get() = client.storage.from(BUCKET)

    override suspend fun upload(path: String, bytes: ByteArray, mimeType: String): Result<Unit> = runCatching {
        bucket.upload(path, bytes) { upsert = true }
        Unit
    }

    override suspend fun delete(path: String) {
        runCatching { bucket.delete(path) }
    }

    private companion object {
        const val BUCKET = "documents"
    }
}
