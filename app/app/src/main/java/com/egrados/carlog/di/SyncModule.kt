package com.egrados.carlog.di

import com.egrados.carlog.data.local.CarLogDatabase
import com.egrados.carlog.data.sync.RemoteDataSource
import com.egrados.carlog.data.sync.RoomCursorStore
import com.egrados.carlog.data.sync.TransactionRunner
import com.egrados.carlog.data.sync.SyncEngine
import com.egrados.carlog.data.sync.syncTables
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SyncModule {

    @Provides
    @Singleton
    fun provideSyncEngine(
        database: CarLogDatabase,
        remote: RemoteDataSource,
        transactions: TransactionRunner,
    ): SyncEngine = SyncEngine(
        tables = database.syncTables(),
        remote = remote,
        cursors = RoomCursorStore(database.syncCursorDao()),
        transactions = transactions,
    )
}
