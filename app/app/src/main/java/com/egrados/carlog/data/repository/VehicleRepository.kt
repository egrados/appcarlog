package com.egrados.carlog.data.repository

import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.local.dao.MileageDao
import com.egrados.carlog.data.local.dao.VehicleDao
import com.egrados.carlog.data.local.dao.VehicleRow
import com.egrados.carlog.data.local.entity.MileageReadingEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.VehicleEntity
import com.egrados.carlog.data.sync.SyncTrigger
import com.egrados.carlog.data.sync.TransactionRunner
import com.egrados.carlog.domain.model.MileageSource
import com.egrados.carlog.domain.model.Vehicle
import com.egrados.carlog.domain.model.VehicleInput
import com.egrados.carlog.domain.model.VehicleSaveResult
import com.egrados.carlog.domain.model.VehicleStatus
import com.egrados.carlog.domain.usecase.VehicleValidator
import com.egrados.carlog.util.IdGenerator
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Vehículos del usuario (sección 5). Lee y escribe solo en Room; la sincronización es aparte. */
interface VehicleRepository {
    fun observeVehicles(status: VehicleStatus = VehicleStatus.ACTIVE): Flow<List<Vehicle>>
    fun observeVehicle(id: String): Flow<Vehicle?>
    suspend fun getVehicle(id: String): Vehicle?

    /** Crea el vehículo y su lectura inicial de kilometraje. */
    suspend fun create(input: VehicleInput): VehicleSaveResult

    /** Edita los datos del vehículo; el kilometraje se actualiza desde el historial de kilometraje. */
    suspend fun update(id: String, input: VehicleInput): VehicleSaveResult

    /** Marca el vehículo como vendido/dado de baja, o lo reactiva. Conserva el historial. */
    suspend fun setSold(id: String, sold: Boolean)

    /** Eliminación lógica del vehículo y de su historial. */
    suspend fun delete(id: String)
}

@Singleton
class VehicleRepositoryImpl @Inject constructor(
    private val vehicleDao: VehicleDao,
    private val mileageDao: MileageDao,
    private val auth: AuthRepository,
    private val transactions: TransactionRunner,
    private val syncTrigger: SyncTrigger,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val planRepository: PlanRepository,
    private val maintenanceRepository: MaintenanceRepository,
    private val documentRepository: DocumentRepository,
) : VehicleRepository {

    override fun observeVehicles(status: VehicleStatus): Flow<List<Vehicle>> =
        vehicleDao.observeRows(status).map { rows -> rows.map { it.toDomain() } }

    override fun observeVehicle(id: String): Flow<Vehicle?> =
        vehicleDao.observeRow(id).map { it?.toDomain() }

    override suspend fun getVehicle(id: String): Vehicle? = vehicleDao.getRow(id)?.toDomain()

    override suspend fun create(input: VehicleInput): VehicleSaveResult {
        val errors = VehicleValidator.validate(
            input = input,
            otherPlates = vehicleDao.otherPlates(excludeId = ""),
            requireKm = true,
            currentYear = LocalDate.now(clock).year,
        )
        if (errors.isNotEmpty()) return VehicleSaveResult.Invalid(errors)

        val userId = requireNotNull(auth.currentUserId()) { "No hay una sesión iniciada" }
        val now = clock.instant()
        val vehicleId = ids.newId()
        transactions.run {
            vehicleDao.upsert(
                VehicleEntity(
                    id = vehicleId,
                    userId = userId,
                    plate = VehicleValidator.normalizePlate(input.plate),
                    brand = input.brand.trim(),
                    model = input.model.trim(),
                    year = input.year,
                    fuelType = input.fuelType,
                    status = VehicleStatus.ACTIVE,
                    soldAt = null,
                    notes = input.notes.cleaned(),
                    photoLocalPath = null,
                    photoStoragePath = null,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
                    syncState = SyncState.PENDING,
                ),
            )
            // Lectura inicial: punto de partida del historial de kilometraje.
            mileageDao.upsert(
                MileageReadingEntity(
                    id = ids.newId(),
                    userId = userId,
                    vehicleId = vehicleId,
                    km = requireNotNull(input.initialKm),
                    readingDate = LocalDate.now(clock),
                    recordedAt = now,
                    source = MileageSource.INITIAL,
                    maintenanceId = null,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
                    syncState = SyncState.PENDING,
                ),
            )
        }
        syncTrigger.requestSync()
        return VehicleSaveResult.Saved(vehicleId)
    }

    override suspend fun update(id: String, input: VehicleInput): VehicleSaveResult {
        val existing = vehicleDao.getById(id) ?: return VehicleSaveResult.NotFound
        val errors = VehicleValidator.validate(
            input = input,
            otherPlates = vehicleDao.otherPlates(excludeId = id),
            requireKm = false,
            currentYear = LocalDate.now(clock).year,
        )
        if (errors.isNotEmpty()) return VehicleSaveResult.Invalid(errors)

        vehicleDao.upsert(
            existing.copy(
                plate = VehicleValidator.normalizePlate(input.plate),
                brand = input.brand.trim(),
                model = input.model.trim(),
                year = input.year,
                fuelType = input.fuelType,
                notes = input.notes.cleaned(),
                updatedAt = clock.instant(),
                syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
        return VehicleSaveResult.Saved(id)
    }

    override suspend fun setSold(id: String, sold: Boolean) {
        val existing = vehicleDao.getById(id) ?: return
        vehicleDao.upsert(
            existing.copy(
                status = if (sold) VehicleStatus.SOLD else VehicleStatus.ACTIVE,
                soldAt = if (sold) LocalDate.now(clock) else null,
                updatedAt = clock.instant(),
                syncState = SyncState.PENDING,
            ),
        )
        syncTrigger.requestSync()
    }

    override suspend fun delete(id: String) {
        val existing = vehicleDao.getById(id) ?: return

        // Cascada: plan, mantenimientos (con sus actividades/repuestos/imágenes) y documentos (con
        // sus imágenes) primero, reutilizando el borrado lógico de cada repositorio; el vehículo y
        // sus lecturas de kilometraje se marcan al final.
        planRepository.getAllItemIds(id).forEach { planRepository.removeItem(it) }
        maintenanceRepository.observeByVehicle(id).first().forEach { maintenanceRepository.delete(it.id) }
        documentRepository.observeAll(vehicleId = id, documentTypeId = null, includeHistorical = true).first()
            .forEach { documentRepository.delete(it.id) }

        val now = clock.instant()
        transactions.run {
            mileageDao.getReadings(id).forEach { reading ->
                mileageDao.upsert(reading.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING))
            }
            vehicleDao.upsert(existing.copy(deletedAt = now, updatedAt = now, syncState = SyncState.PENDING))
        }
        syncTrigger.requestSync()
    }

    private fun VehicleRow.toDomain() = Vehicle(
        id = vehicle.id,
        plate = vehicle.plate,
        brand = vehicle.brand,
        model = vehicle.model,
        year = vehicle.year,
        fuelType = vehicle.fuelType,
        status = vehicle.status,
        soldAt = vehicle.soldAt,
        notes = vehicle.notes,
        currentKm = currentKm,
        isSynced = vehicle.syncState == SyncState.SYNCED,
    )

    private fun String?.cleaned(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
