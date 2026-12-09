package com.example.domain.repository

import com.example.domain.model.AlarmPriority
import com.example.domain.model.BuildingSnapshot
import com.example.domain.model.ConnectionMode
import com.example.domain.model.FaultScenario
import com.example.domain.model.OfflineCommand
import com.example.domain.model.RelinquishDuration
import com.example.domain.model.ShiftAttendanceState
import com.example.domain.model.UserRole
import com.example.domain.model.WorkOrderStatus
import com.example.local.OfflineSyncQueueItem
import com.example.network.BackendSettingsConfig
import kotlinx.coroutines.flow.StateFlow

/**
 * Clean telemetry and command contract designed for drop-in FastAPI + TimescaleDB + WebSocket
 * replacement in Google Antigravity without modifying ViewModels or Compose screens.
 */
interface BmsRepository {
    val snapshot: StateFlow<BuildingSnapshot>
    val connectionMode: StateFlow<ConnectionMode>
    val activeRole: StateFlow<UserRole>
    val offlineQueue: StateFlow<List<OfflineCommand>>
    val syncQueue: StateFlow<List<OfflineSyncQueueItem>>
    val shiftAttendance: StateFlow<ShiftAttendanceState>
    val backendConfig: StateFlow<BackendSettingsConfig>

    fun setRole(role: UserRole)
    suspend fun toggleConnectionMode(): Result<Int>
    fun updateBackendConfig(baseUrl: String, useLiveCloudServer: Boolean)
    fun toggleShiftAttendance(): String

    suspend fun writeManualOverrideP8(
        assetId: String,
        pointId: String,
        targetValue: Double,
        duration: RelinquishDuration
    ): Result<String>

    suspend fun relinquishManualP8(
        assetId: String,
        pointId: String
    ): Result<String>

    suspend fun acknowledgeAlarm(alarmId: String): Result<String>
    suspend fun advanceWorkOrder(orderId: String, nextStatus: WorkOrderStatus): Result<Unit>

    suspend fun createWorkOrder(
        assetId: String,
        title: String,
        description: String,
        priority: AlarmPriority,
        photoLabel: String?
    ): Result<String>

    suspend fun submitPmChecklist(
        chwsTempC: Double,
        chwrTempC: Double,
        approachTempC: Double,
        filterDeltaPPa: Int,
        checks: Map<String, Boolean>
    ): Result<String>

    suspend fun flushOfflineQueue(): Result<Int>
    suspend fun clearAuditLog(): Result<Unit>
    suspend fun triggerFaultScenario(scenario: FaultScenario)
}
