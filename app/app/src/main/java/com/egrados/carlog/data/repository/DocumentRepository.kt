package com.egrados.carlog.data.repository

import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.local.dao.DocumentTypeDao
import com.egrados.carlog.data.local.dao.VehicleDao
import com.egrados.carlog.data.local.dao.VehicleDocumentDao
import com.egrados.carlog.data.local.dao.VehicleDocumentFileDao
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.VehicleDocumentEntity
import com.egrados.carlog.data.local.entity.VehicleDocumentFileEntity
import com.egrados.carlog.data.storage.FileStorage
import com.egrados.carlog.data.storage.LocalFileStore
import com.egrados.carlog.data.sync.SyncTrigger
import com.egrados.carlog.domain.model.DocumentField
import com.egrados.carlog.domain.model.DocumentImage
import com.egrados.carlog.domain.model.DocumentImageResult
import com.egrados.carlog.domain.model.DocumentInput
import com.egrados.carlog.domain.model.DocumentSaveResult
import com.egrados.carlog.domain.model.DocumentType
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.FileKind
import com.egrados.carlog.domain.model.GlobalDocumentRecord
import com.egrados.carlog.domain.model.MAX_IMAGES_PER_DOCUMENT
import com.egrados.carlog.domain.model.VehicleDocument
import com.egrados.carlog.util.IdGenerator
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Documentos del vehículo (sección 18): tipos, CRUD, renovación y su vencimiento. */
interface DocumentRepository {
    /** Tipos de documento activos del maestro, para elegir al registrar (sección 18.1). */
    suspend fun getDocumentTypes(): List<DocumentType>

    /** Documentos vigentes de un vehículo, para el resumen en su detalle. */
    fun observeByVehicle(vehicleId: String): Flow<List<VehicleDocument>>

    /** Historial global (sección 21), con filtros opcionales por vehículo y tipo. */
    fun observeAll(vehicleId: String?, documentTypeId: String?, includeHistorical: Boolean): Flow<List<GlobalDocumentRecord>>

    suspend fun getDetail(id: String): VehicleDocument?

    suspend fun add(vehicleId: String, input: DocumentInput): DocumentSaveResult

    suspend fun update(id: String, input: DocumentInput): DocumentSaveResult

    /**
     * Renueva el documento (sección 18.4): crea uno nuevo con los datos de [input] y marca el
     * actual como histórico (deja de generar alertas, pero se conserva con sus archivos y QR).
     */
    suspend fun renew(id: String, input: DocumentInput): DocumentSaveResult

    suspend fun delete(id: String)

    /** Imágenes adjuntas al documento (por ejemplo, el QR del SOAT o la tarjeta de propiedad). */
    fun observeImages(documentId: String): Flow<List<DocumentImage>>

    /**
     * Adjunta una imagen ya leída en memoria (hasta [MAX_IMAGES_PER_DOCUMENT] por documento,
     * sección 18.3): guarda una copia local obligatoria y, si hay red, intenta subirla a
     * Supabase Storage de una vez; si falla, queda pendiente y se puede reintentar más tarde.
     */
    suspend fun addImage(documentId: String, bytes: ByteArray, mimeType: String): DocumentImageResult

    suspend fun deleteImage(imageId: String)
}

@Singleton
class DocumentRepositoryImpl @Inject constructor(
    private val documentDao: VehicleDocumentDao,
    private val documentTypeDao: DocumentTypeDao,
    private val fileDao: VehicleDocumentFileDao,
    private val vehicleDao: VehicleDao,
    private val auth: AuthRepository,
    private val fileStorage: FileStorage,
    private val localFileStore: LocalFileStore,
    private val syncTrigger: SyncTrigger,
    private val clock: Clock,
    private val ids: IdGenerator,
) : DocumentRepository {

    override suspend fun getDocumentTypes(): List<DocumentType> = documentTypeDao.getActive().map { it.toDomain() }

    override fun observeByVehicle(vehicleId: String): Flow<List<VehicleDocument>> =
        documentDao.observeCurrentByVehicle(vehicleId).map { rows -> rows.map { it.toDomain(LocalDate.now(clock)) } }

    override fun observeAll(vehicleId: String?, documentTypeId: String?, includeHistorical: Boolean): Flow<List<GlobalDocumentRecord>> =
        documentDao.observeAllHistory(vehicleId, documentTypeId, includeHistorical)
            .map { rows -> rows.map { it.toDomain(LocalDate.now(clock)) } }

    override suspend fun getDetail(id: String): VehicleDocument? = documentDao.getDetailRow(id)?.toDomain(LocalDate.now(clock))

    override suspend fun add(vehicleId: String, input: DocumentInput): DocumentSaveResult {
        if (vehicleDao.getById(vehicleId) == null) return DocumentSaveResult.NotFound
        val type = documentTypeDao.getById(input.documentTypeId)
            ?: return DocumentSaveResult.Invalid(mapOf(DocumentField.DOCUMENT_TYPE to FieldError.REQUIRED))

        val userId = requireUserId()
        val now = clock.instant()
        val id = ids.newId()
        documentDao.upsert(buildEntity(id, userId, vehicleId, type.hasExpiry, input, replacedById = null, now, now))
        syncTrigger.requestSync()
        return DocumentSaveResult.Saved(id)
    }

    override suspend fun update(id: String, input: DocumentInput): DocumentSaveResult {
        val existing = documentDao.getById(id) ?: return DocumentSaveResult.NotFound
        val type = documentTypeDao.getById(input.documentTypeId)
            ?: return DocumentSaveResult.Invalid(mapOf(DocumentField.DOCUMENT_TYPE to FieldError.REQUIRED))

        val now = clock.instant()
        documentDao.upsert(
            buildEntity(id, existing.userId, existing.vehicleId, type.hasExpiry, input, existing.replacedById, existing.createdAt, now),
        )
        syncTrigger.requestSync()
        return DocumentSaveResult.Saved(id)
    }

    override suspend fun renew(id: String, input: DocumentInput): DocumentSaveResult {
        val existing = documentDao.getById(id) ?: return DocumentSaveResult.NotFound
        val type = documentTypeDao.getById(input.documentTypeId)
            ?: return DocumentSaveResult.Invalid(mapOf(DocumentField.DOCUMENT_TYPE to FieldError.REQUIRED))

        val now = clock.instant()
        val newId = ids.newId()
        documentDao.upsert(buildEntity(newId, existing.userId, existing.vehicleId, type.hasExpiry, input, replacedById = null, now, now))
        documentDao.upsert(existing.copy(replacedById = newId, updatedAt = now, syncState = SyncState.PENDING))
        syncTrigger.requestSync()
        return DocumentSaveResult.Saved(newId)
    }

    override suspend fun delete(id: String) {
        val existing = documentDao.getById(id) ?: return
        val now = clock.instant()
        val images = fileDao.getByDocument(id)

        documentDao.upsert(existing.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING))
        images.forEach { image ->
            image.storagePath?.let { fileStorage.delete(it) }
            localFileStore.delete(image.localPath)
            fileDao.upsert(image.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING))
        }
        syncTrigger.requestSync()
    }

    private fun buildEntity(
        id: String,
        userId: String,
        vehicleId: String,
        hasExpiry: Boolean,
        input: DocumentInput,
        replacedById: String?,
        createdAt: java.time.Instant,
        updatedAt: java.time.Instant,
    ) = VehicleDocumentEntity(
        id = id,
        userId = userId,
        vehicleId = vehicleId,
        documentTypeId = input.documentTypeId,
        number = input.number?.trim()?.takeIf { it.isNotEmpty() },
        issueDate = input.issueDate,
        expiryDate = if (hasExpiry) input.expiryDate else null,
        notes = input.notes?.trim()?.takeIf { it.isNotEmpty() },
        replacedById = replacedById,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = null,
        syncState = SyncState.PENDING,
    )

    override fun observeImages(documentId: String): Flow<List<DocumentImage>> =
        fileDao.observeByDocument(documentId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun addImage(documentId: String, bytes: ByteArray, mimeType: String): DocumentImageResult {
        val document = documentDao.getById(documentId) ?: return DocumentImageResult.NotFound
        if (fileDao.countByDocument(documentId) >= MAX_IMAGES_PER_DOCUMENT) return DocumentImageResult.LimitReached

        val userId = requireUserId()
        val now = clock.instant()
        val id = ids.newId()
        val localPath = localFileStore.saveDocumentImage(documentId, id, mimeType, bytes)
        val remotePath = "$userId/${document.vehicleId}/$documentId/$id.${localFileStore.extensionFor(mimeType)}"
        val uploaded = fileStorage.upload(remotePath, bytes, mimeType).isSuccess

        fileDao.upsert(
            VehicleDocumentFileEntity(
                id = id, userId = userId, documentId = documentId, kind = FileKind.PHOTO, mimeType = mimeType,
                sizeBytes = bytes.size.toLong(), localPath = localPath, storagePath = if (uploaded) remotePath else null,
                qrContent = null, createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
        return DocumentImageResult.Saved(id)
    }

    override suspend fun deleteImage(imageId: String) {
        val existing = fileDao.getById(imageId) ?: return
        existing.storagePath?.let { fileStorage.delete(it) }
        localFileStore.delete(existing.localPath)
        fileDao.upsert(existing.copy(deletedAt = clock.instant(), updatedAt = clock.instant(), syncState = SyncState.PENDING))
        syncTrigger.requestSync()
    }

    private fun requireUserId(): String = requireNotNull(auth.currentUserId()) { "No hay una sesión iniciada" }
}
