package com.egrados.carlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.egrados.carlog.data.local.entity.VehicleDocumentFileEntity
import kotlinx.coroutines.flow.Flow

/** Archivos (imágenes) adjuntos a un documento (sección 18.3), hasta un máximo administrado por el repositorio. */
@Dao
interface VehicleDocumentFileDao {

    @Query("SELECT * FROM vehicle_document_files WHERE documentId = :documentId AND deletedAt IS NULL ORDER BY createdAt")
    fun observeByDocument(documentId: String): Flow<List<VehicleDocumentFileEntity>>

    /** Para poder limpiar los archivos (locales y de Storage) al eliminar el documento. */
    @Query("SELECT * FROM vehicle_document_files WHERE documentId = :documentId AND deletedAt IS NULL")
    suspend fun getByDocument(documentId: String): List<VehicleDocumentFileEntity>

    @Query("SELECT COUNT(*) FROM vehicle_document_files WHERE documentId = :documentId AND deletedAt IS NULL")
    suspend fun countByDocument(documentId: String): Int

    @Query("SELECT * FROM vehicle_document_files WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: String): VehicleDocumentFileEntity?

    @Upsert
    suspend fun upsert(file: VehicleDocumentFileEntity)
}
