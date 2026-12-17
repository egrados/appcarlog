package com.egrados.carlog.data.repository

import android.content.Context
import androidx.room.Room
import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.auth.AuthState
import com.egrados.carlog.data.auth.SignInResult
import com.egrados.carlog.data.local.CarLogDatabase
import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.DocumentTypeEntity
import com.egrados.carlog.data.local.entity.PartEntity
import com.egrados.carlog.data.local.entity.ServiceActivityEntity
import com.egrados.carlog.data.local.entity.ServiceEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.MaintenanceType
import com.egrados.carlog.data.storage.FileStorage
import com.egrados.carlog.data.storage.LocalFileStore
import com.egrados.carlog.data.sync.RoomTransactionRunner
import com.egrados.carlog.data.sync.SyncTrigger
import com.egrados.carlog.util.IdGenerator
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Reloj que se puede adelantar en las pruebas. */
class MutableClock(private var now: Instant) : Clock() {
    fun advanceDays(days: Long) {
        now = now.plusSeconds(days * 24 * 3600)
    }

    fun advanceSeconds(seconds: Long) {
        now = now.plusSeconds(seconds)
    }

    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = now
}

/** Identificadores predecibles: id-1, id-2, ... */
class SequentialIds : IdGenerator {
    private var next = 1
    override fun newId(): String = "id-${next++}"
}

class CountingSyncTrigger : SyncTrigger {
    var count = 0
    override fun requestSync() {
        count++
    }
}

/** Simula Supabase Storage: sube "con éxito" en memoria, salvo que [failNext] esté activo. */
class FakeFileStorage : FileStorage {
    var failNext = false
    val uploaded = mutableMapOf<String, ByteArray>()
    val deleted = mutableListOf<String>()

    override suspend fun upload(path: String, bytes: ByteArray, mimeType: String): Result<Unit> {
        if (failNext) {
            failNext = false
            return Result.failure(RuntimeException("sin conexión"))
        }
        uploaded[path] = bytes
        return Result.success(Unit)
    }

    override suspend fun delete(path: String) {
        deleted += path
        uploaded.remove(path)
    }
}

class FakeAuthRepository(private val userId: String? = "u-1") : AuthRepository {
    override val authState: StateFlow<AuthState> =
        MutableStateFlow(if (userId == null) AuthState.SignedOut else AuthState.SignedIn(userId, null, null))

    override fun currentUserId(): String? = userId
    override fun hasRemoteSession(): Boolean = userId != null
    override suspend fun signInWithGoogle(activityContext: Context): SignInResult = SignInResult.Cancelled
    override suspend fun signOut() = Unit
}

/** Base de datos, reloj y colaboradores compartidos por las pruebas de repositorios. */
class RepositoryFixture(context: Context) {
    val db: CarLogDatabase = Room.inMemoryDatabaseBuilder(context, CarLogDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val clock = MutableClock(Instant.parse("2026-09-21T15:00:00Z"))
    val ids = SequentialIds()
    val trigger = CountingSyncTrigger()
    val auth = FakeAuthRepository()

    val mileage: MileageRepository = MileageRepositoryImpl(
        mileageDao = db.mileageDao(),
        vehicleDao = db.vehicleDao(),
        auth = auth,
        syncTrigger = trigger,
        clock = clock,
        ids = ids,
    )

    val plan: PlanRepository = PlanRepositoryImpl(
        planDao = db.planDao(),
        activityDao = db.activityDao(),
        mileageDao = db.mileageDao(),
        vehicleDao = db.vehicleDao(),
        auth = auth,
        transactions = RoomTransactionRunner(db),
        syncTrigger = trigger,
        clock = clock,
        ids = ids,
    )

    val planStatus = PlanStatusRepository(
        planDao = db.planDao(),
        maintenanceDao = db.maintenanceDao(),
        mileageDao = db.mileageDao(),
        settingsDao = db.settingsDao(),
        clock = clock,
    )

    val fileStorage = FakeFileStorage()

    val maintenance: MaintenanceRepository = MaintenanceRepositoryImpl(
        maintenanceDao = db.maintenanceDao(),
        serviceDao = db.serviceDao(),
        activityDao = db.activityDao(),
        partDao = db.partDao(),
        fileDao = db.maintenanceFileDao(),
        mileageDao = db.mileageDao(),
        vehicleDao = db.vehicleDao(),
        auth = auth,
        fileStorage = fileStorage,
        localFileStore = LocalFileStore(context),
        transactions = RoomTransactionRunner(db),
        syncTrigger = trigger,
        clock = clock,
        ids = ids,
    )

    val documents: DocumentRepository = DocumentRepositoryImpl(
        documentDao = db.vehicleDocumentDao(),
        documentTypeDao = db.documentTypeDao(),
        fileDao = db.vehicleDocumentFileDao(),
        vehicleDao = db.vehicleDao(),
        auth = auth,
        fileStorage = fileStorage,
        localFileStore = LocalFileStore(context),
        syncTrigger = trigger,
        clock = clock,
        ids = ids,
    )

    val vehicles: VehicleRepository = VehicleRepositoryImpl(
        vehicleDao = db.vehicleDao(),
        mileageDao = db.mileageDao(),
        auth = auth,
        transactions = RoomTransactionRunner(db),
        syncTrigger = trigger,
        clock = clock,
        ids = ids,
        planRepository = plan,
        maintenanceRepository = maintenance,
        documentRepository = documents,
    )

    val catalog: CatalogRepository = CatalogRepositoryImpl(
        activityDao = db.activityDao(),
        serviceDao = db.serviceDao(),
        partDao = db.partDao(),
        documentTypeDao = db.documentTypeDao(),
        auth = auth,
        transactions = RoomTransactionRunner(db),
        syncTrigger = trigger,
        clock = clock,
        ids = ids,
    )

    /** Inserta una actividad del maestro (ya sincronizada, como si viniera del servidor). */
    suspend fun activity(
        id: String,
        name: String,
        km: Int? = null,
        months: Int? = null,
        rule: IntervalRule? = null,
        isActive: Boolean = true,
    ) {
        val now = clock.instant()
        db.activityDao().upsert(
            ActivityEntity(
                id = id, userId = "u-1", name = name, description = null, isActive = isActive,
                defaultIntervalKm = km, defaultIntervalTime = months,
                defaultIntervalUnit = if (months != null) IntervalUnit.MONTHS else null,
                defaultRule = rule, createdAt = now, updatedAt = now, deletedAt = null,
                syncState = SyncState.SYNCED,
            ),
        )
    }

    /** Inserta un servicio (plantilla) con sus actividades en orden, como si viniera del servidor. */
    suspend fun service(
        id: String,
        name: String,
        type: MaintenanceType = MaintenanceType.PREVENTIVE,
        activityIds: List<String> = emptyList(),
    ) {
        val now = clock.instant()
        db.serviceSyncDao().upsertAll(
            listOf(
                ServiceEntity(
                    id = id, userId = "u-1", name = name, description = null, type = type, isActive = true,
                    createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.SYNCED,
                ),
            ),
        )
        db.serviceActivitySyncDao().upsertAll(
            activityIds.mapIndexed { index, activityId ->
                ServiceActivityEntity(
                    id = "$id-link-$activityId", userId = "u-1", serviceId = id, activityId = activityId,
                    sortOrder = index + 1, createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.SYNCED,
                )
            },
        )
    }

    /** Inserta un repuesto del maestro, como si viniera del servidor. */
    suspend fun part(id: String, name: String) {
        val now = clock.instant()
        db.partSyncDao().upsertAll(
            listOf(
                PartEntity(
                    id = id, userId = "u-1", name = name, code = null, brand = null, description = null, isActive = true,
                    createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.SYNCED,
                ),
            ),
        )
    }

    /** Inserta un tipo de documento del maestro, como si viniera del servidor. */
    suspend fun documentType(id: String, name: String, hasExpiry: Boolean = true, alertDays: String = "30,15,7,1") {
        val now = clock.instant()
        db.documentTypeSyncDao().upsertAll(
            listOf(
                DocumentTypeEntity(
                    id = id, userId = "u-1", name = name, hasExpiry = hasExpiry, alertDays = alertDays, isActive = true,
                    createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.SYNCED,
                ),
            ),
        )
    }

    fun close() = db.close()
}
