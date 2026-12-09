package com.example.local

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

enum class SyncEntityType(val label: String, val endpointPath: String) {
    POINT_OVERRIDE("P8 Override", "POST /api/v1/points/{id}/override"),
    ALARM_ACK("Alarm Ack", "POST /api/v1/alarms/{id}/ack"),
    WORK_ORDER("Work Order", "POST /api/v1/tickets"),
    PM_LOG("PM Checklist", "POST /api/v1/pm-logs")
}

enum class SyncItemStatus(val label: String) {
    PENDING("Pending"),
    SYNCING("Syncing"),
    FAILED("Retry")
}

/**
 * Room-ready offline queue entity designed to be annotated with @Entity(tableName = "offline_sync_queue")
 * when wired to Android Room SQLite in Google Antigravity.
 */
@Serializable
data class OfflineSyncQueueItem(
    val id: String,
    val entityType: SyncEntityType,
    val targetId: String,
    val title: String,
    val subtitle: String,
    val payloadJson: String,
    val createdAt: String,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val retryCount: Int = 0,
    val status: SyncItemStatus = SyncItemStatus.PENDING
)

/**
 * Persistence contract for offline-first BMS operations.
 * Swap InMemorySyncRepository with a Room-backed RoomSyncRepository in Antigravity
 * without altering ViewModels or Compose screens.
 */
interface SyncRepository {
    val pendingItems: StateFlow<List<OfflineSyncQueueItem>>

    suspend fun enqueue(item: OfflineSyncQueueItem)
    suspend fun markFailed(id: String)
    suspend fun remove(id: String)
    suspend fun clearAll()
}

class InMemorySyncRepository : SyncRepository {
    private val _pendingItems = MutableStateFlow<List<OfflineSyncQueueItem>>(emptyList())
    override val pendingItems: StateFlow<List<OfflineSyncQueueItem>> = _pendingItems.asStateFlow()

    override suspend fun enqueue(item: OfflineSyncQueueItem) {
        _pendingItems.update { current -> listOf(item) + current }
    }

    override suspend fun markFailed(id: String) {
        _pendingItems.update { list ->
            list.map { item ->
                if (item.id == id) {
                    item.copy(retryCount = item.retryCount + 1, status = SyncItemStatus.FAILED)
                } else item
            }
        }
    }

    override suspend fun remove(id: String) {
        _pendingItems.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun clearAll() {
        _pendingItems.value = emptyList()
    }
}
