package com.example.local

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.domain.model.AuditLogEntry
import com.example.domain.model.BuildingSnapshot
import com.example.domain.model.UserRole
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates and shares written Compliance Audit Reports in UTF-8 CSV and OpenXML Excel (.xlsx).
 */
object AuditReportExporter {

    private fun utcTimestamp(epochMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(epochMs))
    }

    private fun fileStamp(epochMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(epochMs))
    }

    fun buildNarrativeAndKpis(
        snapshot: BuildingSnapshot,
        activeRole: UserRole,
        auditorEmail: String
    ): Pair<String, List<Triple<String, String, String>>> {
        val entries = snapshot.auditLog
        val overrideCount = entries.count { it.isOverrideAction }
        val blockedCount = entries.count {
            it.summary.contains("rejected", ignoreCase = true) ||
                it.summary.contains("403", ignoreCase = true) ||
                it.summary.contains("blocked", ignoreCase = true)
        }
        val unackAlarms = snapshot.alarms.count { !it.isAcknowledged }
        val generatedUtc = utcTimestamp()

        val safetyLine = if (blockedCount == 0) {
            "All BACnet Priority 1-6 safety interlocks remain strictly protected with zero unauthorized safety overrides."
        } else {
            "$blockedCount blocked/rejected safety interlock attempt(s) were logged under BACnet RBAC enforcement."
        }

        val narrative = "This formal Facility Control & Compliance Audit Report summarizes ${entries.size} " +
            "chronological audit event(s) for ${snapshot.siteName} (${snapshot.floorLabel}) as of $generatedUtc. " +
            "During the recorded window, $overrideCount bounded Priority 8 manual override operation(s) and " +
            "${snapshot.pmLogs.size} signed PM verification(s) were logged alongside ${snapshot.workOrders.size} CMMS work order(s). " +
            "Plant chillers operate at ${String.format(Locale.US, "%.2f", snapshot.chiller.efficiencyKwPerTr)} kW/TR " +
            "(delta-T ${String.format(Locale.US, "%.1f", snapshot.chiller.deltaTC)}°C), with $unackAlarms unacknowledged active alarm(s). " +
            safetyLine

        val kpis = listOf(
            Triple("Facility / Site", snapshot.siteName, snapshot.floorLabel),
            Triple("Report Generated (UTC)", generatedUtc, "Audit snapshot exported via AetherBMS Mobile"),
            Triple("Prepared By", auditorEmail, "Role: ${activeRole.label}"),
            Triple("Total Audit Records", entries.size.toString(), "Chronological immutable entries"),
            Triple("Priority 8 Manual Overrides", overrideCount.toString(), "Time-bounded operator actions"),
            Triple("P1-P6 Safety Interlocks", blockedCount.toString(), safetyLine),
            Triple("Active Alarms (Unack)", "${snapshot.alarms.size} ($unackAlarms unack)", "NABH & ASHRAE 170 monitored"),
            Triple("PM Logs / Work Orders", "${snapshot.pmLogs.size} / ${snapshot.workOrders.size}", "CMMS Field Ops trail")
        )
        return narrative to kpis
    }

    fun generateWrittenAuditCsv(
        snapshot: BuildingSnapshot,
        activeRole: UserRole,
        auditorEmail: String
    ): ByteArray {
        val (narrative, kpis) = buildNarrativeAndKpis(snapshot, activeRole, auditorEmail)
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine(csvRow("AetherBMS Facility Control & Compliance Audit Report"))
        sb.appendLine(csvRow("Executive Summary", narrative))
        sb.appendLine()
        sb.appendLine(csvRow("Summary Metric", "Recorded Value", "Compliance Notes"))
        kpis.forEach { (m, v, n) -> sb.appendLine(csvRow(m, v, n)) }
        sb.appendLine()
        sb.appendLine(csvRow("Chronological Audit Trail"))
        sb.appendLine(csvRow("Timestamp", "Audit ID", "Asset ID", "Operator Role", "Override Flag", "Written Summary / Action"))
        snapshot.auditLog.forEach { entry ->
            sb.appendLine(formatEntryCsvRow(entry))
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun formatEntryCsvRow(entry: AuditLogEntry): String = csvRow(
        entry.timestamp,
        entry.id,
        entry.assetId,
        entry.role.label,
        if (entry.isOverrideAction) "P8 Override" else "Standard Event",
        entry.summary
    )

    private fun csvRow(vararg cells: String): String =
        cells.joinToString(",") { cell ->
            "\"" + cell.replace("\"", "\"\"") + "\""
        }

    fun generateWrittenAuditXlsx(
        snapshot: BuildingSnapshot,
        activeRole: UserRole,
        auditorEmail: String
    ): ByteArray {
        val (narrative, kpis) = buildNarrativeAndKpis(snapshot, activeRole, auditorEmail)

        val reportRows = buildList {
            add(listOf("AetherBMS Facility Control & Compliance Audit Report", "", "") to 1)
            add(listOf("Generated Timestamp (UTC)", utcTimestamp(), "") to 0)
            add(listOf("Audited Facility", snapshot.siteName, snapshot.floorLabel) to 0)
            add(listOf("Prepared By", auditorEmail, activeRole.label) to 0)
            add(listOf("", "", "") to 0)
            add(listOf("Written Executive Audit Statement", "", "") to 1)
            add(listOf(narrative, "", "") to 2)
            add(listOf("", "", "") to 0)
            add(listOf("Compliance Metric", "Observed Value", "Governance Notes") to 1)
            kpis.forEach { (m, v, n) -> add(listOf(m, v, n) to 0) }
        }

        val trailRows = buildList {
            add(listOf("Timestamp", "Audit ID", "Asset ID", "Operator Role", "Classification", "Written Summary / Action") to 1)
            snapshot.auditLog.forEach { e ->
                add(
                    listOf(
                        e.timestamp,
                        e.id,
                        e.assetId,
                        e.role.label,
                        if (e.isOverrideAction) "P8 Override" else "Standard Event",
                        e.summary
                    ) to 0
                )
            }
        }

        val sheet1Xml = buildSheetXml(reportRows, listOf(30, 34, 54))
        val sheet2Xml = buildSheetXml(trailRows, listOf(18, 16, 16, 18, 18, 56))

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            fun addEntry(name: String, xml: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addEntry("[Content_Types].xml", CONTENT_TYPES_XML)
            addEntry("_rels/.rels", ROOT_RELS_XML)
            addEntry("xl/workbook.xml", WORKBOOK_XML)
            addEntry("xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            addEntry("xl/styles.xml", STYLES_XML)
            addEntry("xl/worksheets/sheet1.xml", sheet1Xml)
            addEntry("xl/worksheets/sheet2.xml", sheet2Xml)
        }
        return out.toByteArray()
    }

    fun writeAndShareAuditFile(
        context: Context,
        format: String,
        bytes: ByteArray
    ): File {
        val dir = File(context.cacheDir, "audit_reports").apply { mkdirs() }
        val ext = if (format.equals("xlsx", ignoreCase = true)) "xlsx" else "csv"
        val file = File(dir, "aetherbms_audit_report_${fileStamp()}.$ext")
        file.writeBytes(bytes)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = if (ext == "xlsx") {
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        } else {
            "text/csv"
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "AetherBMS Facility Control & Compliance Audit Report")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Export Audit Report ($ext)").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        return file
    }

    private fun xmlEscape(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun colRef(colZero: Int, rowOne: Int): String {
        var n = colZero + 1
        var label = ""
        while (n > 0) {
            val rem = (n - 1) % 26
            label = ('A' + rem) + label
            n = (n - 1) / 26
        }
        return "$label$rowOne"
    }

    private fun buildSheetXml(rows: List<Pair<List<String>, Int>>, widths: List<Int>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        append("<cols>")
        widths.forEachIndexed { idx, w ->
            append("<col min=\"${idx + 1}\" max=\"${idx + 1}\" width=\"$w\" customWidth=\"1\"/>")
        }
        append("</cols><sheetData>")
        rows.forEachIndexed { rIdx, (cells, styleId) ->
            val r = rIdx + 1
            append("<row r=\"$r\">")
            cells.forEachIndexed { cIdx, text ->
                val ref = colRef(cIdx, r)
                append("<c r=\"$ref\" s=\"$styleId\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${xmlEscape(text)}</t></is></c>")
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private const val STYLES_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<fonts count=\"3\">" +
            "<font><sz val=\"11\"/><name val=\"Calibri\"/><color rgb=\"FF111316\"/></font>" +
            "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/><color rgb=\"FF111316\"/></font>" +
            "<font><sz val=\"11\"/><name val=\"Calibri\"/><color rgb=\"FF374151\"/></font>" +
            "</fonts>" +
            "<fills count=\"3\">" +
            "<fill><patternFill patternType=\"none\"/></fill>" +
            "<fill><patternFill patternType=\"gray125\"/></fill>" +
            "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFF4F5F6\"/></patternFill></fill>" +
            "</fills>" +
            "<borders count=\"2\">" +
            "<border><left/><right/><top/><bottom/><diagonal/></border>" +
            "<border><bottom style=\"thin\"><color rgb=\"FFE2E4E9\"/></bottom></border>" +
            "</borders>" +
            "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
            "<cellXfs count=\"3\">" +
            "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
            "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>" +
            "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyAlignment=\"1\"><alignment wrapText=\"1\" vertical=\"top\"/></xf>" +
            "</cellXfs></styleSheet>"

    private const val CONTENT_TYPES_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
            "</Types>"

    private const val ROOT_RELS_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
            "</Relationships>"

    private const val WORKBOOK_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
            "<sheets>" +
            "<sheet name=\"Audit Report\" sheetId=\"1\" r:id=\"rId1\"/>" +
            "<sheet name=\"Audit Trail\" sheetId=\"2\" r:id=\"rId2\"/>" +
            "</sheets></workbook>"

    private const val WORKBOOK_RELS_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
            "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet2.xml\"/>" +
            "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
            "</Relationships>"
}
