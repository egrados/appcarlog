package com.egrados.carlog.data.sync

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Lectura tipada de las filas JSON que entrega Supabase. Las columnas null llegan como JsonNull.

internal fun JsonObject.stringOrNull(key: String): String? = when (val value = this[key]) {
    null, JsonNull -> null
    is JsonPrimitive -> value.content
    else -> null
}

internal fun JsonObject.string(key: String): String =
    stringOrNull(key) ?: throw IllegalArgumentException("Falta el campo '$key' en la fila recibida")

internal fun JsonObject.intOrNull(key: String): Int? = stringOrNull(key)?.toInt()
internal fun JsonObject.int(key: String): Int = string(key).toInt()

internal fun JsonObject.longOrNull(key: String): Long? = stringOrNull(key)?.toLong()
internal fun JsonObject.long(key: String): Long = string(key).toLong()

internal fun JsonObject.doubleOrNull(key: String): Double? = stringOrNull(key)?.toDouble()
internal fun JsonObject.double(key: String): Double = string(key).toDouble()

internal fun JsonObject.bool(key: String): Boolean = string(key).toBooleanStrict()

internal fun JsonObject.dateOrNull(key: String): LocalDate? = stringOrNull(key)?.let(LocalDate::parse)
internal fun JsonObject.date(key: String): LocalDate = LocalDate.parse(string(key))

/** PostgreSQL entrega las marcas de tiempo con offset (por ejemplo, `+00:00`). */
internal fun parseInstant(text: String): Instant = OffsetDateTime.parse(text).toInstant()

internal fun JsonObject.instantOrNull(key: String): Instant? = stringOrNull(key)?.let(::parseInstant)
internal fun JsonObject.instant(key: String): Instant = parseInstant(string(key))

internal inline fun <reified T : Enum<T>> JsonObject.enumValue(key: String): T =
    enumValueOf<T>(string(key))

internal inline fun <reified T : Enum<T>> JsonObject.enumValueOrNull(key: String): T? =
    stringOrNull(key)?.let { enumValueOf<T>(it) }
