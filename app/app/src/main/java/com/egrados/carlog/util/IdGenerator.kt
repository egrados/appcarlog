package com.egrados.carlog.util

import java.util.UUID
import javax.inject.Inject

/** Genera los identificadores únicos (UUID) de los registros; se inyecta para poder probar. */
fun interface IdGenerator {
    fun newId(): String
}

class UuidGenerator @Inject constructor() : IdGenerator {
    override fun newId(): String = UUID.randomUUID().toString()
}
