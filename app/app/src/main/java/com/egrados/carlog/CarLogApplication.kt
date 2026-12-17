package com.egrados.carlog

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.egrados.carlog.data.alerts.AlertScheduler
import com.egrados.carlog.data.alerts.NotificationHelper
import com.egrados.carlog.data.sync.SyncScheduler
import com.egrados.carlog.dev.DevMode
import com.egrados.carlog.dev.DevSeeder
import com.egrados.carlog.di.ApplicationScope
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class CarLogApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var syncScheduler: SyncScheduler
    @Inject lateinit var alertScheduler: AlertScheduler
    @Inject lateinit var notificationHelper: NotificationHelper
    @Inject lateinit var devSeeder: DevSeeder
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    // WorkManager se inicializa aquí (y no de forma automática) para que use Hilt.
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        notificationHelper.ensureChannel()
        // Sincronización y alertas periódicas; no se duplican si ya estaban programadas.
        syncScheduler.schedulePeriodic()
        alertScheduler.schedulePeriodic()
        // Solo en el modo de desarrollo de depuración (ver DevMode): usuario simulado.
        if (DevMode.isActive) appScope.launch { devSeeder.seedIfNeeded() }
    }
}
