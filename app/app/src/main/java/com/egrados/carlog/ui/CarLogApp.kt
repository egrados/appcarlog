package com.egrados.carlog.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.egrados.carlog.R
import com.egrados.carlog.data.alerts.PendingDestination
import com.egrados.carlog.ui.catalog.ActivityCatalogScreen
import com.egrados.carlog.ui.catalog.DocumentTypeCatalogScreen
import com.egrados.carlog.ui.catalog.PartCatalogScreen
import com.egrados.carlog.ui.catalog.ServiceCatalogScreen
import com.egrados.carlog.ui.documents.DocumentDetailScreen
import com.egrados.carlog.ui.documents.DocumentFormScreen
import com.egrados.carlog.ui.documents.DocumentListScreen
import com.egrados.carlog.ui.home.HomeScreen
import com.egrados.carlog.ui.maintenance.ActivityHistoryScreen
import com.egrados.carlog.ui.maintenance.MaintenanceDetailScreen
import com.egrados.carlog.ui.maintenance.MaintenanceFormScreen
import com.egrados.carlog.ui.maintenance.MaintenanceHistoryScreen
import com.egrados.carlog.ui.maintenance.MaintenanceListScreen
import com.egrados.carlog.ui.navigation.Routes
import com.egrados.carlog.ui.navigation.TopLevelDestination
import com.egrados.carlog.ui.plan.PlanItemFormScreen
import com.egrados.carlog.ui.plan.PlanScreen
import com.egrados.carlog.ui.settings.SettingsScreen
import com.egrados.carlog.ui.vehicles.MileageHistoryScreen
import com.egrados.carlog.ui.vehicles.VehicleDetailScreen
import com.egrados.carlog.ui.vehicles.VehicleFormScreen
import com.egrados.carlog.ui.vehicles.VehicleListScreen

@Composable
fun CarLogApp(pendingNavViewModel: PendingNavigationViewModel = hiltViewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination

    // Al tocar una notificación (secciones 16.5 y 17): abre el vehículo o la lista de vehículos.
    val pendingDestination by pendingNavViewModel.destination.collectAsStateWithLifecycle()
    LaunchedEffect(pendingDestination) {
        when (val pending = pendingDestination) {
            is PendingDestination.VehicleDetail -> navController.navigate(Routes.vehicleDetail(pending.vehicleId))
            PendingDestination.VehicleList -> navController.navigate(Routes.VEHICLE_LIST)
            null -> return@LaunchedEffect
        }
        pendingNavViewModel.consume()
    }

    Scaffold(
        bottomBar = {
            if (!Routes.hidesBottomBar(destination?.route)) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { top ->
                        NavigationBarItem(
                            selected = destination?.hierarchy?.any { it.route == top.route } == true,
                            onClick = {
                                navController.navigate(top.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(top.icon, contentDescription = stringResource(top.labelRes)) },
                            label = { Text(stringResource(top.labelRes), maxLines = 1) },
                            // Con cinco pestañas los nombres largos no caben: solo la activa muestra el suyo.
                            alwaysShowLabel = false,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(onOpenVehicle = { id -> navController.navigate(Routes.vehicleDetail(id)) })
            }

            navigation(startDestination = Routes.VEHICLE_LIST, route = Routes.VEHICLES_GRAPH) {
                composable(Routes.VEHICLE_LIST) {
                    VehicleListScreen(
                        onAddVehicle = { navController.navigate(Routes.vehicleForm()) },
                        onOpenVehicle = { id -> navController.navigate(Routes.vehicleDetail(id)) },
                    )
                }
                composable(
                    route = Routes.VEHICLE_FORM,
                    arguments = listOf(
                        navArgument("id") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) {
                    VehicleFormScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    route = Routes.VEHICLE_DETAIL,
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) {
                    VehicleDetailScreen(
                        onBack = { navController.popBackStack() },
                        onEdit = { id -> navController.navigate(Routes.vehicleForm(id)) },
                        onOpenMileageHistory = { id -> navController.navigate(Routes.mileageHistory(id)) },
                        onOpenPlan = { id -> navController.navigate(Routes.plan(id)) },
                        onRegisterMaintenance = { id -> navController.navigate(Routes.maintenanceForm(id)) },
                        onOpenMaintenanceHistory = { id -> navController.navigate(Routes.maintenanceHistory(id)) },
                        onOpenMaintenanceDetail = { vehicleId, maintenanceId ->
                            navController.navigate(Routes.maintenanceDetail(vehicleId, maintenanceId))
                        },
                        onRegisterDocument = { id -> navController.navigate(Routes.documentForm(id)) },
                        onOpenDocumentDetail = { vehicleId, documentId ->
                            navController.navigate(Routes.documentDetail(vehicleId, documentId))
                        },
                    )
                }
                composable(
                    route = Routes.MILEAGE_HISTORY,
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) {
                    MileageHistoryScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = Routes.PLAN,
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) { entry ->
                    val vehicleId = entry.arguments?.getString("id").orEmpty()
                    PlanScreen(
                        onBack = { navController.popBackStack() },
                        onOpenItem = { itemId -> navController.navigate(Routes.planItemEdit(vehicleId, itemId)) },
                        onAddActivity = { activityId -> navController.navigate(Routes.planItemAdd(vehicleId, activityId)) },
                    )
                }
                composable(
                    route = Routes.PLAN_ITEM,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType },
                        navArgument("itemId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("activityId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    val vehicleId = entry.arguments?.getString("id").orEmpty()
                    PlanItemFormScreen(
                        onClose = { navController.popBackStack() },
                        onOpenHistory = { activityId -> navController.navigate(Routes.activityHistory(vehicleId, activityId)) },
                    )
                }
                composable(
                    route = Routes.MAINTENANCE_FORM,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType },
                        navArgument("maintenanceId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) {
                    MaintenanceFormScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    route = Routes.MAINTENANCE_HISTORY,
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) { entry ->
                    val vehicleId = entry.arguments?.getString("id").orEmpty()
                    MaintenanceHistoryScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { maintenanceId -> navController.navigate(Routes.maintenanceDetail(vehicleId, maintenanceId)) },
                    )
                }
                composable(
                    route = Routes.MAINTENANCE_DETAIL,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType },
                        navArgument("maintenanceId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val vehicleId = entry.arguments?.getString("id").orEmpty()
                    val maintenanceId = entry.arguments?.getString("maintenanceId").orEmpty()
                    MaintenanceDetailScreen(
                        onBack = { navController.popBackStack() },
                        onEdit = { navController.navigate(Routes.maintenanceEdit(vehicleId, maintenanceId)) },
                    )
                }
                composable(
                    route = Routes.ACTIVITY_HISTORY,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType },
                        navArgument("activityId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val vehicleId = entry.arguments?.getString("id").orEmpty()
                    ActivityHistoryScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { maintenanceId -> navController.navigate(Routes.maintenanceDetail(vehicleId, maintenanceId)) },
                    )
                }
                composable(
                    route = Routes.DOCUMENT_FORM,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType },
                        navArgument("documentId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("renewId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) {
                    DocumentFormScreen(onClose = { navController.popBackStack() })
                }
                composable(
                    route = Routes.DOCUMENT_DETAIL,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType },
                        navArgument("documentId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val vehicleId = entry.arguments?.getString("id").orEmpty()
                    val documentId = entry.arguments?.getString("documentId").orEmpty()
                    DocumentDetailScreen(
                        onBack = { navController.popBackStack() },
                        onEdit = { navController.navigate(Routes.documentEdit(vehicleId, documentId)) },
                        onRenew = { navController.navigate(Routes.documentRenew(vehicleId, documentId)) },
                    )
                }
            }

            composable(Routes.MAINTENANCE) {
                MaintenanceListScreen(
                    onOpenDetail = { vehicleId, maintenanceId -> navController.navigate(Routes.maintenanceDetail(vehicleId, maintenanceId)) },
                    onRegister = { vehicleId -> navController.navigate(Routes.maintenanceForm(vehicleId)) },
                )
            }
            composable(Routes.DOCUMENTS) {
                DocumentListScreen(
                    onOpenDetail = { vehicleId, documentId -> navController.navigate(Routes.documentDetail(vehicleId, documentId)) },
                    onRegister = { vehicleId -> navController.navigate(Routes.documentForm(vehicleId)) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenActivities = { navController.navigate(Routes.CATALOG_ACTIVITIES) },
                    onOpenServices = { navController.navigate(Routes.CATALOG_SERVICES) },
                    onOpenParts = { navController.navigate(Routes.CATALOG_PARTS) },
                    onOpenDocumentTypes = { navController.navigate(Routes.CATALOG_DOCUMENT_TYPES) },
                )
            }
            composable(Routes.CATALOG_ACTIVITIES) { ActivityCatalogScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.CATALOG_SERVICES) { ServiceCatalogScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.CATALOG_PARTS) { PartCatalogScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.CATALOG_DOCUMENT_TYPES) { DocumentTypeCatalogScreen(onBack = { navController.popBackStack() }) }
        }
    }
}

/** Pantalla provisional hasta implementar cada módulo. */
@Composable
private fun PlaceholderScreen(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("$title — ${stringResource(R.string.placeholder_coming_soon)}")
    }
}
