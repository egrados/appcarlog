package com.egrados.carlog.ui.home

import com.egrados.carlog.domain.model.DueResult
import com.egrados.carlog.domain.model.DueStatus
import com.egrados.carlog.domain.model.PlanItemConfig
import com.egrados.carlog.domain.model.PlanItemStatus
import com.egrados.carlog.domain.model.VehicleDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAttentionBuilderTest {

    private fun label(item: AttentionItem): String = when (item) {
        is AttentionItem.Maintenance -> item.status.activityName
        is AttentionItem.Document -> item.document.documentTypeName
    }

    private fun maintenance(
        vehicleId: String,
        vehicleName: String,
        activityName: String,
        status: DueStatus,
        remainingKm: Int? = null,
        remainingDays: Long? = null,
    ) = AttentionItem.Maintenance(
        vehicleId = vehicleId,
        vehicleName = vehicleName,
        status = PlanItemStatus(
            planItemId = "$vehicleId-$activityName",
            activityId = "a-$activityName",
            activityName = activityName,
            due = DueResult(status = status, remainingKm = remainingKm, remainingDays = remainingDays),
            config = PlanItemConfig(),
        ),
    )

    private fun document(
        vehicleId: String,
        vehicleName: String,
        typeName: String,
        status: DueStatus,
        remainingDays: Long? = null,
    ) = AttentionItem.Document(
        vehicleId = vehicleId,
        vehicleName = vehicleName,
        document = VehicleDocument(
            id = "$vehicleId-$typeName",
            vehicleId = vehicleId,
            documentTypeId = "t-$typeName",
            documentTypeName = typeName,
            hasExpiry = true,
            number = null,
            issueDate = null,
            expiryDate = null,
            notes = null,
            isHistorical = false,
            due = DueResult(status = status, remainingDays = remainingDays),
            isSynced = true,
        ),
    )

    @Test
    fun `solo incluye actividades pendientes o proximas`() {
        val all = listOf(
            maintenance("v1", "Hyundai", "Aceite", DueStatus.OK),
            maintenance("v1", "Hyundai", "Filtro", DueStatus.OVERDUE),
            maintenance("v2", "Toyota", "Frenos", DueStatus.UPCOMING),
            maintenance("v2", "Toyota", "Bujías", DueStatus.NO_DATA),
            maintenance("v2", "Toyota", "Correas", DueStatus.NOT_PERIODIC),
        )

        val result = HomeAttentionBuilder.build(all)

        assertEquals(setOf("Filtro", "Frenos"), result.map(::label).toSet())
    }

    @Test
    fun `ordena por urgencia entre vehiculos distintos`() {
        val all = listOf(
            maintenance("v1", "Hyundai", "Proxima", DueStatus.UPCOMING, remainingKm = 500),
            maintenance("v2", "Toyota", "Vencida", DueStatus.OVERDUE),
        )

        val result = HomeAttentionBuilder.build(all)

        assertEquals(listOf("Vencida", "Proxima"), result.map(::label))
    }

    @Test
    fun `a igual estado ordena por el que tiene menos margen`() {
        val all = listOf(
            maintenance("v1", "Hyundai", "Lejos", DueStatus.UPCOMING, remainingKm = 500),
            maintenance("v2", "Toyota", "Cerca", DueStatus.UPCOMING, remainingKm = 50),
        )

        val result = HomeAttentionBuilder.build(all)

        assertEquals(listOf("Cerca", "Lejos"), result.map(::label))
    }

    @Test
    fun `sin actividades que requieran atencion devuelve una lista vacia`() {
        val all = listOf(maintenance("v1", "Hyundai", "Aceite", DueStatus.OK))
        assertTrue(HomeAttentionBuilder.build(all).isEmpty())
    }

    @Test
    fun `incluye documentos vencidos o por vencer junto con las actividades`() {
        val all = listOf(
            maintenance("v1", "Hyundai", "Aceite", DueStatus.OK),
            document("v1", "Hyundai", "SOAT", DueStatus.OVERDUE, remainingDays = -3),
            document("v2", "Toyota", "Tarjeta de propiedad", DueStatus.NOT_PERIODIC),
        )

        val result = HomeAttentionBuilder.build(all)

        assertEquals(listOf("SOAT"), result.map(::label))
    }

    @Test
    fun `entre un documento y una actividad ordena por urgencia`() {
        val all = listOf(
            maintenance("v1", "Hyundai", "Proxima", DueStatus.UPCOMING, remainingKm = 500),
            document("v2", "Toyota", "SOAT", DueStatus.OVERDUE, remainingDays = -1),
        )

        val result = HomeAttentionBuilder.build(all)

        assertEquals(listOf("SOAT", "Proxima"), result.map(::label))
    }
}
