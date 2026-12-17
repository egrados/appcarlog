package com.egrados.carlog.data.repository

import androidx.test.core.app.ApplicationProvider
import com.egrados.carlog.domain.model.ActivityInput
import com.egrados.carlog.domain.model.CatalogSaveResult
import com.egrados.carlog.domain.model.DocumentTypeInput
import com.egrados.carlog.domain.model.IntervalRule
import com.egrados.carlog.domain.model.IntervalUnit
import com.egrados.carlog.domain.model.MaintenanceType
import com.egrados.carlog.domain.model.PartCatalogInput
import com.egrados.carlog.domain.model.ServiceInput
import com.egrados.carlog.domain.model.TimeInterval
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CatalogRepositoryTest {

    private lateinit var fx: RepositoryFixture

    @Before
    fun setUp() {
        fx = RepositoryFixture(ApplicationProvider.getApplicationContext())
        fx.trigger.count = 0
    }

    @After
    fun tearDown() = fx.close()

    // --- Actividades ---

    @Test
    fun `registrar una actividad con periodicidad`() = runBlocking {
        val result = fx.catalog.addActivity(
            ActivityInput(name = "Cambio de aceite", defaultIntervalKm = 5000, defaultInterval = TimeInterval(6, IntervalUnit.MONTHS), defaultRule = IntervalRule.FIRST),
        )
        val id = (result as CatalogSaveResult.Saved).id

        val activity = fx.catalog.observeActivities().first().single { it.id == id }
        assertEquals("Cambio de aceite", activity.name)
        assertEquals(5000, activity.defaultIntervalKm)
        assertTrue(activity.isActive)
        assertEquals(1, fx.trigger.count)
    }

    @Test
    fun `una actividad sin nombre se rechaza`() = runBlocking {
        assertEquals(CatalogSaveResult.NameRequired, fx.catalog.addActivity(ActivityInput(name = "  ")))
        assertEquals(0, fx.trigger.count)
    }

    @Test
    fun `editar una actividad la desactiva`() = runBlocking {
        val id = (fx.catalog.addActivity(ActivityInput(name = "Rotación de neumáticos")) as CatalogSaveResult.Saved).id

        fx.catalog.updateActivity(id, ActivityInput(name = "Rotación de neumáticos", isActive = false))

        val activity = fx.catalog.observeActivities().first().single { it.id == id }
        assertFalse(activity.isActive)
    }

    @Test
    fun `editar una actividad inexistente informa que no existe`() = runBlocking {
        assertEquals(CatalogSaveResult.NotFound, fx.catalog.updateActivity("no-existe", ActivityInput(name = "X")))
    }

    // --- Servicios ---

    @Test
    fun `registrar un servicio guarda sus actividades en orden`() = runBlocking {
        fx.activity("a1", "Aceite")
        fx.activity("a2", "Filtro")

        val id = (
            fx.catalog.addService(ServiceInput(name = "Servicio 5,000 km", type = MaintenanceType.PREVENTIVE, activityIds = listOf("a2", "a1")))
                as CatalogSaveResult.Saved
            ).id

        val service = fx.catalog.observeServices().first().single { it.id == id }
        assertEquals(listOf("a2", "a1"), service.activityIds)
    }

    @Test
    fun `editar un servicio reemplaza sus actividades`() = runBlocking {
        fx.activity("a1", "Aceite")
        fx.activity("a2", "Filtro")
        fx.activity("a3", "Bujías")
        val id = (
            fx.catalog.addService(ServiceInput(name = "Servicio", type = MaintenanceType.PREVENTIVE, activityIds = listOf("a1", "a2")))
                as CatalogSaveResult.Saved
            ).id

        fx.catalog.updateService(id, ServiceInput(name = "Servicio", type = MaintenanceType.PREVENTIVE, activityIds = listOf("a3")))

        val service = fx.catalog.observeServices().first().single { it.id == id }
        assertEquals(listOf("a3"), service.activityIds)
    }

    // --- Repuestos ---

    @Test
    fun `registrar y editar un repuesto`() = runBlocking {
        val id = (fx.catalog.addPart(PartCatalogInput(name = "Filtro de aceite", brand = "Bosch")) as CatalogSaveResult.Saved).id

        fx.catalog.updatePart(id, PartCatalogInput(name = "Filtro de aceite", brand = "Mann", isActive = false))

        val part = fx.catalog.observeParts().first().single { it.id == id }
        assertEquals("Mann", part.brand)
        assertFalse(part.isActive)
    }

    // --- Tipos de documento ---

    @Test
    fun `registrar y editar un tipo de documento`() = runBlocking {
        val id = (fx.catalog.addDocumentType(DocumentTypeInput(name = "Peaje", hasExpiry = true, alertDays = "15,7")) as CatalogSaveResult.Saved).id

        fx.catalog.updateDocumentType(id, DocumentTypeInput(name = "Peaje", hasExpiry = false, alertDays = ""))

        val type = fx.catalog.observeDocumentTypes().first().single { it.id == id }
        assertFalse(type.hasExpiry)
        assertEquals("", type.alertDays)
    }

    @Test
    fun `un tipo de documento sin nombre se rechaza`() = runBlocking {
        assertEquals(CatalogSaveResult.NameRequired, fx.catalog.addDocumentType(DocumentTypeInput(name = "", hasExpiry = true)))
    }
}
