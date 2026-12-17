package com.egrados.carlog.data.sync

/**
 * Pide una sincronización pronto. Los repositorios lo llaman después de escribir en Room; se
 * abstrae para poder probarlos sin WorkManager.
 */
fun interface SyncTrigger {
    fun requestSync()
}
