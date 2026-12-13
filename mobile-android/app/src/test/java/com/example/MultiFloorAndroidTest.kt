package com.example

import com.example.data.mock.MockHospitalBmsRepository
import com.example.data.remote.SnapshotDtoMapper
import com.example.domain.model.RelinquishDuration
import com.example.network.BmsNetworkJson
import com.example.network.FloorSnapshotDto
import com.example.network.FloorSummaryDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiFloorAndroidTest {

    @Test
    fun `floor snapshot and summary DTOs deserialize cleanly and map priority slots`() {
        val floorsJson = """
            [
              {
                "code": "PLANT",
                "name": "Central Chiller & Utility Plant",
                "sort_order": -3,
                "floor_type": "plant",
                "zone_count": 2,
                "equipment_count": 18,
                "active_alarm_count": 0,
                "power_kw": 248.0,
                "ikw_per_tr": 0.96,
                "avg_temp_c": 22.0
              },
              {
                "code": "2F",
                "name": "Floor 2 · Cardiac OT Complex",
                "sort_order": 2,
                "floor_type": "surgical_ot",
                "zone_count": 3,
                "equipment_count": 5,
                "active_alarm_count": 1,
                "power_kw": 76.5,
                "ikw_per_tr": 0.95,
                "avg_temp_c": 20.4
              }
            ]
        """.trimIndent()

        val floors = BmsNetworkJson.instance.decodeFromString<List<FloorSummaryDto>>(floorsJson)
        assertEquals(2, floors.size)
        assertEquals("PLANT", floors[0].code)

        val flSnapJson = """
            {
              "floor": ${floorsJson.substringAfter("},").substringBeforeLast("]")},
              "site_name": "KMSSH Hospital",
              "timestamp_epoch_ms": 1765350000000,
              "device_status": "LIVE",
              "zones": [
                {
                  "id": "2F_CARDIAC_OT1",
                  "boptest_zone_id": "cor",
                  "name": "2F Cardiac OT-01 Suite",
                  "temp_c": 20.1,
                  "rh_percent": 49,
                  "pressure_pa": 22.0,
                  "cooling_setpoint_c": 20.0,
                  "vav_damper_percent": 62,
                  "reheat_valve_percent": 8
                }
              ],
              "equipment": [
                {
                  "id": "OT-02",
                  "floor_code": "2F",
                  "name": "2F Cardiac OT-01 Panel",
                  "brick_class": "brick:Operating_Room_AHU",
                  "subsystem": "clinical_ot",
                  "status": "Running",
                  "has_manual_p8": true,
                  "key_metrics": {"OT02_SETPOINT": 19.5}
                }
              ],
              "points": [
                {
                  "id": "OT02_SETPOINT",
                  "equip_id": "OT-02",
                  "label": "OT-02 Panel Setpoint",
                  "source_tag": "kmssh-nas_27.otsettemp_sp",
                  "unit": "°C",
                  "min_val": 17.0,
                  "max_val": 24.0,
                  "step_val": 0.5,
                  "is_writable": true,
                  "cur_val": 19.5,
                  "cur_status": "LIVE",
                  "active_priority": 8,
                  "relinquish_default": 20.0
                }
              ],
              "alarms": []
            }
        """.trimIndent()

        val floorSnapDto = BmsNetworkJson.instance.decodeFromString<FloorSnapshotDto>(flSnapJson)
        val equip = SnapshotDtoMapper.mapFloorEquipment(floorSnapDto)
        assertEquals(1, equip.size)
        assertTrue(equip[0].hasManualP8)
        assertEquals("OT02_SETPOINT", equip[0].controllablePoints[0].id)
    }

    @Test
    fun `mock repository switches across all 15 hospital levels and blocks offline actuation`() = runTest {
        val mockRepo = MockHospitalBmsRepository(enableSimulationLoop = false)
        assertEquals(15, mockRepo.availableFloors.value.size)

        mockRepo.selectFloor("B2")
        assertEquals("B2", mockRepo.selectedFloorCode.value)
        assertTrue(mockRepo.snapshot.value.floorLabel.startsWith("B2"))

        mockRepo.toggleConnectionMode()
        val offlineWrite = mockRepo.writeManualOverrideP8("AHU-B2", "AHU_B2_SAT_SP", 15.0, RelinquishDuration.entries.first())
        assertTrue(offlineWrite.isFailure)
        assertTrue(mockRepo.offlineQueue.value.isEmpty())
    }
}
