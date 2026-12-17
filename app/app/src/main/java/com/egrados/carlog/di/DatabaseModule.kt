package com.egrados.carlog.di

import android.content.Context
import androidx.room.Room
import com.egrados.carlog.BuildConfig
import com.egrados.carlog.data.local.CarLogDatabase
import com.egrados.carlog.data.local.dao.ActivityDao
import com.egrados.carlog.data.local.dao.AlertStateDao
import com.egrados.carlog.data.local.dao.DocumentTypeDao
import com.egrados.carlog.data.local.dao.MaintenanceDao
import com.egrados.carlog.data.local.dao.MaintenanceFileDao
import com.egrados.carlog.data.local.dao.MileageDao
import com.egrados.carlog.data.local.dao.PartDao
import com.egrados.carlog.data.local.dao.PlanDao
import com.egrados.carlog.data.local.dao.ServiceDao
import com.egrados.carlog.data.local.dao.SettingsDao
import com.egrados.carlog.data.local.dao.VehicleDao
import com.egrados.carlog.data.local.dao.VehicleDocumentDao
import com.egrados.carlog.data.local.dao.VehicleDocumentFileDao
import com.egrados.carlog.data.sync.RoomTransactionRunner
import com.egrados.carlog.data.sync.TransactionRunner
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): CarLogDatabase =
        Room.databaseBuilder(context, CarLogDatabase::class.java, CarLogDatabase.NAME).apply {
            // Solo en desarrollo: si cambia el esquema se recrea la base local (los datos se
            // vuelven a descargar de Supabase). En la versión final se usarán migraciones.
            if (BuildConfig.DEBUG) fallbackToDestructiveMigration(dropAllTables = true)
        }.build()

    @Provides fun provideVehicleDao(db: CarLogDatabase): VehicleDao = db.vehicleDao()
    @Provides fun provideMileageDao(db: CarLogDatabase): MileageDao = db.mileageDao()
    @Provides fun providePlanDao(db: CarLogDatabase): PlanDao = db.planDao()
    @Provides fun provideMaintenanceDao(db: CarLogDatabase): MaintenanceDao = db.maintenanceDao()
    @Provides fun provideMaintenanceFileDao(db: CarLogDatabase): MaintenanceFileDao = db.maintenanceFileDao()
    @Provides fun provideActivityDao(db: CarLogDatabase): ActivityDao = db.activityDao()
    @Provides fun provideServiceDao(db: CarLogDatabase): ServiceDao = db.serviceDao()
    @Provides fun providePartDao(db: CarLogDatabase): PartDao = db.partDao()
    @Provides fun provideSettingsDao(db: CarLogDatabase): SettingsDao = db.settingsDao()
    @Provides fun provideAlertStateDao(db: CarLogDatabase): AlertStateDao = db.alertStateDao()
    @Provides fun provideDocumentTypeDao(db: CarLogDatabase): DocumentTypeDao = db.documentTypeDao()
    @Provides fun provideVehicleDocumentDao(db: CarLogDatabase): VehicleDocumentDao = db.vehicleDocumentDao()
    @Provides fun provideVehicleDocumentFileDao(db: CarLogDatabase): VehicleDocumentFileDao = db.vehicleDocumentFileDao()

    @Provides
    @Singleton
    fun provideTransactionRunner(db: CarLogDatabase): TransactionRunner = RoomTransactionRunner(db)

    /** Reloj del sistema; se inyecta para poder probar la lógica que depende de la fecha. */
    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()
}
