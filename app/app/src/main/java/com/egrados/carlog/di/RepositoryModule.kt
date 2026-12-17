package com.egrados.carlog.di

import com.egrados.carlog.data.repository.CatalogRepository
import com.egrados.carlog.data.repository.CatalogRepositoryImpl
import com.egrados.carlog.data.repository.DocumentRepository
import com.egrados.carlog.data.repository.DocumentRepositoryImpl
import com.egrados.carlog.data.repository.MaintenanceRepository
import com.egrados.carlog.data.repository.MaintenanceRepositoryImpl
import com.egrados.carlog.data.repository.MileageRepository
import com.egrados.carlog.data.repository.MileageRepositoryImpl
import com.egrados.carlog.data.repository.PlanRepository
import com.egrados.carlog.data.repository.PlanRepositoryImpl
import com.egrados.carlog.data.repository.SettingsRepository
import com.egrados.carlog.data.repository.SettingsRepositoryImpl
import com.egrados.carlog.data.repository.VehicleRepository
import com.egrados.carlog.data.repository.VehicleRepositoryImpl
import com.egrados.carlog.data.storage.FileStorage
import com.egrados.carlog.data.storage.SupabaseFileStorage
import com.egrados.carlog.data.sync.SyncScheduler
import com.egrados.carlog.data.sync.SyncTrigger
import com.egrados.carlog.util.IdGenerator
import com.egrados.carlog.util.UuidGenerator
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds abstract fun bindVehicleRepository(impl: VehicleRepositoryImpl): VehicleRepository
    @Binds abstract fun bindMileageRepository(impl: MileageRepositoryImpl): MileageRepository
    @Binds abstract fun bindPlanRepository(impl: PlanRepositoryImpl): PlanRepository
    @Binds abstract fun bindMaintenanceRepository(impl: MaintenanceRepositoryImpl): MaintenanceRepository
    @Binds abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository
    @Binds abstract fun bindDocumentRepository(impl: DocumentRepositoryImpl): DocumentRepository
    @Binds abstract fun bindCatalogRepository(impl: CatalogRepositoryImpl): CatalogRepository
    @Binds abstract fun bindFileStorage(impl: SupabaseFileStorage): FileStorage
    @Binds abstract fun bindSyncTrigger(impl: SyncScheduler): SyncTrigger
    @Binds abstract fun bindIdGenerator(impl: UuidGenerator): IdGenerator
}
