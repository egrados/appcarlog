package com.egrados.carlog.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.egrados.carlog.R

/** Pestañas de la navegación principal (sección 21 de la especificación). */
enum class TopLevelDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Home(Routes.HOME, R.string.nav_home, Icons.Filled.Home),
    Vehicles(Routes.VEHICLES_GRAPH, R.string.nav_vehicles, Icons.Filled.DirectionsCar),
    Maintenance(Routes.MAINTENANCE, R.string.nav_maintenance, Icons.Filled.Build),
    Documents(Routes.DOCUMENTS, R.string.nav_documents, Icons.Filled.Description),
    Settings(Routes.SETTINGS, R.string.nav_settings, Icons.Filled.Settings),
}
