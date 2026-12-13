package com.example.data.remote

import com.example.domain.model.AhuUnit
import com.example.domain.model.AlarmPriority
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.BacnetPriorityArray
import com.example.domain.model.BacnetPrioritySlot
import com.example.domain.model.BmsAlarm
import com.example.domain.model.BuildingSnapshot
import com.example.domain.model.ChillerUnit
import com.example.domain.model.ClinicalZone
import com.example.domain.model.ControllablePoint
import com.example.domain.model.EquipmentRunState
import com.example.domain.model.FloorEquipmentItem
import com.example.domain.model.FloorSummary
import com.example.domain.model.HeatPumpUnit
import com.example.domain.model.PmChecklistSubmission
import com.example.domain.model.PumpUnit
import com.example.domain.model.TerminalVavUnit
import com.example.domain.model.UserRole
import com.example.domain.model.WorkOrder
import com.example.domain.model.WorkOrderStatus
import com.example.network.AlarmDto
import com.example.network.BuildingSnapshotDto
import com.example.network.ClinicalZoneDto
import com.example.network.FloorSnapshotDto
import com.example.network.FloorSummaryDto
import com.example.network.PointDetailDto
import com.example.network.TicketDto
import com.example.network.TrendSampleDto
import kotlin.math.abs

data class ZoneClinicalSpec(
    val code: String,
    val shortTitle: String,
    val tempMinC: Double,
    val tempMaxC: Double,
    val rhMinPercent: Int,
    val rhMaxPercent: Int,
    val ashraeStandard: String,
    val vavId: String,
    val vavName: String
)

data class LiveTrendSeriesBundle(
    val chwsWaterSeries: List<Float> = emptyList(),
    val chwrWaterSeries: List<Float> = emptyList(),
    val efficiencyKwPerTrSeries: List<Float> = emptyList(),
    val zoneTempSeries: List<Float> = emptyList(),
    val zoneRhSeries: List<Float> = emptyList(),
    val ahuSatSeries: List<Float> = emptyList(),
    val powerKwSeries: List<Float> = emptyList()
)

object SnapshotDtoMapper {

    private val zoneSpecs = mapOf(
        "CORE_OT" to ZoneClinicalSpec(
            code = "OT",
            shortTitle = "Core OT/ICU",
            tempMinC = 19.0,
            tempMaxC = 22.0,
            rhMinPercent = 40,
            rhMaxPercent = 60,
            ashraeStandard = "ASHRAE 170 Class B/C",
            vavId = "VAV-101",
            vavName = "Core OT/ICU Box"
        ),
        "NORTH_ICU" to ZoneClinicalSpec(
            code = "ICU",
            shortTitle = "North ICU",
            tempMinC = 21.0,
            tempMaxC = 24.0,
            rhMinPercent = 40,
            rhMaxPercent = 60,
            ashraeStandard = "ASHRAE 170 Critical Care",
            vavId = "VAV-102",
            vavName = "North ICU Box"
        ),
        "SOUTH_NICU" to ZoneClinicalSpec(
            code = "NICU",
            shortTitle = "South NICU",
            tempMinC = 22.0,
            tempMaxC = 25.0,
            rhMinPercent = 45,
            rhMaxPercent = 60,
            ashraeStandard = "NABH NICU 45-60% RH",
            vavId = "VAV-103",
            vavName = "South NICU Box"
        ),
        "EAST_BMT" to ZoneClinicalSpec(
            code = "BMT",
            shortTitle = "East BMT",
            tempMinC = 20.5,
            tempMaxC = 23.5,
            rhMinPercent = 35,
            rhMaxPercent = 55,
            ashraeStandard = "ASHRAE 170 Isolation +15 Pa",
            vavId = "VAV-104",
            vavName = "East BMT Isolation Box"
        ),
        "WEST_OPD" to ZoneClinicalSpec(
            code = "OPD",
            shortTitle = "West OPD",
            tempMinC = 22.0,
            tempMaxC = 26.0,
            rhMinPercent = 40,
            rhMaxPercent = 65,
            ashraeStandard = "NABH General Ward",
            vavId = "VAV-105",
            vavName = "West OPD/Ward Box"
        )
    )

    fun toDomain(
        dto: BuildingSnapshotDto,
        previous: BuildingSnapshot?,
        trendBundle: LiveTrendSeriesBundle = LiveTrendSeriesBundle(),
        extraPmLogs: List<PmChecklistSubmission> = emptyList(),
        extraAuditLogs: List<AuditLogEntry> = emptyList()
    ): BuildingSnapshot {
        val chwsPoint = buildPoint(
            id = "CH01_CHWS_SP",
            assetId = dto.chiller.id,
            label = "Leaving Water Setpoint",
            unit = "°C",
            min = 6.0,
            max = 8.0,
            step = 0.2,
            scheduleVal = 7.0,
            aiVal = dto.chiller.chwsTempC,
            state = dto.chiller.state,
            previousPoint = previous?.chiller?.setpointPoint
        )
        val pumpPoint = buildPoint(
            id = "CHWP01_VFD_CMD",
            assetId = dto.primaryPump.id,
            label = "Primary Pump VFD Speed",
            unit = "%",
            min = 40.0,
            max = 100.0,
            step = 2.0,
            scheduleVal = 75.0,
            aiVal = dto.primaryPump.vfdPercent.toDouble(),
            state = dto.primaryPump.state,
            previousPoint = previous?.primaryPump?.vfdPoint
        )
        val hpPoint = buildPoint(
            id = "HP01_HW_SP",
            assetId = dto.heatPump.id,
            label = "DHW Supply Temp Setpoint",
            unit = "°C",
            min = 48.0,
            max = 60.0,
            step = 0.5,
            scheduleVal = dto.heatPump.supplyTempC,
            aiVal = null,
            state = dto.heatPump.state,
            previousPoint = previous?.heatPump?.setpointPoint
        )
        val ahuSatPoint = buildPoint(
            id = "AHU01_SAT_SP",
            assetId = dto.mainAhu.id,
            label = "Supply Air Temp Setpoint",
            unit = "°C",
            min = 12.0,
            max = 17.5,
            step = 0.2,
            scheduleVal = 14.5,
            aiVal = dto.mainAhu.supplyAirTempC,
            state = dto.mainAhu.state,
            previousPoint = previous?.mainAhu?.supplyTempPoint
        )
        val ahuFanPoint = buildPoint(
            id = "AHU01_FAN_CMD",
            assetId = dto.mainAhu.id,
            label = "Supply Fan Speed",
            unit = "%",
            min = 40.0,
            max = 100.0,
            step = 2.0,
            scheduleVal = 70.0,
            aiVal = dto.mainAhu.fanSpeedPercent.toDouble(),
            state = dto.mainAhu.state,
            previousPoint = previous?.mainAhu?.fanSpeedPoint
        )
        val ahuCcvPoint = buildPoint(
            id = "AHU01_CCV_CMD",
            assetId = dto.mainAhu.id,
            label = "Cooling Coil Valve",
            unit = "%",
            min = 15.0,
            max = 100.0,
            step = 2.0,
            scheduleVal = 60.0,
            aiVal = dto.mainAhu.coolingValvePercent.toDouble(),
            state = dto.mainAhu.state,
            previousPoint = previous?.mainAhu?.coolingValvePoint
        )

        val zones = dto.zones.map { z -> mapZone(z, previous) }
        val vavs = dto.zones.map { z ->
            val spec = zoneSpecs[z.id]
            TerminalVavUnit(
                id = spec?.vavId ?: "VAV-${z.id}",
                name = spec?.vavName ?: "${z.name} VAV",
                zoneId = z.id,
                state = if (z.vavDamperPercent > 0) EquipmentRunState.RUNNING else EquipmentRunState.STANDBY,
                damperPercent = z.vavDamperPercent,
                reheatValvePercent = z.reheatValvePercent,
                airflowCfm = (z.vavDamperPercent * 14).coerceAtLeast(180),
                setpointC = z.coolingSetpointC
            )
        }

        val alarms = mapAlarmsTree(dto.alarms)
        val workOrders = dto.workOrders.map { mapTicket(it) }

        val chwsWaterTrend = trendBundle.chwsWaterSeries.ifEmpty {
            appendRollingPoint(previous?.trendChwsWater24h, dto.chiller.chwsTempC.toFloat())
        }
        val chwrWaterTrend = trendBundle.chwrWaterSeries.ifEmpty {
            appendRollingPoint(previous?.trendChwrWater24h, dto.chiller.chwrTempC.toFloat())
        }
        val effTrend = trendBundle.efficiencyKwPerTrSeries.ifEmpty {
            appendRollingPoint(previous?.trendEfficiencyKwPerTr24h, dto.chiller.efficiencyKwPerTr.toFloat())
        }
        val avgZoneTemp = if (zones.isEmpty()) 22.0f else zones.map { it.tempC.toFloat() }.average().toFloat()
        val zoneTempTrend = trendBundle.zoneTempSeries.ifEmpty {
            appendRollingPoint(previous?.trendZoneAvg24h, avgZoneTemp)
        }
        val avgZoneRh = if (zones.isEmpty()) 50.0f else zones.map { it.rhPercent.toFloat() }.average().toFloat()
        val zoneRhTrend = trendBundle.zoneRhSeries.ifEmpty {
            appendRollingPoint(previous?.trendZoneRh24h, avgZoneRh)
        }
        val heroPrimaryTrend = trendBundle.ahuSatSeries.ifEmpty {
            appendRollingPoint(previous?.trendChws24h, dto.chiller.dischargeTempC.toFloat())
        }
        val powerTrend = trendBundle.powerKwSeries.ifEmpty {
            appendRollingPoint(previous?.trendPowerKw24h, dto.chiller.powerKw.toFloat())
        }
        val complianceNow = if (zones.isEmpty()) 100f else (zones.count { it.isNabhCompliant } * 100f) / zones.size
        val complianceTrend = appendRollingPoint(previous?.trendComfortCompliance24h, complianceNow)

        return BuildingSnapshot(
            siteName = dto.siteName,
            floorLabel = dto.floorLabel,
            timestampEpochMs = dto.timestampEpochMs,
            deviceStatus = dto.deviceStatus,
            chiller = ChillerUnit(
                id = dto.chiller.id,
                name = dto.chiller.name,
                state = parseRunState(dto.chiller.state),
                chwsTempC = dto.chiller.chwsTempC,
                chwrTempC = dto.chiller.chwrTempC,
                deltaTC = dto.chiller.deltaTC,
                flowLps = dto.chiller.flowLps,
                powerKw = dto.chiller.powerKw,
                coolingLoadTr = dto.chiller.coolingLoadTr,
                efficiencyKwPerTr = dto.chiller.efficiencyKwPerTr,
                cop = dto.chiller.cop,
                loadPercent = dto.chiller.loadPercent,
                dischargeTempC = dto.chiller.dischargeTempC,
                setpointPoint = chwsPoint
            ),
            primaryPump = PumpUnit(
                id = dto.primaryPump.id,
                name = dto.primaryPump.name,
                state = parseRunState(dto.primaryPump.state),
                vfdPercent = dto.primaryPump.vfdPercent,
                diffPressureKpa = dto.primaryPump.diffPressureKpa,
                powerKw = dto.primaryPump.powerKw,
                runtimeHours = dto.primaryPump.runtimeHours,
                vfdPoint = pumpPoint
            ),
            heatPump = HeatPumpUnit(
                id = dto.heatPump.id,
                name = dto.heatPump.name,
                state = parseRunState(dto.heatPump.state),
                supplyTempC = dto.heatPump.supplyTempC,
                returnTempC = dto.heatPump.returnTempC,
                powerKw = dto.heatPump.powerKw,
                cop = dto.heatPump.cop,
                setpointPoint = hpPoint
            ),
            mainAhu = AhuUnit(
                id = dto.mainAhu.id,
                name = dto.mainAhu.name,
                state = parseRunState(dto.mainAhu.state),
                supplyAirTempC = dto.mainAhu.supplyAirTempC,
                returnAirTempC = dto.mainAhu.returnAirTempC,
                staticPressurePa = dto.mainAhu.staticPressurePa,
                fanSpeedPercent = dto.mainAhu.fanSpeedPercent,
                oaDamperPercent = dto.mainAhu.oaDamperPercent,
                coolingValvePercent = dto.mainAhu.coolingValvePercent,
                filterDeltaPPa = dto.mainAhu.filterDeltaPPa,
                supplyTempPoint = ahuSatPoint,
                fanSpeedPoint = ahuFanPoint,
                coolingValvePoint = ahuCcvPoint
            ),
            zones = zones,
            terminalVavs = vavs,
            alarms = alarms,
            workOrders = workOrders,
            pmLogs = (extraPmLogs + (previous?.pmLogs ?: emptyList())).distinctBy { it.id },
            auditLog = (extraAuditLogs + (previous?.auditLog ?: emptyList())).distinctBy { it.id }.take(50),
            trendChws24h = heroPrimaryTrend,
            trendZoneAvg24h = zoneTempTrend,
            trendChwsWater24h = chwsWaterTrend,
            trendChwrWater24h = chwrWaterTrend,
            trendEfficiencyKwPerTr24h = effTrend,
            trendComfortCompliance24h = complianceTrend,
            trendPowerKw24h = powerTrend,
            trendZoneTemp24h = zoneTempTrend,
            trendZoneRh24h = zoneRhTrend
        )
    }

    fun resampleSamples(samples: List<TrendSampleDto>, targetSize: Int = 13): List<Float> {
        if (samples.isEmpty()) return emptyList()
        if (samples.size <= targetSize) {
            val raw = samples.map { it.value.toFloat() }
            return if (raw.size >= 2) raw else listOf(raw.first(), raw.first())
        }
        return List(targetSize) { idx ->
            val mapped = ((idx.toDouble() / (targetSize - 1)) * (samples.size - 1)).toInt()
            samples[mapped].value.toFloat()
        }
    }

    fun computeKwPerTrSeries(
        chws: List<TrendSampleDto>,
        chwr: List<TrendSampleDto>,
        flow: List<TrendSampleDto>,
        power: List<TrendSampleDto>,
        targetSize: Int = 13
    ): List<Float> {
        val chwsR = resampleSamples(chws, targetSize)
        val chwrR = resampleSamples(chwr, targetSize)
        val flowR = resampleSamples(flow, targetSize)
        val powerR = resampleSamples(power, targetSize)
        if (chwsR.isEmpty() || chwrR.isEmpty() || flowR.isEmpty() || powerR.isEmpty()) {
            return emptyList()
        }
        val n = listOf(chwsR.size, chwrR.size, flowR.size, powerR.size).min()
        return List(n) { i ->
            val dt = (chwrR[i] - chwsR[i]).coerceAtLeast(0.8f)
            val tons = ((flowR[i] * 4.186f * dt) / 3.517f).coerceAtLeast(10f)
            (powerR[i] / tons).coerceIn(0.45f, 2.2f)
        }
    }

    private fun mapZone(z: ClinicalZoneDto, previous: BuildingSnapshot?): ClinicalZone {
        val spec = zoneSpecs[z.id]
        val prevZone = previous?.zones?.firstOrNull { it.id == z.id }
        val tempHistory = appendRollingPoint(prevZone?.tempHistory24h, z.tempC.toFloat())
        val rhHistory = appendRollingPoint(prevZone?.rhHistory24h, z.rhPercent.toFloat())
        return ClinicalZone(
            id = z.id,
            code = spec?.code ?: z.id.take(4),
            shortTitle = spec?.shortTitle ?: z.name,
            boptestZoneId = z.boptestZoneId,
            tempC = z.tempC,
            tempMinC = spec?.tempMinC ?: 20.0,
            tempMaxC = spec?.tempMaxC ?: 25.0,
            rhPercent = z.rhPercent,
            rhMinPercent = spec?.rhMinPercent ?: 40,
            rhMaxPercent = spec?.rhMaxPercent ?: 60,
            pressurePa = z.pressurePa,
            coolingSetpointC = z.coolingSetpointC,
            vavDamperPercent = z.vavDamperPercent,
            reheatValvePercent = z.reheatValvePercent,
            ashraeStandard = spec?.ashraeStandard ?: "ASHRAE 170 Clinical Envelope",
            tempHistory24h = tempHistory,
            rhHistory24h = rhHistory
        )
    }

    private fun mapAlarmsTree(dtos: List<AlarmDto>): List<BmsAlarm> {
        val childrenByParent = dtos.filter { it.parentAlarmId != null }.groupBy { it.parentAlarmId!! }
        return dtos
            .filter { it.parentAlarmId == null }
            .map { parent ->
                val children = childrenByParent[parent.id].orEmpty().map { mapSingleAlarm(it, emptyList()) }
                mapSingleAlarm(parent, children)
            }
    }

    private fun mapSingleAlarm(dto: AlarmDto, children: List<BmsAlarm>): BmsAlarm = BmsAlarm(
        id = dto.id,
        assetId = dto.assetId,
        title = dto.title,
        subsystem = dto.subsystem,
        measuredValue = dto.measuredValue,
        limitValue = dto.limitValue,
        priority = parseAlarmPriority(dto.priority),
        timestamp = dto.timestamp,
        isRootCause = dto.isRootCause,
        parentAlarmId = dto.parentAlarmId,
        suppressedChildren = children,
        isAcknowledged = dto.isAcknowledged,
        acknowledgedByRole = parseRoleNullable(dto.acknowledgedBy),
        acknowledgedAt = if (dto.isAcknowledged) dto.timestamp else null
    )

    private fun mapTicket(dto: TicketDto): WorkOrder = WorkOrder(
        id = dto.id,
        assetId = dto.assetId,
        title = dto.title,
        description = dto.description,
        priority = parseAlarmPriority(dto.severity),
        assignee = dto.assignee,
        status = parseWorkOrderStatus(dto.status),
        createdAt = dto.createdAt,
        photoLabel = dto.photoAttachmentRef
    )

    private fun buildPoint(
        id: String,
        assetId: String,
        label: String,
        unit: String,
        min: Double,
        max: Double,
        step: Double,
        scheduleVal: Double,
        aiVal: Double?,
        state: String,
        previousPoint: ControllablePoint?
    ): ControllablePoint {
        val runState = parseRunState(state)
        val p8Val = if (runState == EquipmentRunState.MANUAL_OVERRIDE && aiVal != null) {
            aiVal
        } else {
            previousPoint?.priorityArray?.slots?.firstOrNull { it.level == 8 }?.value
                ?.takeIf { abs(it - (aiVal ?: scheduleVal)) < 0.01 }
        }
        val p6Val = previousPoint?.priorityArray?.slots?.firstOrNull { it.level == 6 }?.value
        val slots = listOf(
            BacnetPrioritySlot(1, "Manual Life Safety", null),
            BacnetPrioritySlot(2, "Auto Life Safety", null),
            BacnetPrioritySlot(3, "Available", null),
            BacnetPrioritySlot(4, "Available", null),
            BacnetPrioritySlot(5, "Critical Equip Control", null),
            BacnetPrioritySlot(6, "Min On/Off Lock", p6Val, if (p6Val != null) "Safety Interlock" else ""),
            BacnetPrioritySlot(7, "Available", null),
            BacnetPrioritySlot(8, "Manual Operator", p8Val, if (p8Val != null) "Backend P8 Override" else ""),
            BacnetPrioritySlot(9, "Available", null),
            BacnetPrioritySlot(10, "Available", null),
            BacnetPrioritySlot(11, "Available", null),
            BacnetPrioritySlot(12, "AI Optimizer", aiVal, if (aiVal != null) "Live Cloud AI/Telemetry" else ""),
            BacnetPrioritySlot(13, "Demand Limit", null),
            BacnetPrioritySlot(14, "Available", null),
            BacnetPrioritySlot(15, "Available", null),
            BacnetPrioritySlot(16, "Schedule", scheduleVal, "24x7 Hospital Schedule")
        )
        return ControllablePoint(
            id = id,
            assetId = assetId,
            label = label,
            unit = unit,
            minValue = min,
            maxValue = max,
            step = step,
            priorityArray = BacnetPriorityArray(
                pointId = id,
                unit = unit,
                slots = slots,
                p8ExpiresAtEpochMs = previousPoint?.priorityArray?.p8ExpiresAtEpochMs
            )
        )
    }

    private fun parseRunState(raw: String): EquipmentRunState = when (raw.lowercase()) {
        "manual_override", "manual p8", "manual" -> EquipmentRunState.MANUAL_OVERRIDE
        "fault", "alarm" -> EquipmentRunState.FAULT
        "standby", "stopped", "off" -> EquipmentRunState.STANDBY
        else -> EquipmentRunState.RUNNING
    }

    private fun parseAlarmPriority(raw: String): AlarmPriority = when (raw.uppercase()) {
        "P1", "P1_CRITICAL", "CRITICAL" -> AlarmPriority.P1_CRITICAL
        "P2", "P2_HIGH", "HIGH" -> AlarmPriority.P2_HIGH
        "P3", "P3_MEDIUM", "MEDIUM" -> AlarmPriority.P3_MEDIUM
        else -> AlarmPriority.P4_INFO
    }

    private fun parseWorkOrderStatus(raw: String): WorkOrderStatus = when (raw.lowercase()) {
        "in_progress", "in progress" -> WorkOrderStatus.IN_PROGRESS
        "no_access", "no access" -> WorkOrderStatus.NO_ACCESS
        "closed", "done" -> WorkOrderStatus.CLOSED
        else -> WorkOrderStatus.OPEN
    }

    private fun parseRoleNullable(raw: String?): UserRole? = when (raw?.lowercase()) {
        "mechanic" -> UserRole.MECHANIC
        "engineer", "plant_engineer" -> UserRole.PLANT_ENGINEER
        "admin", "facility_admin", "super_admin" -> UserRole.FACILITY_ADMIN
        else -> null
    }

    private fun appendRollingPoint(existing: List<Float>?, nextVal: Float, maxLen: Int = 13): List<Float> {
        val base = existing.orEmpty()
        if (base.isEmpty()) return List(maxLen) { nextVal }
        return (base.drop(1) + nextVal).takeLast(maxLen)
    }

    fun mapFloorSummaries(dtos: List<FloorSummaryDto>): List<FloorSummary> = dtos.map { dto ->
        FloorSummary(
            code = dto.code,
            name = dto.name,
            sortOrder = dto.sortOrder,
            floorType = dto.floorType,
            zoneCount = dto.zoneCount,
            equipmentCount = dto.equipmentCount,
            activeAlarmCount = dto.activeAlarmCount,
            powerKw = dto.powerKw,
            ikwPerTr = dto.ikwPerTr,
            avgTempC = dto.avgTempC
        )
    }

    fun mapPointDetailToDomain(pt: PointDetailDto): ControllablePoint {
        val slots = pt.priorityArray.map { s ->
            BacnetPrioritySlot(
                level = s.level,
                name = s.name,
                value = s.value,
                sourceNote = if (s.isLockedSafety) "Safety Lock (P1–P6)" else if (s.value != null) "Active Slot" else ""
            )
        }.ifEmpty {
            listOf(BacnetPrioritySlot(12, "AI Optimizer", pt.curVal, "Live Telemetry"))
        }
        return ControllablePoint(
            id = pt.id,
            assetId = pt.equipId,
            label = pt.label,
            unit = pt.unit,
            minValue = pt.minVal,
            maxValue = pt.maxVal,
            step = pt.stepVal,
            priorityArray = BacnetPriorityArray(
                pointId = pt.id,
                unit = pt.unit,
                slots = slots
            )
        )
    }

    fun mapFloorEquipment(dto: FloorSnapshotDto): List<FloorEquipmentItem> {
        val pointsByEquip = dto.points.groupBy { it.equipId }
        return dto.equipment.map { eq ->
            val pts = pointsByEquip[eq.id].orEmpty().map { mapPointDetailToDomain(it) }
            FloorEquipmentItem(
                id = eq.id,
                floorCode = eq.floorCode,
                spaceId = eq.spaceId,
                name = eq.name,
                brickClass = eq.brickClass,
                subsystem = eq.subsystem,
                status = eq.status,
                hasManualP8 = eq.hasManualP8,
                keyMetrics = eq.keyMetrics,
                controllablePoints = pts
            )
        }
    }

    fun overlayFloorSnapshot(
        base: BuildingSnapshot,
        floorSnap: FloorSnapshotDto
    ): BuildingSnapshot {
        if (floorSnap.floor.code.equals("1F", ignoreCase = true)) {
            return base.copy(floorLabel = "${floorSnap.floor.code} · ${floorSnap.floor.name}")
        }
        val mappedZones = floorSnap.zones.map { z -> mapZone(z, base) }
        val mappedVavs = floorSnap.zones.map { z ->
            TerminalVavUnit(
                id = "VAV-${z.id}",
                name = "${z.name} VAV",
                zoneId = z.id,
                state = if (z.vavDamperPercent > 0) EquipmentRunState.RUNNING else EquipmentRunState.STANDBY,
                damperPercent = z.vavDamperPercent,
                reheatValvePercent = z.reheatValvePercent,
                airflowCfm = (z.vavDamperPercent * 14).coerceAtLeast(180),
                setpointC = z.coolingSetpointC
            )
        }
        val mappedAlarms = if (floorSnap.alarms.isNotEmpty()) mapAlarmsTree(floorSnap.alarms) else base.alarms
        return base.copy(
            floorLabel = "${floorSnap.floor.code} · ${floorSnap.floor.name}",
            zones = mappedZones.ifEmpty { base.zones },
            terminalVavs = mappedVavs.ifEmpty { base.terminalVavs },
            alarms = mappedAlarms
        )
    }
}
