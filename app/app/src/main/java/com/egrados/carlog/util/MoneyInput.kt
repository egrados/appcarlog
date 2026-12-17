package com.egrados.carlog.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Texto de un importe (soles) mientras el usuario lo teclea, y su conversión a céntimos
 * (sección 13: los importes se guardan con precisión exacta, nunca como punto flotante).
 * Se reutiliza también para cantidades decimales (sección 12.1, por ejemplo litros).
 */
object MoneyInput {

    /** Deja solo dígitos y, como mucho, un separador decimal (admite coma) con 2 cifras. */
    fun sanitize(raw: String): String {
        val normalized = raw.replace(',', '.')
        val firstDot = normalized.indexOf('.')
        val filtered = buildString {
            normalized.forEachIndexed { index, c ->
                if (c.isDigit() || (c == '.' && index == firstDot)) append(c)
            }
        }
        val parts = filtered.split('.', limit = 2)
        val whole = parts[0].take(7)
        return if (parts.size == 2) "$whole.${parts[1].take(2)}" else whole
    }

    /** Céntimos del texto ingresado; vacío se trata como 0. Null si no es un importe válido. */
    fun parseCents(text: String): Long? {
        if (text.isBlank()) return 0L
        val value = text.toBigDecimalOrNull() ?: return null
        if (value.signum() < 0) return null
        return value.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    /** Céntimos como texto editable, por ejemplo para prellenar un campo con un valor sugerido. */
    fun centsToInput(cents: Long): String = BigDecimal(cents).movePointLeft(2).setScale(2).toPlainString()
}
