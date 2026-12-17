package com.egrados.carlog.data.repository

import androidx.test.core.app.ApplicationProvider
import com.egrados.carlog.domain.model.DocumentField
import com.egrados.carlog.domain.model.DocumentImageResult
import com.egrados.carlog.domain.model.DocumentInput
import com.egrados.carlog.domain.model.DocumentSaveResult
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.FieldError
import com.egrados.carlog.domain.model.FuelType
import com.egrados.carlog.domain.model.VehicleInput
import com.egrados.carlog.domain.model.VehicleSaveResult
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DocumentRepositoryTest {

    private lateinit var fx: RepositoryFixture
    private lateinit var vehicleId: String
    private val today = LocalDate.of(2026, 9, 22)

    @Before
    fun setUp() = runBlocking {
        fx = RepositoryFixture(ApplicationProvider.getApplicationContext())
        vehicleId = (
            fx.vehicles.create(VehicleInput("ABC-123", "Hyundai", "Refine", 2015, FuelType.DIESEL, null, 130_250))
                as VehicleSaveResult.Saved
            ).id
        fx.documentType("t-soat", "SOAT", hasExpiry = true, alertDays = "30,15,7,1")
        fx.documentType("t-tarjeta", "Tarjeta de propiedad", hasExpiry = false, alertDays = "")
        fx.trigger.count = 0
    }

    @After
    fun tearDown() = fx.close()

    @Test
    fun `registrar un documento con vencimiento calcula su estado`() = runBlocking {
        val result = fx.documents.add(
            vehicleId,
            DocumentInput(documentTypeId = "t-soat", number = "12345", issueDate = today, expiryDate = today.plusDays(20)),
        )

        val id = (result as DocumentSaveResult.Saved).id
        val detail = fx.documents.getDetail(id)!!
        assertEquals("SOAT", detail.documentTypeName)
        assertEquals("12345", detail.number)
        assertEquals(DueStatus.UPCOMING, detail.due.status)
        assertFalse(detail.isHistorical)
        assertEquals(1, fx.trigger.count)
    }

    @Test
    fun `un tipo sin vencimiento ignora la fecha aunque se envie`() = runBlocking {
        val result = fx.documents.add(
            vehicleId,
            DocumentInput(documentTypeId = "t-tarjeta", expiryDate = today.plusDays(5)),
        )

        val id = (result as DocumentSaveResult.Saved).id
        val detail = fx.documents.getDetail(id)!!
        assertNull(detail.expiryDate)
        assertEquals(DueStatus.NOT_PERIODIC, detail.due.status)
    }

    @Test
    fun `un vehiculo inexistente informa que no existe`() = runBlocking {
        val result = fx.documents.add("no-existe", DocumentInput(documentTypeId = "t-soat"))
        assertEquals(DocumentSaveResult.NotFound, result)
    }

    @Test
    fun `un tipo de documento inexistente se rechaza`() = runBlocking {
        val result = fx.documents.add(vehicleId, DocumentInput(documentTypeId = "no-existe"))
        val errors = (result as DocumentSaveResult.Invalid).errors
        assertEquals(FieldError.REQUIRED, errors.getValue(DocumentField.DOCUMENT_TYPE))
    }

    @Test
    fun `editar reemplaza los datos del documento`() = runBlocking {
        val id = (
            fx.documents.add(vehicleId, DocumentInput(documentTypeId = "t-soat", number = "111", expiryDate = today.plusDays(5)))
                as DocumentSaveResult.Saved
            ).id

        fx.documents.update(id, DocumentInput(documentTypeId = "t-soat", number = "222", expiryDate = today.plusDays(90)))

        val detail = fx.documents.getDetail(id)!!
        assertEquals("222", detail.number)
        assertEquals(DueStatus.OK, detail.due.status)
    }

    @Test
    fun `editar un documento inexistente informa que no existe`() = runBlocking {
        val result = fx.documents.update("no-existe", DocumentInput(documentTypeId = "t-soat"))
        assertEquals(DocumentSaveResult.NotFound, result)
    }

    @Test
    fun `renovar crea un nuevo documento y el anterior queda historico sin alertas`() = runBlocking {
        val originalId = (
            fx.documents.add(vehicleId, DocumentInput(documentTypeId = "t-soat", number = "111", expiryDate = today.minusDays(3)))
                as DocumentSaveResult.Saved
            ).id
        assertEquals(DueStatus.OVERDUE, fx.documents.getDetail(originalId)!!.due.status)

        val newId = (
            fx.documents.renew(originalId, DocumentInput(documentTypeId = "t-soat", number = "222", expiryDate = today.plusDays(365)))
                as DocumentSaveResult.Saved
            ).id

        val original = fx.documents.getDetail(originalId)!!
        assertTrue(original.isHistorical)
        assertEquals(DueStatus.NOT_PERIODIC, original.due.status) // histórico: ya no avisa aunque estaba vencido

        val renewed = fx.documents.getDetail(newId)!!
        assertFalse(renewed.isHistorical)
        assertEquals("222", renewed.number)
        assertEquals(DueStatus.OK, renewed.due.status)

        // El resumen del vehículo (solo vigentes) ya no incluye el histórico.
        val current = fx.documents.observeByVehicle(vehicleId).first()
        assertEquals(listOf(newId), current.map { it.id })
    }

    @Test
    fun `renovar un documento inexistente informa que no existe`() = runBlocking {
        val result = fx.documents.renew("no-existe", DocumentInput(documentTypeId = "t-soat"))
        assertEquals(DocumentSaveResult.NotFound, result)
    }

    @Test
    fun `eliminar hace borrado logico`() = runBlocking {
        val id = (fx.documents.add(vehicleId, DocumentInput(documentTypeId = "t-soat")) as DocumentSaveResult.Saved).id

        fx.documents.delete(id)

        assertNull(fx.documents.getDetail(id))
        assertTrue(fx.documents.observeByVehicle(vehicleId).first().isEmpty())
    }

    @Test
    fun `el historial global incluye el vehiculo resuelto y excluye historicos por defecto`() = runBlocking {
        val otherVehicleId = (
            fx.vehicles.create(VehicleInput("XYZ-789", "Toyota", "Yaris", 2018, FuelType.GASOLINE, null, 40_000))
                as VehicleSaveResult.Saved
            ).id
        val id1 = (fx.documents.add(vehicleId, DocumentInput(documentTypeId = "t-soat", expiryDate = today.plusDays(5))) as DocumentSaveResult.Saved).id
        fx.documents.add(otherVehicleId, DocumentInput(documentTypeId = "t-tarjeta"))
        fx.documents.renew(id1, DocumentInput(documentTypeId = "t-soat", expiryDate = today.plusDays(400)))

        val vigentesOnly = fx.documents.observeAll(vehicleId = null, documentTypeId = null, includeHistorical = false).first()
        assertEquals(2, vigentesOnly.size) // el renovado del SOAT + la tarjeta del otro vehículo, no el histórico
        assertTrue(vigentesOnly.none { it.isHistorical })

        val withHistorical = fx.documents.observeAll(vehicleId = null, documentTypeId = null, includeHistorical = true).first()
        assertEquals(3, withHistorical.size)
        assertTrue(withHistorical.any { it.vehicleName == "Toyota Yaris" })
    }

    @Test
    fun `el historial global se filtra por vehiculo y por tipo`() = runBlocking {
        val otherVehicleId = (
            fx.vehicles.create(VehicleInput("XYZ-789", "Toyota", "Yaris", 2018, FuelType.GASOLINE, null, 40_000))
                as VehicleSaveResult.Saved
            ).id
        fx.documents.add(vehicleId, DocumentInput(documentTypeId = "t-soat"))
        fx.documents.add(vehicleId, DocumentInput(documentTypeId = "t-tarjeta"))
        fx.documents.add(otherVehicleId, DocumentInput(documentTypeId = "t-soat"))

        val byVehicle = fx.documents.observeAll(vehicleId = otherVehicleId, documentTypeId = null, includeHistorical = false).first()
        assertEquals(1, byVehicle.size)
        assertEquals("Toyota Yaris", byVehicle.single().vehicleName)

        val byType = fx.documents.observeAll(vehicleId = null, documentTypeId = "t-tarjeta", includeHistorical = false).first()
        assertEquals(1, byType.size)
        assertEquals("Tarjeta de propiedad", byType.single().documentTypeName)
    }

    // --- Imágenes adjuntas (sección 18.3) ---

    @Test
    fun `adjuntar una imagen guarda una copia local y la sube a Storage`() = runBlocking {
        val documentId = (fx.documents.add(vehicleId, DocumentInput(documentTypeId = "t-soat")) as DocumentSaveResult.Saved).id

        val result = fx.documents.addImage(documentId, byteArrayOf(1, 2, 3), "image/jpeg")

        val id = (result as DocumentImageResult.Saved).id
        val images = fx.documents.observeImages(documentId).first()
        val image = images.single { it.id == id }
        assertTrue(image.isUploaded)
        assertTrue(File(image.localPath).exists())
        assertEquals(1, fx.fileStorage.uploaded.size)
    }

    @Test
    fun `si falla la subida la imagen queda guardada localmente como pendiente`() = runBlocking {
        val documentId = (fx.documents.add(vehicleId, DocumentInput(documentTypeId = "t-soat")) as DocumentSaveResult.Saved).id
        fx.fileStorage.failNext = true

        val result = fx.documents.addImage(documentId, byteArrayOf(1, 2, 3), "image/jpeg")

        val id = (result as DocumentImageResult.Saved).id
        val image = fx.documents.observeImages(documentId).first().single { it.id == id }
        assertFalse(image.isUploaded)
        assertTrue(File(image.localPath).exists()) // la copia local es obligatoria aunque falle la subida
    }

    @Test
    fun `no se pueden adjuntar mas de 3 imagenes por documento`() = runBlocking {
        val documentId = (fx.documents.add(vehicleId, DocumentInput(documentTypeId = "t-soat")) as DocumentSaveResult.Saved).id
        repeat(3) { fx.documents.addImage(documentId, byteArrayOf(1), "image/jpeg") }

        val result = fx.documents.addImage(documentId, byteArrayOf(1), "image/jpeg")

        assertEquals(DocumentImageResult.LimitReached, result)
        assertEquals(3, fx.documents.observeImages(documentId).first().size)
    }

    @Test
    fun `eliminar una imagen la borra localmente y en Storage`() = runBlocking {
        val documentId = (fx.documents.add(vehicleId, DocumentInput(documentTypeId = "t-soat")) as DocumentSaveResult.Saved).id
        val id = (fx.documents.addImage(documentId, byteArrayOf(1, 2, 3), "image/jpeg") as DocumentImageResult.Saved).id
        val localPath = fx.documents.observeImages(documentId).first().single().localPath

        fx.documents.deleteImage(id)

        assertTrue(fx.documents.observeImages(documentId).first().isEmpty())
        assertFalse(File(localPath).exists())
        assertEquals(1, fx.fileStorage.deleted.size)
    }
}
