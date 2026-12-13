package com.example.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_snapshots")
data class CachedSnapshotEntity(
    @PrimaryKey val id: String = SINGLETON_ID,
    val snapshotJson: String,
    val deviceStatus: String,
    val lastSuccessfulEpochMs: Long,
    val baseUrl: String
) {
    companion object {
        const val SINGLETON_ID = "primary_hospital_snapshot"
    }
}

@Entity(tableName = "pending_tickets")
data class PendingTicketEntity(
    @PrimaryKey val id: String,
    val assetId: String,
    val title: String,
    val description: String,
    val severity: String,
    val createdByRole: String,
    val photoAttachmentRef: String?,
    val linkedAlarmId: String?,
    val createdAtLabel: String,
    val createdAtEpochMs: Long,
    val retryCount: Int = 0,
    val status: String = SyncItemStatus.PENDING.name,
    val lastError: String? = null
)

@Entity(tableName = "pending_pm_logs")
data class PendingPmLogEntity(
    @PrimaryKey val id: String,
    val checklistId: String,
    val assetId: String,
    val chwsTempC: Double,
    val chwrTempC: Double,
    val approachTempC: Double,
    val filterDeltaPPa: Int,
    val checksJson: String,
    val signedByRole: String,
    val signedAtIso: String,
    val createdAtLabel: String,
    val createdAtEpochMs: Long,
    val retryCount: Int = 0,
    val status: String = SyncItemStatus.PENDING.name,
    val lastError: String? = null
)

@Entity(tableName = "pending_acks")
data class PendingAckEntity(
    @PrimaryKey val id: String,
    val alarmId: String,
    val operatorRole: String,
    val acknowledgedAtIso: String,
    val note: String?,
    val createdAtLabel: String,
    val createdAtEpochMs: Long,
    val retryCount: Int = 0,
    val status: String = SyncItemStatus.PENDING.name,
    val lastError: String? = null
)

@Dao
interface OfflineOutboxDao {
    @Query("SELECT * FROM cached_snapshots WHERE id = :id LIMIT 1")
    fun observeCachedSnapshot(id: String = CachedSnapshotEntity.SINGLETON_ID): Flow<CachedSnapshotEntity?>

    @Query("SELECT * FROM cached_snapshots WHERE id = :id LIMIT 1")
    suspend fun getCachedSnapshot(id: String = CachedSnapshotEntity.SINGLETON_ID): CachedSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedSnapshot(entity: CachedSnapshotEntity)

    // Pending Tickets
    @Query("SELECT * FROM pending_tickets ORDER BY createdAtEpochMs DESC")
    fun observePendingTickets(): Flow<List<PendingTicketEntity>>

    @Query("SELECT * FROM pending_tickets ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingTickets(): List<PendingTicketEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingTicket(entity: PendingTicketEntity)

    @Query("DELETE FROM pending_tickets WHERE id = :id")
    suspend fun deletePendingTicket(id: String)

    @Query("UPDATE pending_tickets SET retryCount = retryCount + 1, status = :status, lastError = :error WHERE id = :id")
    suspend fun markTicketRetry(id: String, status: String = SyncItemStatus.FAILED.name, error: String? = null)

    // Pending PM Logs
    @Query("SELECT * FROM pending_pm_logs ORDER BY createdAtEpochMs DESC")
    fun observePendingPmLogs(): Flow<List<PendingPmLogEntity>>

    @Query("SELECT * FROM pending_pm_logs ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingPmLogs(): List<PendingPmLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingPmLog(entity: PendingPmLogEntity)

    @Query("DELETE FROM pending_pm_logs WHERE id = :id")
    suspend fun deletePendingPmLog(id: String)

    @Query("UPDATE pending_pm_logs SET retryCount = retryCount + 1, status = :status, lastError = :error WHERE id = :id")
    suspend fun markPmLogRetry(id: String, status: String = SyncItemStatus.FAILED.name, error: String? = null)

    // Pending Alarm Acks
    @Query("SELECT * FROM pending_acks ORDER BY createdAtEpochMs DESC")
    fun observePendingAcks(): Flow<List<PendingAckEntity>>

    @Query("SELECT * FROM pending_acks ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingAcks(): List<PendingAckEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingAck(entity: PendingAckEntity)

    @Query("DELETE FROM pending_acks WHERE id = :id")
    suspend fun deletePendingAck(id: String)

    @Query("UPDATE pending_acks SET retryCount = retryCount + 1, status = :status, lastError = :error WHERE id = :id")
    suspend fun markAckRetry(id: String, status: String = SyncItemStatus.FAILED.name, error: String? = null)

    @Query("DELETE FROM pending_tickets")
    suspend fun clearTickets()

    @Query("DELETE FROM pending_pm_logs")
    suspend fun clearPmLogs()

    @Query("DELETE FROM pending_acks")
    suspend fun clearAcks()
}

@Database(
    entities = [
        CachedSnapshotEntity::class,
        PendingTicketEntity::class,
        PendingPmLogEntity::class,
        PendingAckEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class OfflineDatabase : RoomDatabase() {
    abstract fun outboxDao(): OfflineOutboxDao

    companion object {
        @Volatile
        private var INSTANCE: OfflineDatabase? = null

        fun getInstance(context: Context): OfflineDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OfflineDatabase::class.java,
                    "aetherbms_offline.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
