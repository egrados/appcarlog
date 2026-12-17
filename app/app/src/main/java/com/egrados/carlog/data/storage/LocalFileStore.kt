package com.egrados.carlog.data.storage

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Copia local de los archivos adjuntos (sección 18.3: "la copia local es obligatoria para que
 * el QR pueda mostrarse sin conexión"), en el almacenamiento privado de la aplicación.
 */
@Singleton
class LocalFileStore @Inject constructor(@ApplicationContext private val context: Context) {

    /** Guarda [bytes] como una imagen del documento [documentId] y devuelve la ruta local. */
    fun saveDocumentImage(documentId: String, fileId: String, mimeType: String, bytes: ByteArray): String =
        save("documents", documentId, fileId, mimeType, bytes)

    /** Guarda [bytes] como una imagen del mantenimiento [maintenanceId] y devuelve la ruta local. */
    fun saveMaintenanceImage(maintenanceId: String, fileId: String, mimeType: String, bytes: ByteArray): String =
        save("maintenances", maintenanceId, fileId, mimeType, bytes)

    private fun save(category: String, ownerId: String, fileId: String, mimeType: String, bytes: ByteArray): String {
        val dir = File(context.filesDir, "$category/$ownerId").apply { mkdirs() }
        val file = File(dir, "$fileId.${extensionFor(mimeType)}")
        file.writeBytes(bytes)
        return file.absolutePath
    }

    fun delete(localPath: String?) {
        if (localPath != null) runCatching { File(localPath).delete() }
    }

    fun extensionFor(mimeType: String): String = if (mimeType == "image/png") "png" else "jpg"
}
