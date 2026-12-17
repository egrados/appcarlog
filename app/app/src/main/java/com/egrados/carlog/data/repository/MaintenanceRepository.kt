package com.egrados.carlog.data.repository

import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.local.dao.ActivityDao
import com.egrados.carlog.data.local.dao.MaintenanceDao
import com.egrados.carlog.data.local.dao.MaintenanceFileDao
import com.egrados.carlog.data.local.dao.MileageDao
import com.egrados.carlog.data.local.dao.PartDao
import com.egrados.carlog.data.local.dao.ServiceDao
import com.egrados.carlog.data.local.dao.VehicleDao
import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.MaintenanceActivityEntity
import com.egrados.carlog.data.local.entity.MaintenanceEntity
import com.egrados.carlog.data.local.entity.MaintenanceFileEntity
import com.egrados.carlog.data.local.entity.MaintenancePartEntity
import com.egrados.carlog.data.local.entity.MileageReadingEntity
import com.egrados.carlog.data.local.entity.PartEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.storage.FileStorage
import com.egrados.carlog.data.storage.LocalFileStore
import com.egrados.carlog.data.sync.SyncTrigger
import com.egrados.carlog.data.sync.TransactionRunner
import com.egrados.carlog.domain.model.Activity
import com.egrados.carlog.domain.model.FileKind
import com.egrados.carlog.domain.model.GlobalMaintenanceRecord
import com.egrados.carlog.domain.model.MAX_IMAGES_PER_MAINTENANCE
import com.egrados.carlog.domain.model.MaintenanceDetail
import com.egrados.carlog.domain.model.MaintenanceEditActivity
import com.egrados.carlog.domain.model.MaintenanceEditData
import com.egrados.carlog.domain.model.MaintenanceImage
import com.egrados.carlog.domain.model.MaintenanceImageResult
import com.egrados.carlog.domain.model.MaintenanceInput
import com.egrados.carlog.domain.model.MaintenanceRecord
import com.egrados.carlog.domain.model.MaintenanceSaveResult
import com.egrados.carlog.domain.model.MaintenanceType
import com.egrados.carlog.domain.model.MileageSource
import com.egrados.carlog.domain.model.Part
import com.egrados.carlog.domain.model.PartInput
import com.egrados.carlog.domain.model.Service
import com.egrados.carlog.domain.usecase.MaintenanceValidator
import com.egrados.carlog.domain.usecase.MileageReading
import com.egrados.carlog.domain.usecase.MileageValidation
import com.egrados.carlog.domain.usecase.MileageValidator
import com.egrados.carlog.util.IdGenerator
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Registro de mantenimientos de un vehículo (secciones 9 a 14) y sus catálogos de apoyo. */
interface MaintenanceRepository {
    /** Historial de un vehículo, más reciente primero. */
    fun observeByVehicle(vehicleId: String): Flow<List<MaintenanceRecord>>

    /** Historial de una actividad puntual en un vehículo (sección 14), más reciente primero. */
    fun observeByActivity(vehicleId: String, activityId: String): Flow<List<MaintenanceRecord>>

    /** Historial de todos los vehículos (sección 21), con filtros opcionales por vehículo y por tipo. */
    fun observeAll(vehicleId: String?, type: MaintenanceType?): Flow<List<GlobalMaintenanceRecord>>

    /** Un mantenimiento con todo su detalle (sección 14); null si no existe o fue eliminado. */
    suspend fun getDetail(id: String): MaintenanceDetail?

    /** Datos de un mantenimiento para precargar el formulario al editarlo; null si no existe. */
    suspend fun getForEdit(id: String): MaintenanceEditData?

    /** Servicios (plantillas) activos de ese tipo, para elegir la plantilla al registrar. */
    suspend fun getServices(type: MaintenanceType): List<Service>

    /** Actividades esperadas de la plantilla de un servicio, en su orden (sección 7). */
    suspend fun getTemplateActivities(serviceId: String): List<Activity>

    /** Actividades activas del maestro, para agregar actividades adicionales (sección 9). */
    suspend fun getActivities(): List<Activity>

    /** Repuestos activos del maestro, como sugerencia al escribir el nombre (sección 12). */
    suspend fun getParts(): List<Part>

    /** Alta rápida de una actividad del maestro, sin salir del formulario (sección 9). */
    suspend fun createActivity(name: String): Activity

    /**
     * Registra el mantenimiento: la intervención, las actividades marcadas como realizadas, los
     * repuestos utilizados (se reutiliza o se crea el repuesto del maestro por nombre) y la
     * lectura de kilometraje que genera (sección 9, "Al guardar").
     */
    suspend fun add(vehicleId: String, input: MaintenanceInput): MaintenanceSaveResult

    /**
     * Edita un mantenimiento ya guardado (sección 9, "Editar y eliminar"): reemplaza sus actividades y
     * repuestos por los nuevos, y actualiza la lectura de kilometraje que generó. Como los vencimientos
     * se derivan del historial, se recalculan automáticamente sin ningún paso adicional.
     */
    suspend fun update(id: String, input: MaintenanceInput): MaintenanceSaveResult

    /** Elimina (lógicamente) el mantenimiento, sus actividades, repuestos y la lectura de kilometraje que generó. */
    suspend fun delete(id: String)

    /** Imágenes adjuntas al mantenimiento (por ejemplo, la boleta o una foto del repuesto). */
    fun observeImages(maintenanceId: String): Flow<List<MaintenanceImage>>

    /**
     * Adjunta una imagen ya leída en memoria (hasta [MAX_IMAGES_PER_MAINTENANCE], sección 9):
     * guarda una copia local obligatoria y, si hay red, intenta subirla a Supabase Storage de
     * una vez; si falla, queda pendiente y se puede reintentar más tarde.
     */
    suspend fun addImage(maintenanceId: String, bytes: ByteArray, mimeType: String): MaintenanceImageResult

    suspend fun deleteImage(imageId: String)
}

@Singleton
class MaintenanceRepositoryImpl @Inject constructor(
    private val maintenanceDao: MaintenanceDao,
    private val serviceDao: ServiceDao,
    private val activityDao: ActivityDao,
    private val partDao: PartDao,
    private val fileDao: MaintenanceFileDao,
    private val mileageDao: MileageDao,
    private val vehicleDao: VehicleDao,
    private val auth: AuthRepository,
    private val fileStorage: FileStorage,
    private val localFileStore: LocalFileStore,
    private val transactions: TransactionRunner,
    private val syncTrigger: SyncTrigger,
    private val clock: Clock,
    private val ids: IdGenerator,
) : MaintenanceRepository {

    override fun observeByVehicle(vehicleId: String): Flow<List<MaintenanceRecord>> =
        maintenanceDao.observeHistory(vehicleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeByActivity(vehicleId: String, activityId: String): Flow<List<MaintenanceRecord>> =
        maintenanceDao.observeByActivity(vehicleId, activityId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAll(vehicleId: String?, type: MaintenanceType?): Flow<List<GlobalMaintenanceRecord>> =
        maintenanceDao.observeAllHistory(vehicleId, type).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getDetail(id: String): MaintenanceDetail? {
        val row = maintenanceDao.getDetailRow(id) ?: return null
        val activityNames = maintenanceDao.getActivityNames(id)
        val parts = maintenanceDao.getPartUsage(id).map { it.toDomain() }
        return row.toDomain(activityNames, parts)
    }

    override suspend fun getForEdit(id: String): MaintenanceEditData? {
        val entity = maintenanceDao.getById(id) ?: return null
        val service = entity.serviceId?.let { serviceDao.getById(it)?.toDomain() }
        val templateIds = entity.serviceId?.let { serviceId ->
            serviceDao.getTemplateActivities(serviceId).map { it.id }.toSet()
        }.orEmpty()
        val activities = maintenanceDao.getActivities(id).mapNotNull { done ->
            activityDao.getById(done.activityId)?.let { activity ->
                MaintenanceEditActivity(activity.id, activity.name, fromTemplate = activity.id in templateIds)
            }
        }
        val parts = maintenanceDao.getPartUsage(id).map { PartInput(it.name, it.quantity, it.unitPriceCents, it.brandUsed, it.notes) }
        return MaintenanceEditData(
            id = entity.id,
            type = entity.type,
            service = service,
            date = entity.date,
            km = entity.km,
            description = entity.description,
            reason = entity.reason,
            workDone = entity.workDone,
            activities = activities,
            parts = parts,
            placeName = entity.placeName,
            district = entity.district,
            laborCostCents = entity.laborCostCents,
            partsCostCents = entity.partsCostCents,
            otherCostCents = entity.otherCostCents,
        )
    }

    override suspend fun getServices(type: MaintenanceType): List<Service> =
        serviceDao.getActiveByType(type).map { it.toDomain() }

    override suspend fun getTemplateActivities(serviceId: String): List<Activity> =
        serviceDao.getTemplateActivities(serviceId).map { it.toDomain() }

    override suspend fun getActivities(): List<Activity> = activityDao.getActive().map { it.toDomain() }

    override suspend fun getParts(): List<Part> = partDao.getActive().map { it.toDomain() }

    override suspend fun createActivity(name: String): Activity {
        val now = clock.instant()
        val entity = ActivityEntity(
            id = ids.newId(),
            userId = requireUserId(),
            name = name.trim(),
            description = null,
            isActive = true,
            defaultIntervalKm = null,
            defaultIntervalTime = null,
            defaultIntervalUnit = null,
            defaultRule = null,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            syncState = SyncState.PENDING,
        )
        activityDao.upsert(entity)
        syncTrigger.requestSync()
        return entity.toDomain()
    }

    override suspend fun add(vehicleId: String, input: MaintenanceInput): MaintenanceSaveResult {
        if (vehicleDao.getById(vehicleId) == null) return MaintenanceSaveResult.NotFound

        val fieldErrors = fieldErrors(input)
        if (fieldErrors.isNotEmpty()) return MaintenanceSaveResult.Invalid(fieldErrors)
        val km = requireNotNull(input.km) { "km ya fue validado" }

        val userId = requireUserId()
        val now = clock.instant()
        val maintenanceId = ids.newId()

        // Validación cronológica del kilometraje (sección 5): misma regla que una lectura manual.
        val existingReadings = mileageDao.getReadings(vehicleId).map { it.toReading() }
        kmValidation(existingReadings, MileageReading(maintenanceId, km, input.date, now))?.let { return it }

        val children = prepareChildren(maintenanceId, userId, now, input)
        val maintenanceEntity = buildEntity(
            id = maintenanceId, userId = userId, vehicleId = vehicleId, km = km, input = input,
            createdAt = now, updatedAt = now,
        )

        // Sección 5: cada mantenimiento genera su propia lectura de kilometraje (origen: mantenimiento).
        val mileageReading = MileageReadingEntity(
            id = ids.newId(),
            userId = userId,
            vehicleId = vehicleId,
            km = km,
            readingDate = input.date,
            recordedAt = now,
            source = MileageSource.MAINTENANCE,
            maintenanceId = maintenanceId,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            syncState = SyncState.PENDING,
        )

        transactions.run {
            if (children.newParts.isNotEmpty()) children.newParts.forEach { partDao.upsert(it) }
            maintenanceDao.upsertMaintenance(maintenanceEntity)
            if (children.activities.isNotEmpty()) maintenanceDao.upsertActivities(children.activities)
            if (children.parts.isNotEmpty()) maintenanceDao.upsertParts(children.parts)
            mileageDao.upsert(mileageReading)
        }
        syncTrigger.requestSync()
        return MaintenanceSaveResult.Saved(maintenanceId)
    }

    override suspend fun update(id: String, input: MaintenanceInput): MaintenanceSaveResult {
        val existing = maintenanceDao.getById(id) ?: return MaintenanceSaveResult.NotFound

        val fieldErrors = fieldErrors(input)
        if (fieldErrors.isNotEmpty()) return MaintenanceSaveResult.Invalid(fieldErrors)
        val km = requireNotNull(input.km) { "km ya fue validado" }

        val userId = requireUserId()
        val now = clock.instant()
        val reading = mileageDao.getByMaintenanceId(id)

        // Validación cronológica (sección 5), excluyendo la propia lectura que este mantenimiento generó.
        val existingReadings = mileageDao.getReadings(existing.vehicleId).map { it.toReading() }
        val candidateId = reading?.id ?: id
        kmValidation(existingReadings, MileageReading(candidateId, km, input.date, now))?.let { return it }

        val children = prepareChildren(id, userId, now, input)
        val updatedEntity = buildEntity(
            id = id, userId = userId, vehicleId = existing.vehicleId, km = km, input = input,
            createdAt = existing.createdAt, updatedAt = now,
        )
        val previousActivities = maintenanceDao.getActivities(id).map { it.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING) }
        val previousParts = maintenanceDao.getParts(id).map { it.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING) }

        transactions.run {
            if (children.newParts.isNotEmpty()) children.newParts.forEach { partDao.upsert(it) }
            maintenanceDao.upsertMaintenance(updatedEntity)
            if (previousActivities.isNotEmpty()) maintenanceDao.upsertActivities(previousActivities)
            if (children.activities.isNotEmpty()) maintenanceDao.upsertActivities(children.activities)
            if (previousParts.isNotEmpty()) maintenanceDao.upsertParts(previousParts)
            if (children.parts.isNotEmpty()) maintenanceDao.upsertParts(children.parts)
            reading?.let {
                mileageDao.upsert(it.copy(km = km, readingDate = input.date, updatedAt = now, syncState = SyncState.PENDING))
            }
        }
        syncTrigger.requestSync()
        return MaintenanceSaveResult.Saved(id)
    }

    override suspend fun delete(id: String) {
        val existing = maintenanceDao.getById(id) ?: return
        val now = clock.instant()
        val activities = maintenanceDao.getActivities(id).map { it.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING) }
        val parts = maintenanceDao.getParts(id).map { it.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING) }
        val reading = mileageDao.getByMaintenanceId(id)
        val images = fileDao.getByMaintenance(id)

        transactions.run {
            maintenanceDao.upsertMaintenance(existing.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING))
            if (activities.isNotEmpty()) maintenanceDao.upsertActivities(activities)
            if (parts.isNotEmpty()) maintenanceDao.upsertParts(parts)
            reading?.let { mileageDao.upsert(it.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING)) }
        }
        // Fuera de la transacción local: borrar en Storage es una llamada de red (igual que deleteImage).
        images.forEach { image ->
            image.storagePath?.let { fileStorage.delete(it) }
            localFileStore.delete(image.localPath)
            fileDao.upsert(image.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING))
        }
        syncTrigger.requestSync()
    }

    override fun observeImages(maintenanceId: String): Flow<List<MaintenanceImage>> =
        fileDao.observeByMaintenance(maintenanceId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun addImage(maintenanceId: String, bytes: ByteArray, mimeType: String): MaintenanceImageResult {
        val maintenance = maintenanceDao.getById(maintenanceId) ?: return MaintenanceImageResult.NotFound
        if (fileDao.countByMaintenance(maintenanceId) >= MAX_IMAGES_PER_MAINTENANCE) return MaintenanceImageResult.LimitReached

        val userId = requireUserId()
        val now = clock.instant()
        val id = ids.newId()
        val localPath = localFileStore.saveMaintenanceImage(maintenanceId, id, mimeType, bytes)
        val remotePath = "$userId/${maintenance.vehicleId}/$maintenanceId/$id.${localFileStore.extensionFor(mimeType)}"
        val uploaded = fileStorage.upload(remotePath, bytes, mimeType).isSuccess

        fileDao.upsert(
            MaintenanceFileEntity(
                id = id, userId = userId, maintenanceId = maintenanceId, kind = FileKind.RECEIPT, mimeType = mimeType,
                sizeBytes = bytes.size.toLong(), localPath = localPath, storagePath = if (uploaded) remotePath else null,
                createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
        return MaintenanceImageResult.Saved(id)
    }

    override suspend fun deleteImage(imageId: String) {
        val existing = fileDao.getById(imageId) ?: return
        existing.storagePath?.let { fileStorage.delete(it) }
        localFileStore.delete(existing.localPath)
        fileDao.upsert(existing.copy(deletedAt = clock.instant(), updatedAt = clock.instant(), syncState = SyncState.PENDING))
        syncTrigger.requestSync()
    }

    private fun MaintenanceFileEntity.toDomain() = MaintenanceImage(
        id = id, maintenanceId = maintenanceId, localPath = localPath.orEmpty(), isUploaded = storagePath != null,
    )

    private fun fieldErrors(input: MaintenanceInput) =
        MaintenanceValidator.validate(input.type, input.date, input.km, input.reason.orEmpty(), LocalDate.now(clock))

    private fun kmValidation(existing: List<MileageReading>, candidate: MileageReading): MaintenanceSaveResult? =
        when (val validation = MileageValidator.validate(existing, candidate)) {
            is MileageValidation.TooLow -> MaintenanceSaveResult.KmTooLow(validation.minKm)
            is MileageValidation.TooHigh -> MaintenanceSaveResult.KmTooHigh(validation.maxKm)
            MileageValidation.Valid -> null
        }

    private fun MileageReadingEntity.toReading() = MileageReading(id, km, readingDate, recordedAt)

    private fun buildEntity(
        id: String,
        userId: String,
        vehicleId: String,
        km: Int,
        input: MaintenanceInput,
        createdAt: Instant,
        updatedAt: Instant,
    ) = MaintenanceEntity(
        id = id,
        userId = userId,
        vehicleId = vehicleId,
        type = input.type,
        serviceId = input.serviceId,
        date = input.date,
        km = km,
        description = input.description?.trim()?.takeIf { it.isNotEmpty() },
        reason = input.reason?.trim()?.takeIf { it.isNotEmpty() },
        workDone = input.workDone?.trim()?.takeIf { it.isNotEmpty() },
        placeName = input.placeName?.trim()?.takeIf { it.isNotEmpty() },
        district = input.district?.trim()?.takeIf { it.isNotEmpty() },
        laborCostCents = input.laborCostCents,
        partsCostCents = input.partsCostCents,
        otherCostCents = input.otherCostCents,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = null,
        syncState = SyncState.PENDING,
    )

    private class PreparedChildren(
        val newParts: List<PartEntity>,
        val parts: List<MaintenancePartEntity>,
        val activities: List<MaintenanceActivityEntity>,
    )

    /** Repuestos (reutilizados o nuevos por nombre) y actividades para un mantenimiento nuevo o editado. */
    private suspend fun prepareChildren(maintenanceId: String, userId: String, now: Instant, input: MaintenanceInput): PreparedChildren {
        val newParts = mutableListOf<PartEntity>()
        val maintenanceParts = input.parts.filter { it.name.isNotBlank() }.map { partInput ->
            val name = partInput.name.trim()
            val existingPart = partDao.findByName(name)
            val partId = existingPart?.id ?: run {
                val newId = ids.newId()
                newParts += PartEntity(
                    id = newId,
                    userId = userId,
                    name = name,
                    code = null,
                    brand = partInput.brandUsed?.trim()?.takeIf { it.isNotEmpty() },
                    description = null,
                    isActive = true,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
                    syncState = SyncState.PENDING,
                )
                newId
            }
            MaintenancePartEntity(
                id = ids.newId(),
                userId = userId,
                maintenanceId = maintenanceId,
                partId = partId,
                quantity = partInput.quantity,
                unitPriceCents = partInput.unitPriceCents,
                brandUsed = partInput.brandUsed?.trim()?.takeIf { it.isNotEmpty() },
                notes = partInput.notes?.trim()?.takeIf { it.isNotEmpty() },
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                syncState = SyncState.PENDING,
            )
        }

        val maintenanceActivities = input.activityIds.map { activityId ->
            MaintenanceActivityEntity(
                id = ids.newId(),
                userId = userId,
                maintenanceId = maintenanceId,
                activityId = activityId,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                syncState = SyncState.PENDING,
            )
        }

        return PreparedChildren(newParts, maintenanceParts, maintenanceActivities)
    }

    private fun requireUserId(): String = requireNotNull(auth.currentUserId()) { "No hay una sesión iniciada" }
}
