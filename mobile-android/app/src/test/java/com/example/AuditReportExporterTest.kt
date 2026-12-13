package com.example

import com.example.data.mock.MockHospitalBmsRepository
import com.example.domain.model.UserRole
import com.example.local.AuditReportExporter
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class AuditReportExporterTest {

    @Test
    fun `csv export includes written executive audit report and chronological rows`() {
        val repo = MockHospitalBmsRepository(enableSimulationLoop = false)
        val csvBytes = AuditReportExporter.generateWrittenAuditCsv(
            snapshot = repo.snapshot.value,
            activeRole = UserRole.PLANT_ENGINEER,
            auditorEmail = "engineer@hospital.demo"
        )
        val csvText = csvBytes.toString(Charsets.UTF_8)
        assertTrue(csvText.contains("AetherBMS Facility Control & Compliance Audit Report"))
        assertTrue(csvText.contains("Executive Summary"))
        assertTrue(csvText.contains("engineer@hospital.demo"))
        assertTrue(csvText.contains("Chronological Audit Trail"))
    }

    @Test
    fun `xlsx export builds valid two-sheet OpenXML Excel workbook`() {
        val repo = MockHospitalBmsRepository(enableSimulationLoop = false)
        val xlsxBytes = AuditReportExporter.generateWrittenAuditXlsx(
            snapshot = repo.snapshot.value,
            activeRole = UserRole.FACILITY_ADMIN,
            auditorEmail = "admin@hospital.demo"
        )
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                entry = zis.nextEntry
            }
        }
        assertTrue("xl/workbook.xml" in entries)
        assertTrue("xl/worksheets/sheet1.xml" in entries)
        assertTrue("xl/worksheets/sheet2.xml" in entries)
        assertTrue(entries["xl/workbook.xml"]!!.contains("Audit Report"))
        assertTrue(entries["xl/workbook.xml"]!!.contains("Audit Trail"))
        assertTrue(entries["xl/worksheets/sheet1.xml"]!!.contains("admin@hospital.demo"))
        assertTrue(entries["xl/worksheets/sheet2.xml"]!!.contains("CH-01"))
    }
}
