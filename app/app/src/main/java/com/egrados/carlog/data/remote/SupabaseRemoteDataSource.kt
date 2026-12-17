package com.egrados.carlog.data.remote

import com.egrados.carlog.data.sync.RemoteDataSource
import com.egrados.carlog.data.sync.RemoteException
import com.egrados.carlog.data.sync.SyncCursor
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Acceso a las tablas de Supabase mediante su API REST (PostgREST). Los permisos los da RLS. */
@Singleton
class SupabaseRemoteDataSource @Inject constructor(
    private val client: SupabaseClient,
) : RemoteDataSource {

    override suspend fun upsert(table: String, rows: List<JsonObject>): List<JsonObject> = remoteCall {
        client.postgrest.from(table)
            .upsert(JsonArray(rows)) {
                onConflict = "id"
                select() // devuelve las filas tal como quedaron, con el updated_at del servidor
            }
            .decodeList<JsonObject>()
    }

    override suspend fun fetchChanges(table: String, after: SyncCursor?, limit: Int): List<JsonObject> = remoteCall {
        client.postgrest.from(table)
            .select {
                filter {
                    if (after != null) {
                        // Filas posteriores al cursor: updated_at mayor, o igual con id mayor.
                        or {
                            gt("updated_at", after.updatedAt)
                            and {
                                eq("updated_at", after.updatedAt)
                                gt("id", after.id)
                            }
                        }
                    }
                }
                order("updated_at", Order.ASCENDING)
                order("id", Order.ASCENDING)
                limit(limit.toLong())
            }
            .decodeList<JsonObject>()
    }
}

/**
 * Ejecuta una llamada a Supabase y traduce sus errores a [RemoteException], que es lo que
 * entiende el motor de sincronización. Internet caído y errores del servidor se reintentan;
 * un rechazo por datos inválidos no.
 */
internal suspend fun <T> remoteCall(block: suspend () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: RestException) {
    throw e.toRemoteException()
} catch (e: HttpRequestException) {
    throw RemoteException.Network(e)
} catch (e: HttpRequestTimeoutException) {
    throw RemoteException.Network(e)
} catch (e: IOException) {
    throw RemoteException.Network(e)
}

internal fun RestException.toRemoteException(): RemoteException {
    val detail = listOfNotNull(error.takeIf { it.isNotBlank() }, description).joinToString(": ")
    val message = detail.ifBlank { "Error $statusCode del servidor" }
    return when {
        statusCode == 401 -> RemoteException.Auth(message)
        statusCode == 408 || statusCode == 429 || statusCode >= 500 -> RemoteException.Server(statusCode, message)
        else -> RemoteException.Rejected(statusCode, message)
    }
}
