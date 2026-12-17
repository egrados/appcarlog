package com.egrados.carlog.util

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object Formatters {

    private val dateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    /** "130,250 km", con separador de miles como en la especificación. */
    fun km(km: Int?): String = if (km == null) "—" else String.format(Locale.US, "%,d km", km)

    /** Solo el número con separador de miles, sin unidad. */
    fun number(value: Int): String = String.format(Locale.US, "%,d", value)

    /** "21/09/2026". */
    fun date(date: LocalDate): String = date.format(dateFormatter)

    /** "S/ 300.00": la moneda inicial de la especificación (sección 13), con aritmética entera. */
    fun money(cents: Long): String = String.format(Locale.US, "S/ %,d.%02d", cents / 100, cents % 100)

    /** "4.5", "1", "2.25": una cantidad de repuesto, sin ceros decimales innecesarios (sección 12.1). */
    fun quantity(value: Double): String =
        if (value == value.toLong().toDouble()) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        }
}
