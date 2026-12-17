package com.egrados.carlog.dev

import android.content.Context
import com.egrados.carlog.BuildConfig
import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.auth.AuthState
import com.egrados.carlog.data.auth.SignInResult
import com.egrados.carlog.data.local.CarLogDatabase
import com.egrados.carlog.data.local.dao.SettingsDao
import com.egrados.carlog.data.local.entity.ActivityEntity
import com.egrados.carlog.data.local.entity.DocumentTypeEntity
import com.egrados.carlog.data.local.entity.ServiceActivityEntity
import com.egrados.carlog.data.local.entity.ServiceEntity
import com.egrados.carlog.data.local.entity.SyncState
import com.egrados.carlog.data.local.entity.UserSettingsEntity
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.KmAlertType
import com.egrados.carlog.domain.model.MaintenanceType
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/**
 * Modo de desarrollo: permite ver y probar la aplicación en el emulador sin iniciar sesión con
 * Google. Solo existe en compilaciones de depuración y solo se activa si la compilación recibe
 * `-Pdev.fakeUserId=<uuid>` por línea de comandos. Nunca lo activa Android Studio ni una versión final.
 */
object DevMode {
    val userId: String? = BuildConfig.DEV_USER_ID.takeIf { BuildConfig.DEBUG && it.isNotBlank() }
    val isActive: Boolean get() = userId != null
}

/** Sesión simulada: siempre iniciada, sin sesión remota (no sincroniza con Supabase). */
@Singleton
class DevAuthRepository @Inject constructor() : AuthRepository {
    private val id = requireNotNull(DevMode.userId) { "El modo de desarrollo no está activo" }

    override val authState: StateFlow<AuthState> =
        MutableStateFlow(AuthState.SignedIn(userId = id, email = "dev@local", displayName = "Desarrollo"))

    override fun currentUserId(): String = id
    override fun hasRemoteSession(): Boolean = false
    override suspend fun signInWithGoogle(activityContext: Context): SignInResult = SignInResult.Success
    override suspend fun signOut() = Unit
}

/**
 * Crea localmente los datos que en la versión real prepara `ensure_user_seed()` en Supabase
 * (configuración y catálogo inicial), para que la aplicación pase a "lista" en modo de desarrollo.
 * Refleja lo mismo que supabase/migrations/20260921000000_initial_schema.sql.
 */
@Singleton
class DevSeeder @Inject constructor(
    private val database: CarLogDatabase,
    private val settingsDao: SettingsDao,
    private val clock: Clock,
) {
    suspend fun seedIfNeeded() {
        val userId = DevMode.userId ?: return
        if (settingsDao.observe().first() != null) return
        val now = clock.instant()
        settingsDao.upsert(
            UserSettingsEntity(
                id = userId,
                userId = userId,
                workspaceName = "Mantenimientos (desarrollo)",
                alertKmType = KmAlertType.REMAINING,
                alertKmValue = 500,
                alertDaysBefore = 15,
                pendingRepeatDays = 7,
                kmReminderEveryDays = 3,
                kmReminderHour = 9,
                notificationsEnabled = true,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                syncState = SyncState.SYNCED,
            ),
        )
        seedCatalog(userId)
    }

    private class A(val name: String, val km: Int?, val time: Int?, val rule: IntervalRule?)

    private suspend fun seedCatalog(userId: String) {
        val now = clock.instant()
        val months = IntervalUnit.MONTHS
        val defs = listOf(
            A("Cambio de aceite de motor", 5_000, 6, IntervalRule.FIRST),
            A("Cambio de filtro de aceite", 5_000, 6, IntervalRule.FIRST),
            A("Cambio de filtro de aire", 10_000, 12, IntervalRule.FIRST),
            A("Cambio de filtro de combustible", 20_000, null, IntervalRule.KM),
            A("Cambio de filtro de cabina", 10_000, 12, IntervalRule.FIRST),
            A("Cambio de bujías", 40_000, null, IntervalRule.KM),
            A("Revisión de frenos", 10_000, 12, IntervalRule.FIRST),
            A("Cambio de pastillas de freno", null, null, null),
            A("Cambio de líquido de frenos", null, 24, IntervalRule.TIME),
            A("Cambio de refrigerante", 40_000, 24, IntervalRule.FIRST),
            A("Revisión de niveles", null, null, null),
            A("Revisión de neumáticos", 10_000, null, IntervalRule.KM),
            A("Rotación de neumáticos", 10_000, null, IntervalRule.KM),
            A("Alineamiento y balanceo", 10_000, null, IntervalRule.KM),
            A("Inspección de suspensión", 20_000, 12, IntervalRule.FIRST),
            A("Inspección eléctrica", null, null, null),
            A("Revisión de correas", 20_000, null, IntervalRule.KM),
            A("Cambio de batería", null, null, null),
            A("Cambio de alternador", null, null, null),
            A("Cambio de luminaria", null, null, null),
        )
        val activities = defs.map { d ->
            ActivityEntity(
                id = UUID.randomUUID().toString(), userId = userId, name = d.name, description = null, isActive = true,
                defaultIntervalKm = d.km, defaultIntervalTime = d.time,
                defaultIntervalUnit = if (d.time != null) months else null, defaultRule = d.rule,
                createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.SYNCED,
            )
        }
        database.activitySyncDao().upsertAll(activities)
        val idOf = defs.indices.associate { defs[it].name to activities[it].id }

        fun service(name: String, type: MaintenanceType, description: String?) = ServiceEntity(
            id = UUID.randomUUID().toString(), userId = userId, name = name, description = description, type = type,
            isActive = true, createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.SYNCED,
        )

        val base = listOf("Cambio de aceite de motor", "Cambio de filtro de aceite", "Revisión de frenos", "Revisión de niveles")
        val s5 = service("Servicio 5,000 km", MaintenanceType.PREVENTIVE, "Mantenimiento básico")
        val s10 = service("Servicio 10,000 km", MaintenanceType.PREVENTIVE, "Mantenimiento básico con filtro de aire")
        val s20 = service("Servicio 20,000 km", MaintenanceType.PREVENTIVE, "Incluye filtro de cabina y revisiones adicionales")
        val s40 = service("Servicio 40,000 km", MaintenanceType.PREVENTIVE, "Servicio mayor")
        val sPastillas = service("Cambio de pastillas de freno", MaintenanceType.CORRECTIVE, null)
        val sBateria = service("Cambio de batería", MaintenanceType.CORRECTIVE, null)
        database.serviceSyncDao().upsertAll(listOf(s5, s10, s20, s40, sPastillas, sBateria))

        val plans: Map<ServiceEntity, List<String>> = mapOf(
            s5 to base,
            s10 to listOf("Cambio de aceite de motor", "Cambio de filtro de aceite", "Cambio de filtro de aire", "Revisión de frenos", "Revisión de niveles"),
            s20 to listOf(
                "Cambio de aceite de motor", "Cambio de filtro de aceite", "Cambio de filtro de aire", "Cambio de filtro de cabina",
                "Revisión de frenos", "Revisión de niveles", "Revisión de neumáticos", "Inspección de suspensión", "Revisión de correas",
            ),
            s40 to listOf(
                "Cambio de aceite de motor", "Cambio de filtro de aceite", "Cambio de filtro de aire", "Cambio de filtro de combustible",
                "Cambio de filtro de cabina", "Cambio de bujías", "Revisión de frenos", "Cambio de líquido de frenos", "Cambio de refrigerante",
                "Revisión de niveles", "Revisión de neumáticos", "Inspección de suspensión", "Revisión de correas",
            ),
            sPastillas to listOf("Cambio de pastillas de freno"),
            sBateria to listOf("Cambio de batería"),
        )
        val links = plans.flatMap { (service, names) ->
            names.mapIndexed { index, name ->
                ServiceActivityEntity(
                    id = UUID.randomUUID().toString(), userId = userId, serviceId = service.id, activityId = idOf.getValue(name),
                    sortOrder = index + 1, createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.SYNCED,
                )
            }
        }
        database.serviceActivitySyncDao().upsertAll(links)

        fun docType(name: String, hasExpiry: Boolean, alertDays: String) = DocumentTypeEntity(
            id = UUID.randomUUID().toString(), userId = userId, name = name, hasExpiry = hasExpiry, alertDays = alertDays,
            isActive = true, createdAt = now, updatedAt = now, deletedAt = null, syncState = SyncState.SYNCED,
        )
        database.documentTypeSyncDao().upsertAll(
            listOf(
                docType("SOAT", true, "30,15,7,1"),
                docType("Revisión técnica", true, "30,15,7,1"),
                docType("Seguro vehicular", true, "30,15,7,1"),
                docType("Tarjeta de propiedad", false, ""),
            ),
        )
    }
}
