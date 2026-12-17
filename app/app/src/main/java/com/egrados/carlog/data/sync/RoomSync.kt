package com.egrados.carlog.data.sync

import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.egrados.carlog.data.local.dao.SyncCursorDao
import com.egrados.carlog.data.local.entity.SyncCursorEntity

/** Transacciones de Room para el motor de sincronización. */
class RoomTransactionRunner(private val database: RoomDatabase) : TransactionRunner {
    override suspend fun <T> run(block: suspend () -> T): T = database.withTransaction { block() }
}

/** Cursores de descarga guardados en Room. */
class RoomCursorStore(private val dao: SyncCursorDao) : CursorStore {
    override suspend fun get(table: String): SyncCursor? =
        dao.get(table)?.let { SyncCursor(updatedAt = it.updatedAt, id = it.rowId) }

    override suspend fun set(table: String, cursor: SyncCursor) {
        dao.upsert(SyncCursorEntity(tableName = table, updatedAt = cursor.updatedAt, rowId = cursor.id))
    }

    override suspend fun clear() = dao.clear()
}
