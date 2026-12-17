package com.egrados.carlog.data.repository

import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.local.dao.ActivityDao
import com.egrados.carlog.data.local.dao.DocumentTypeDao
import com.egrados.carlog.data.local.dao.PartDao
import com.egrados.carlog.data.local.dao.ServiceDao
import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.DocumentTypeEntity
import com.egrados.carlog.data.local.entity.PartEntity
import com.egrados.carlog.data.local.entity.ServiceActivityEntity
import com.egrados.carlog.data.local.entity.ServiceEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.sync.SyncTrigger
import com.egrados.carlog.data.sync.TransactionRunner
import com.egrados.carlog.domain.model.Activity
import com.egrados.carlog.domain.model.ActivityInput
import com.egrados.carlog.domain.model.CatalogSaveResult
import com.egrados.carlog.domain.model.DocumentTypeCatalogItem
import com.egrados.carlog.domain.model.DocumentTypeInput
import com.egrados.carlog.domain.model.PartCatalogInput
import com.egrados.carlog.domain.model.PartCatalogItem
import com.egrados.carlog.domain.model.ServiceCatalogItem
import com.egrados.carlog.domain.model.ServiceInput
import com.egrados.carlog.util.IdGenerator
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Administración de los maestros/catálogos (sección 21 de la especificación: Actividades,
 * Servicios, Repuestos y Tipos de documento), reunidos aquí porque comparten el mismo patrón
 * simple de alta/edición y no ameritan un repositorio propio cada uno.
 */
interface CatalogRepository {
    fun observeActivities(): Flow<List<Activity>>
    suspend fun addActivity(input: ActivityInput): CatalogSaveResult
    suspend fun updateActivity(id: String, input: ActivityInput): CatalogSaveResult

    fun observeServices(): Flow<List<ServiceCatalogItem>>
    suspend fun addService(input: ServiceInput): CatalogSaveResult
    suspend fun updateService(id: String, input: ServiceInput): CatalogSaveResult

    fun observeParts(): Flow<List<PartCatalogItem>>
    suspend fun addPart(input: PartCatalogInput): CatalogSaveResult
    suspend fun updatePart(id: String, input: PartCatalogInput): CatalogSaveResult

    fun observeDocumentTypes(): Flow<List<DocumentTypeCatalogItem>>
    suspend fun addDocumentType(input: DocumentTypeInput): CatalogSaveResult
    suspend fun updateDocumentType(id: String, input: DocumentTypeInput): CatalogSaveResult
}

@Singleton
class CatalogRepositoryImpl @Inject constructor(
    private val activityDao: ActivityDao,
    private val serviceDao: ServiceDao,
    private val partDao: PartDao,
    private val documentTypeDao: DocumentTypeDao,
    private val auth: AuthRepository,
    private val transactions: TransactionRunner,
    private val syncTrigger: SyncTrigger,
    private val clock: Clock,
    private val ids: IdGenerator,
) : CatalogRepository {

    // --- Actividades ---

    override fun observeActivities(): Flow<List<Activity>> = activityDao.observeAll().map { it.map { e -> e.toDomain() } }

    override suspend fun addActivity(input: ActivityInput): CatalogSaveResult {
        if (input.name.isBlank()) return CatalogSaveResult.NameRequired
        val now = clock.instant()
        val id = ids.newId()
        activityDao.upsert(
            ActivityEntity(
                id = id, userId = requireUserId(), name = input.name.trim(), description = input.description?.trim()?.ifBlank { null },
                isActive = input.isActive, defaultIntervalKm = input.defaultIntervalKm,
                defaultIntervalTime = input.defaultInterval?.value, defaultIntervalUnit = input.defaultInterval?.unit,
                defaultRule = input.defaultRule, createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
        return CatalogSaveResult.Saved(id)
    }

    override suspend fun updateActivity(id: String, input: ActivityInput): CatalogSaveResult {
        if (input.name.isBlank()) return CatalogSaveResult.NameRequired
        val existing = activityDao.getById(id) ?: return CatalogSaveResult.NotFound
        activityDao.upsert(
            existing.copy(
                name = input.name.trim(), description = input.description?.trim()?.ifBlank { null }, isActive = input.isActive,
                defaultIntervalKm = input.defaultIntervalKm, defaultIntervalTime = input.defaultInterval?.value,
                defaultIntervalUnit = input.defaultInterval?.unit, defaultRule = input.defaultRule,
                updatedAt = clock.instant(), syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
        return CatalogSaveResult.Saved(id)
    }

    // --- Servicios ---

    override fun observeServices(): Flow<List<ServiceCatalogItem>> =
        serviceDao.observeAll().map { entities -> entities.map { it.toDomain(templateActivityIds(it.id)) } }

    private suspend fun templateActivityIds(serviceId: String): List<String> =
        serviceDao.getTemplateLinks(serviceId).sortedBy { it.sortOrder }.map { it.activityId }

    override suspend fun addService(input: ServiceInput): CatalogSaveResult {
        if (input.name.isBlank()) return CatalogSaveResult.NameRequired
        val userId = requireUserId()
        val now = clock.instant()
        val id = ids.newId()
        val links = buildLinks(id, userId, input.activityIds, now)
        transactions.run {
            serviceDao.upsert(
                ServiceEntity(
                    id = id, userId = userId, name = input.name.trim(), description = input.description?.trim()?.ifBlank { null },
                    type = input.type, isActive = input.isActive, createdAt = now, updatedAt = now, deletedAt = null,
                    syncState = SyncState.PENDING,
                ),
            )
            if (links.isNotEmpty()) serviceDao.upsertLinks(links)
        }
        syncTrigger.requestSync()
        return CatalogSaveResult.Saved(id)
    }

    override suspend fun updateService(id: String, input: ServiceInput): CatalogSaveResult {
        if (input.name.isBlank()) return CatalogSaveResult.NameRequired
        val existing = serviceDao.getById(id) ?: return CatalogSaveResult.NotFound
        val userId = existing.userId
        val now = clock.instant()
        val previousLinks = serviceDao.getTemplateLinks(id).map { it.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING) }
        val newLinks = buildLinks(id, userId, input.activityIds, now)
        transactions.run {
            serviceDao.upsert(
                existing.copy(
                    name = input.name.trim(), description = input.description?.trim()?.ifBlank { null }, type = input.type,
                    isActive = input.isActive, updatedAt = now, syncState = SyncState.PENDING,
                ),
            )
            if (previousLinks.isNotEmpty()) serviceDao.upsertLinks(previousLinks)
            if (newLinks.isNotEmpty()) serviceDao.upsertLinks(newLinks)
        }
        syncTrigger.requestSync()
        return CatalogSaveResult.Saved(id)
    }

    private fun buildLinks(serviceId: String, userId: String, activityIds: List<String>, now: java.time.Instant) =
        activityIds.mapIndexed { index, activityId ->
            ServiceActivityEntity(
                id = ids.newId(), userId = userId, serviceId = serviceId, activityId = activityId, sortOrder = index + 1,
                createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.PENDING,
            )
        }

    // --- Repuestos ---

    override fun observeParts(): Flow<List<PartCatalogItem>> = partDao.observeAll().map { it.map { e -> e.toCatalogDomain() } }

    override suspend fun addPart(input: PartCatalogInput): CatalogSaveResult {
        if (input.name.isBlank()) return CatalogSaveResult.NameRequired
        val now = clock.instant()
        val id = ids.newId()
        partDao.upsert(
            PartEntity(
                id = id, userId = requireUserId(), name = input.name.trim(), code = input.code?.trim()?.ifBlank { null },
                brand = input.brand?.trim()?.ifBlank { null }, description = input.description?.trim()?.ifBlank { null },
                isActive = input.isActive, createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
        return CatalogSaveResult.Saved(id)
    }

    override suspend fun updatePart(id: String, input: PartCatalogInput): CatalogSaveResult {
        if (input.name.isBlank()) return CatalogSaveResult.NameRequired
        val existing = partDao.getById(id) ?: return CatalogSaveResult.NotFound
        partDao.upsert(
            existing.copy(
                name = input.name.trim(), code = input.code?.trim()?.ifBlank { null }, brand = input.brand?.trim()?.ifBlank { null },
                description = input.description?.trim()?.ifBlank { null }, isActive = input.isActive,
                updatedAt = clock.instant(), syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
        return CatalogSaveResult.Saved(id)
    }

    // --- Tipos de documento ---

    override fun observeDocumentTypes(): Flow<List<DocumentTypeCatalogItem>> =
        documentTypeDao.observeAll().map { it.map { e -> e.toCatalogDomain() } }

    override suspend fun addDocumentType(input: DocumentTypeInput): CatalogSaveResult {
        if (input.name.isBlank()) return CatalogSaveResult.NameRequired
        val now = clock.instant()
        val id = ids.newId()
        documentTypeDao.upsert(
            DocumentTypeEntity(
                id = id, userId = requireUserId(), name = input.name.trim(), hasExpiry = input.hasExpiry,
                alertDays = input.alertDays.trim(), isActive = input.isActive, createdAt = now, updatedAt = now,
                deletedAt = null, syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
        return CatalogSaveResult.Saved(id)
    }

    override suspend fun updateDocumentType(id: String, input: DocumentTypeInput): CatalogSaveResult {
        if (input.name.isBlank()) return CatalogSaveResult.NameRequired
        val existing = documentTypeDao.getById(id) ?: return CatalogSaveResult.NotFound
        documentTypeDao.upsert(
            existing.copy(
                name = input.name.trim(), hasExpiry = input.hasExpiry, alertDays = input.alertDays.trim(),
                isActive = input.isActive, updatedAt = clock.instant(), syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
        return CatalogSaveResult.Saved(id)
    }

    private fun requireUserId(): String = requireNotNull(auth.currentUserId()) { "No hay una sesión iniciada" }
}
