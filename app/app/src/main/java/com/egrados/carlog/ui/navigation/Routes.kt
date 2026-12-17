package com.egrados.carlog.ui.navigation

/** Rutas de navegación. Las de vehículos forman un grafo anidado con su propia pila de pantallas. */
object Routes {
    const val HOME = "home"
    const val MAINTENANCE = "maintenance"
    const val DOCUMENTS = "documents"
    const val SETTINGS = "settings"

    /** Grafo de la pestaña "Vehículos". */
    const val VEHICLES_GRAPH = "vehicles"
    const val VEHICLE_LIST = "vehicle_list"

    const val VEHICLE_FORM = "vehicle_form?id={id}"
    fun vehicleForm(id: String? = null): String = if (id == null) "vehicle_form" else "vehicle_form?id=$id"

    const val VEHICLE_DETAIL = "vehicle/{id}"
    fun vehicleDetail(id: String): String = "vehicle/$id"

    const val MILEAGE_HISTORY = "vehicle/{id}/mileage"
    fun mileageHistory(id: String): String = "vehicle/$id/mileage"

    const val PLAN = "vehicle/{id}/plan"
    fun plan(id: String): String = "vehicle/$id/plan"

    const val PLAN_ITEM = "vehicle/{id}/plan_item?itemId={itemId}&activityId={activityId}"
    fun planItemEdit(vehicleId: String, itemId: String): String = "vehicle/$vehicleId/plan_item?itemId=$itemId"
    fun planItemAdd(vehicleId: String, activityId: String): String = "vehicle/$vehicleId/plan_item?activityId=$activityId"

    const val MAINTENANCE_FORM = "vehicle/{id}/maintenance_new?maintenanceId={maintenanceId}"
    fun maintenanceForm(vehicleId: String): String = "vehicle/$vehicleId/maintenance_new"
    fun maintenanceEdit(vehicleId: String, maintenanceId: String): String =
        "vehicle/$vehicleId/maintenance_new?maintenanceId=$maintenanceId"

    const val MAINTENANCE_HISTORY = "vehicle/{id}/maintenances"
    fun maintenanceHistory(vehicleId: String): String = "vehicle/$vehicleId/maintenances"

    const val MAINTENANCE_DETAIL = "vehicle/{id}/maintenances/{maintenanceId}"
    fun maintenanceDetail(vehicleId: String, maintenanceId: String): String = "vehicle/$vehicleId/maintenances/$maintenanceId"

    const val ACTIVITY_HISTORY = "vehicle/{id}/activity/{activityId}/history"
    fun activityHistory(vehicleId: String, activityId: String): String = "vehicle/$vehicleId/activity/$activityId/history"

    const val DOCUMENT_FORM = "vehicle/{id}/document_new?documentId={documentId}&renewId={renewId}"
    fun documentForm(vehicleId: String): String = "vehicle/$vehicleId/document_new"
    fun documentEdit(vehicleId: String, documentId: String): String = "vehicle/$vehicleId/document_new?documentId=$documentId"
    fun documentRenew(vehicleId: String, documentId: String): String = "vehicle/$vehicleId/document_new?renewId=$documentId"

    const val DOCUMENT_DETAIL = "vehicle/{id}/documents/{documentId}"
    fun documentDetail(vehicleId: String, documentId: String): String = "vehicle/$vehicleId/documents/$documentId"

    /** Catálogos administrables desde Configuración (sección 21). */
    const val CATALOG_ACTIVITIES = "catalog/activities"
    const val CATALOG_SERVICES = "catalog/services"
    const val CATALOG_PARTS = "catalog/parts"
    const val CATALOG_DOCUMENT_TYPES = "catalog/document_types"

    /** Pantallas a pantalla completa, sin la barra de navegación inferior. */
    fun hidesBottomBar(route: String?): Boolean =
        route?.startsWith("vehicle_form") == true ||
            route?.contains("/plan_item") == true ||
            route?.contains("/maintenance_new") == true ||
            route?.contains("/document_new") == true
}
