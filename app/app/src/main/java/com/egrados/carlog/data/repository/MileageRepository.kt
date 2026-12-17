package com.egrados.carlog.data.repository

import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.local.dao.MileageDao
import com.egrados.carlog.data.local.dao.VehicleDao
import com.egrados.carlog.data.local.entity.MileageReadingEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.sync.SyncTrigger
import com.egrados.carlog.domain.model.MileageEntry
import com.egrados.carlog.domain.model.MileageResult
import com.egrados.carlog.domain.model.MileageSource
import com.egrados.carlog.domain.usecase.MileageReading
import com.egrados.carlog.domain.usecase.MileageValidation
import com.egrados.carlog.domain.usecase.MileageValidator
import com.egrados.carlog.domain.usecase.VehicleValidator
import com.egrados.carlog.util.IdGenerator
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Historial de kilometraje de un vehículo, con validación cronológica (sección 5). */
interface MileageRepository {
    fun observeReadings(vehicleId: String): Flow<List<MileageEntry>>

    /**
     * Registra una lectura. [date] es hoy salvo que se indique otra (lecturas históricas). Actualizar
     * el kilometraje NO marca ningún mantenimiento como realizado (sección 15.5).
     */
    suspend fun addReading(vehicleId: String, km: Int, date: LocalDate? = null): MileageResult

    /** Corrige el kilometraje de una lectura manual o inicial. */
    suspend fun updateReading(readingId: String, km: Int): MileageResult

    /** Elimina (lógicamente) una lectura manual o inicial. */
    suspend fun deleteReading(readingId: String): MileageResult
}

@Singleton
class MileageRepositoryImpl @Inject constructor(
    private val mileageDao: MileageDao,
    private val vehicleDao: VehicleDao,
    private val auth: AuthRepository,
    private val syncTrigger: SyncTrigger,
    private val clock: Clock,
    private val ids: IdGenerator,
) : MileageRepository {

    override fun observeReadings(vehicleId: String): Flow<List<MileageEntry>> =
        mileageDao.observeReadings(vehicleId).map { list -> list.map { it.toEntry() } }

    override suspend fun addReading(vehicleId: String, km: Int, date: LocalDate?): MileageResult {
        if (!VehicleValidator.isValidKm(km)) return MileageResult.Invalid
        if (vehicleDao.getById(vehicleId) == null) return MileageResult.NotFound

        val now = clock.instant()
        val readingDate = date ?: LocalDate.now(clock)
        val id = ids.newId()
        val existing = mileageDao.getReadings(vehicleId).map { it.toReading() }
        validation(existing, MileageReading(id, km, readingDate, now))?.let { return it }

        mileageDao.upsert(
            MileageReadingEntity(
                id = id,
                userId = requireNotNull(auth.currentUserId()) { "No hay una sesión iniciada" },
                vehicleId = vehicleId,
                km = km,
                readingDate = readingDate,
                recordedAt = now,
                source = MileageSource.MANUAL,
                maintenanceId = null,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
        return MileageResult.Saved
    }

    override suspend fun updateReading(readingId: String, km: Int): MileageResult {
        if (!VehicleValidator.isValidKm(km)) return MileageResult.Invalid
        val reading = mileageDao.getById(readingId) ?: return MileageResult.NotFound
        if (reading.source == MileageSource.MAINTENANCE) return MileageResult.NotEditable

        val existing = mileageDao.getReadings(reading.vehicleId).map { it.toReading() }
        val candidate = MileageReading(reading.id, km, reading.readingDate, reading.recordedAt)
        validation(existing, candidate)?.let { return it }

        mileageDao.upsert(reading.copy(km = km, updatedAt = clock.instant(), syncState = SyncState.PENDING))
        syncTrigger.requestSync()
        return MileageResult.Saved
    }

    override suspend fun deleteReading(readingId: String): MileageResult {
        val reading = mileageDao.getById(readingId) ?: return MileageResult.NotFound
        if (reading.source == MileageSource.MAINTENANCE) return MileageResult.NotEditable

        val now = clock.instant()
        mileageDao.upsert(reading.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING))
        syncTrigger.requestSync()
        return MileageResult.Saved
    }

    /** null si la lectura es válida; si no, el resultado de error correspondiente. */
    private fun validation(existing: List<MileageReading>, candidate: MileageReading): MileageResult? =
        when (val result = MileageValidator.validate(existing, candidate)) {
            MileageValidation.Valid -> null
            is MileageValidation.TooLow -> MileageResult.TooLow(result.minKm)
            is MileageValidation.TooHigh -> MileageResult.TooHigh(result.maxKm)
        }

    private fun MileageReadingEntity.toReading() = MileageReading(id, km, readingDate, recordedAt)

    private fun MileageReadingEntity.toEntry() = MileageEntry(
        id = id,
        km = km,
        date = readingDate,
        recordedAt = recordedAt,
        source = source,
        isSynced = syncState == SyncState.SYNCED,
    )
}
