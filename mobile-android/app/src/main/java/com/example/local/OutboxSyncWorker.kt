package com.example.local

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.network.AetherBmsApiService
import com.example.network.AlarmAckRequestDto
import com.example.network.BmsApiException
import com.example.network.BmsNetworkJson
import com.example.network.CreateTicketRequestDto
import com.example.network.KtorAetherBmsApiService
import com.example.network.SubmitPmLogRequestDto

/**
 * WorkManager outbox synchronization worker.
 * Flushes Field Ops offline queue items (Alarm Acks, Work Orders, PM Logs) when
 * network connectivity returns. Never stores or replays equipment actuation commands.
 */
class OutboxSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = BmsPreferencesStore(applicationContext)
        val config = prefs.getBackendConfig()
        if (!config.useLiveCloudServer) {
            return Result.success()
        }
        val session = prefs.getAuthSession()
        val apiService = KtorAetherBmsApiService(
            baseUrlProvider = { config.normalizedBaseUrl },
            tokenProvider = { session.jwtToken }
        )
        val dao = OfflineDatabase.getInstance(applicationContext).outboxDao()

        val outcome = drainOutbox(dao, apiService)
        return if (outcome.transientFailures > 0) Result.retry() else Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "aetherbms_outbox_sync"

        data class DrainOutcome(
            val syncedCount: Int,
            val permanentFailures: Int,
            val transientFailures: Int
        )

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<OutboxSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }

        suspend fun drainOutbox(
            dao: OfflineOutboxDao,
            apiService: AetherBmsApiService
        ): DrainOutcome {
            var synced = 0
            var permanent = 0
            var transient = 0

            // 1. Alarm Acknowledgements
            for (ack in dao.getPendingAcks()) {
                val res = apiService.acknowledgeAlarm(
                    alarmId = ack.alarmId,
                    request = AlarmAckRequestDto(
                        operatorRole = ack.operatorRole,
                        acknowledgedAtIso = ack.acknowledgedAtIso,
                        note = ack.note
                    )
                )
                if (res.isSuccess) {
                    dao.deletePendingAck(ack.id)
                    synced += 1
                } else {
                    val err = res.exceptionOrNull()
                    if (err is BmsApiException && err.isPermanentClientRejection) {
                        dao.deletePendingAck(ack.id)
                        permanent += 1
                    } else {
                        dao.markAckRetry(ack.id, error = err?.message)
                        transient += 1
                    }
                }
            }

            // 2. Work Orders / Tickets
            for (ticket in dao.getPendingTickets()) {
                val res = apiService.createTicket(
                    CreateTicketRequestDto(
                        assetId = ticket.assetId,
                        title = ticket.title,
                        description = ticket.description,
                        severity = ticket.severity,
                        createdByRole = ticket.createdByRole,
                        photoAttachmentRef = ticket.photoAttachmentRef,
                        linkedAlarmId = ticket.linkedAlarmId
                    )
                )
                if (res.isSuccess) {
                    dao.deletePendingTicket(ticket.id)
                    synced += 1
                } else {
                    val err = res.exceptionOrNull()
                    if (err is BmsApiException && err.isPermanentClientRejection) {
                        dao.deletePendingTicket(ticket.id)
                        permanent += 1
                    } else {
                        dao.markTicketRetry(ticket.id, error = err?.message)
                        transient += 1
                    }
                }
            }

            // 3. Preventive Maintenance Logs
            for (pm in dao.getPendingPmLogs()) {
                val checksMap = runCatching {
                    BmsNetworkJson.instance.decodeFromString<Map<String, Boolean>>(pm.checksJson)
                }.getOrDefault(emptyMap())
                val res = apiService.submitPmLog(
                    SubmitPmLogRequestDto(
                        checklistId = pm.checklistId,
                        assetId = pm.assetId,
                        chwsTempC = pm.chwsTempC,
                        chwrTempC = pm.chwrTempC,
                        approachTempC = pm.approachTempC,
                        filterDeltaPPa = pm.filterDeltaPPa,
                        checks = checksMap,
                        signedByRole = pm.signedByRole,
                        signedAtIso = pm.signedAtIso
                    )
                )
                if (res.isSuccess) {
                    dao.deletePendingPmLog(pm.id)
                    synced += 1
                } else {
                    val err = res.exceptionOrNull()
                    if (err is BmsApiException && err.isPermanentClientRejection) {
                        dao.deletePendingPmLog(pm.id)
                        permanent += 1
                    } else {
                        dao.markPmLogRetry(pm.id, error = err?.message)
                        transient += 1
                    }
                }
            }

            return DrainOutcome(synced, permanent, transient)
        }
    }
}
