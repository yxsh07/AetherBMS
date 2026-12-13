"""Written Audit Report & Audit Trail exporters (UTF-8 CSV and OpenXML .xlsx Excel)."""

from __future__ import annotations

import csv
import io
import zipfile
from dataclasses import dataclass
from datetime import datetime
from typing import Iterable, Sequence
from xml.sax.saxutils import escape

from app.db.models import AuditLog, ensure_utc, utcnow


@dataclass(frozen=True)
class AuditReportContext:
    """Facility metrics and metadata summarized inside the written Audit Report."""

    site_name: str
    generated_at: datetime
    auditor_name: str
    auditor_email: str
    auditor_role: str
    active_alarm_count: int
    unack_alarm_count: int
    pm_log_count: int
    work_order_count: int
    equipment_count: int


def build_written_narrative(
    ctx: AuditReportContext,
    rows: Sequence[AuditLog],
) -> tuple[str, list[tuple[str, str, str]]]:
    """Generate an executive written compliance report narrative and KPI rows."""
    total = len(rows)
    p8_overrides = sum(1 for r in rows if "OVERRIDE" in r.action.upper() and "REJECT" not in r.action.upper())
    relinquishes = sum(1 for r in rows if "RELINQUISH" in r.action.upper())
    blocked_violations = sum(
        1
        for r in rows
        if (r.priority_level is not None and r.priority_level <= 6)
        or "REJECT" in r.action.upper()
        or "FORBIDDEN" in r.action.upper()
    )
    acks = sum(1 for r in rows if "ACK" in r.action.upper())
    unique_actors = sorted({r.actor_email for r in rows if r.actor_email})
    unique_assets = sorted({r.asset_id for r in rows if r.asset_id})

    safety_posture = (
        "All BACnet Priority 1-6 safety interlocks remain strictly protected; zero unauthorized safety overrides succeeded."
        if blocked_violations == 0
        else (
            f"{blocked_violations} unauthorized or safety-protected write attempt(s) were rejected and "
            "logged under HTTP 403 / BACnet governance policy."
        )
    )
    narrative = (
        f"This formal Facility Control & Compliance Audit Report covers {total} chronological audit events "
        f"recorded for {ctx.site_name} as of {ctx.generated_at.strftime('%Y-%m-%d %H:%M:%S UTC')}. "
        f"During the audited window, {len(unique_actors)} distinct operator account(s) interacted with "
        f"{len(unique_assets)} HVAC asset(s), executing {p8_overrides} bounded Priority 8 manual override(s), "
        f"{relinquishes} relinquishment(s), and {acks} alarm acknowledgment(s). "
        f"Current plant posture shows {ctx.active_alarm_count} active alarm(s) ({ctx.unack_alarm_count} unacknowledged), "
        f"{ctx.work_order_count} CMMS work order(s), and {ctx.pm_log_count} signed preventive maintenance log(s) across "
        f"{ctx.equipment_count} monitored equipment asset(s). {safety_posture}"
    )

    kpis: list[tuple[str, str, str]] = [
        ("Site / Facility", ctx.site_name, "ASHRAE 170 Clinical & Plant Asset Graph"),
        ("Report Generated (UTC)", ctx.generated_at.strftime("%Y-%m-%d %H:%M:%S UTC"), "Immutable database snapshot"),
        ("Exported By", f"{ctx.auditor_name} ({ctx.auditor_email})", f"Role: {ctx.auditor_role}"),
        ("Total Audit Entries", str(total), "Sorted newest first"),
        ("Priority 8 Overrides", str(p8_overrides), "Time-bounded manual operator commands"),
        ("Priority 8 Relinquishments", str(relinquishes), "NULL slot restoration / auto-expiry"),
        ("P1-P6 Safety Interlock Alerts", str(blocked_violations), safety_posture),
        ("Alarm Acknowledgments", str(acks), "ASHRAE / NABH operator response trace"),
        ("Active Alarms (Unacknowledged)", f"{ctx.active_alarm_count} ({ctx.unack_alarm_count} unack)", "Live plant + clinical envelope status"),
        ("CMMS PM Logs / Work Orders", f"{ctx.pm_log_count} PM logs / {ctx.work_order_count} WOs", "Field Ops compliance records"),
    ]
    return narrative, kpis


def _format_audit_row(row: AuditLog) -> list[str]:
    created = (ensure_utc(row.created_at) or utcnow()).strftime("%Y-%m-%d %H:%M:%S UTC")
    expires = ensure_utc(row.expires_at).strftime("%Y-%m-%d %H:%M:%S UTC") if row.expires_at else ""
    return [
        created,
        row.id,
        row.actor_email,
        row.actor_role,
        row.asset_id,
        row.point_id or "",
        row.action,
        f"P{row.priority_level}" if row.priority_level is not None else "",
        f"{row.previous_value:.2f}" if row.previous_value is not None else "",
        f"{row.new_value:.2f}" if row.new_value is not None else "",
        expires,
        row.reason,
    ]


AUDIT_COLUMNS = [
    "Timestamp (UTC)",
    "Audit ID",
    "Actor Email",
    "Role",
    "Asset ID",
    "Point ID",
    "Action",
    "BACnet Priority",
    "Previous Value",
    "New Value",
    "Override Expires (UTC)",
    "Written Justification / Reason",
]


def render_audit_report_csv(ctx: AuditReportContext, rows: Sequence[AuditLog]) -> bytes:
    """Render UTF-8 BOM CSV containing the written Executive Report followed by the Audit Trail table."""
    narrative, kpis = build_written_narrative(ctx, rows)
    buf = io.StringIO()
    writer = csv.writer(buf, lineterminator="\r\n")

    writer.writerow(["AetherBMS Facility Control & Compliance Audit Report"])
    writer.writerow(["Executive Summary", narrative])
    writer.writerow([])
    writer.writerow(["Summary Metric", "Recorded Value", "Compliance Verification Notes"])
    for metric, value, note in kpis:
        writer.writerow([metric, value, note])
    writer.writerow([])
    writer.writerow(["Chronological Immutable Audit Trail"])
    writer.writerow(AUDIT_COLUMNS)
    for row in rows:
        writer.writerow(_format_audit_row(row))

    return ("\ufeff" + buf.getvalue()).encode("utf-8")


def _col_ref(col_idx_zero: int, row_idx_one: int) -> str:
    label = ""
    n = col_idx_zero + 1
    while n > 0:
        n, rem = divmod(n - 1, 26)
        label = chr(65 + rem) + label
    return f"{label}{row_idx_one}"


def _build_sheet_xml(rows: Iterable[tuple[list[str], int]], col_widths: list[int]) -> str:
    cols_xml = "".join(
        f'<col min="{i + 1}" max="{i + 1}" width="{w}" customWidth="1"/>'
        for i, w in enumerate(col_widths)
    )
    row_xml_parts: list[str] = []
    for r_idx, (cells, style_id) in enumerate(rows, start=1):
        cell_xml: list[str] = []
        for c_idx, val in enumerate(cells):
            ref = _col_ref(c_idx, r_idx)
            safe = escape(val)
            cell_xml.append(
                f'<c r="{ref}" s="{style_id}" t="inlineStr"><is><t xml:space="preserve">{safe}</t></is></c>'
            )
        row_xml_parts.append(f'<row r="{r_idx}">{"".join(cell_xml)}</row>')

    return (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">'
        f"<cols>{cols_xml}</cols>"
        f'<sheetData>{"".join(row_xml_parts)}</sheetData>'
        "</worksheet>"
    )


def render_audit_report_xlsx(ctx: AuditReportContext, rows: Sequence[AuditLog]) -> bytes:
    """Render a valid 2-sheet OpenXML .xlsx Excel workbook ('Audit Report' + 'Audit Trail')."""
    narrative, kpis = build_written_narrative(ctx, rows)

    report_sheet_rows: list[tuple[list[str], int]] = [
        (["AetherBMS Facility Control & Compliance Audit Report", "", ""], 1),
        (["Generated Timestamp (UTC)", ctx.generated_at.strftime("%Y-%m-%d %H:%M:%S UTC"), ""], 0),
        (["Audited Facility", ctx.site_name, ""], 0),
        (["Prepared By", f"{ctx.auditor_name} ({ctx.auditor_email}) · {ctx.auditor_role}", ""], 0),
        (["", "", ""], 0),
        (["Written Executive Audit Statement", "", ""], 1),
        ([narrative, "", ""], 2),
        (["", "", ""], 0),
        (["Compliance Metric", "Observed Value", "Governance Notes"], 1),
    ]
    for metric, val, note in kpis:
        report_sheet_rows.append(([metric, val, note], 0))

    trail_sheet_rows: list[tuple[list[str], int]] = [(AUDIT_COLUMNS, 1)]
    for row in rows:
        trail_sheet_rows.append((_format_audit_row(row), 0))

    sheet1_xml = _build_sheet_xml(report_sheet_rows, [32, 34, 60])
    sheet2_xml = _build_sheet_xml(trail_sheet_rows, [22, 18, 24, 16, 14, 18, 22, 14, 14, 14, 22, 48])

    styles_xml = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">'
        '<fonts count="3">'
        '<font><sz val="11"/><name val="Calibri"/><color rgb="FF111316"/></font>'
        '<font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF111316"/></font>'
        '<font><sz val="11"/><name val="Calibri"/><color rgb="FF374151"/></font>'
        '</fonts>'
        '<fills count="3">'
        '<fill><patternFill patternType="none"/></fill>'
        '<fill><patternFill patternType="gray125"/></fill>'
        '<fill><patternFill patternType="solid"><fgColor rgb="FFF4F5F6"/></patternFill></fill>'
        '</fills>'
        '<borders count="2">'
        '<border><left/><right/><top/><bottom/><diagonal/></border>'
        '<border><bottom style="thin"><color rgb="FFE2E4E9"/></bottom></border>'
        '</borders>'
        '<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>'
        '<cellXfs count="3">'
        '<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>'
        '<xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>'
        '<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf>'
        '</cellXfs>'
        '</styleSheet>'
    )

    content_types_xml = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
        '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
        '<Default Extension="xml" ContentType="application/xml"/>'
        '<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>'
        '<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>'
        '<Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>'
        '<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>'
        '</Types>'
    )

    root_rels_xml = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
        '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>'
        '</Relationships>'
    )

    workbook_xml = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" '
        'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">'
        '<sheets>'
        '<sheet name="Audit Report" sheetId="1" r:id="rId1"/>'
        '<sheet name="Audit Trail" sheetId="2" r:id="rId2"/>'
        '</sheets>'
        '</workbook>'
    )

    workbook_rels_xml = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
        '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>'
        '<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>'
        '<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>'
        '</Relationships>'
    )

    out = io.BytesIO()
    with zipfile.ZipFile(out, mode="w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("[Content_Types].xml", content_types_xml)
        zf.writestr("_rels/.rels", root_rels_xml)
        zf.writestr("xl/workbook.xml", workbook_xml)
        zf.writestr("xl/_rels/workbook.xml.rels", workbook_rels_xml)
        zf.writestr("xl/styles.xml", styles_xml)
        zf.writestr("xl/worksheets/sheet1.xml", sheet1_xml)
        zf.writestr("xl/worksheets/sheet2.xml", sheet2_xml)
    return out.getvalue()
