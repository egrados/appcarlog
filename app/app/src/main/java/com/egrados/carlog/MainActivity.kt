package com.egrados.carlog

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.egrados.carlog.data.alerts.AlertScheduler
import com.egrados.carlog.data.alerts.PendingDestination
import com.egrados.carlog.data.alerts.PendingNavigation
import com.egrados.carlog.data.sync.SyncScheduler
import com.egrados.carlog.ui.AppRoot
import com.egrados.carlog.ui.theme.CarLogTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var syncScheduler: SyncScheduler
    @Inject lateinit var alertScheduler: AlertScheduler
    @Inject lateinit var pendingNavigation: PendingNavigation

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* si se rechaza, la app sigue funcionando (sección 17.1) */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        requestNotificationPermissionIfNeeded()
        setContent {
            CarLogTheme {
                AppRoot()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        // Al abrir la aplicación se sincroniza si hay conexión (no hace nada sin sesión).
        syncScheduler.requestSync()
        // Recalcula los vencimientos ya mismo (sección 17.1), sin esperar a la tarea diaria.
        alertScheduler.runNow()
    }

    /** Al tocar una notificación se abre el vehículo o la lista de vehículos (secciones 16.5 y 17). */
    private fun handleIntent(intent: Intent) {
        intent.getStringExtra(EXTRA_OPEN_VEHICLE_ID)?.let {
            pendingNavigation.open(PendingDestination.VehicleDetail(it))
            return
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_VEHICLE_LIST, false)) {
            pendingNavigation.open(PendingDestination.VehicleList)
        }
    }

    /** Se pide únicamente en Android 13+ y solo si aún no se concedió (sección 17.1). */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    companion object {
        const val EXTRA_OPEN_VEHICLE_ID = "open_vehicle_id"
        const val EXTRA_OPEN_VEHICLE_LIST = "open_vehicle_list"
    }
}
