import type {
  AuditLogDto,
  BuildingSnapshotDto,
  CommandAckResponseDto,
  DemoUserOption,
  EquipmentSummaryDto,
  FloorSnapshotDto,
  FloorSummaryDto,
  PointDetailDto,
  PointTrendsResponseDto,
  TokenResponse,
} from "../types/bms";

export const DEMO_USERS: DemoUserOption[] = [
  { label: "Lead Engineer", role: "engineer", email: "engineer@hospital.demo", canControl: true },
  { label: "Facility Admin", role: "facility_admin", email: "admin@hospital.demo", canControl: true },
  { label: "Super Admin", role: "super_admin", email: "superadmin@hospital.demo", canControl: true },
  { label: "Field Mechanic (Read-Only)", role: "mechanic", email: "mechanic@hospital.demo", canControl: false },
];

export const ZONE_ENVELOPE_LIMITS: Record<
  string,
  { minTemp: number; maxTemp: number; minRh: number; maxRh: number; vavCode: string; shortName: string }
> = {
  NORTH_ICU: { minTemp: 20, maxTemp: 24, minRh: 30, maxRh: 60, vavCode: "VAV-01", shortName: "ICU" },
  WEST_OPD: { minTemp: 21, maxTemp: 25, minRh: 30, maxRh: 60, vavCode: "VAV-02", shortName: "WEST · OPD / Ward" },
  CORE_OT: { minTemp: 18, maxTemp: 22, minRh: 30, maxRh: 60, vavCode: "VAV-03", shortName: "OT" },
  EAST_BMT: { minTemp: 20, maxTemp: 24, minRh: 30, maxRh: 60, vavCode: "VAV-04", shortName: "EAST · BMT Isolation" },
  SOUTH_NICU: { minTemp: 22, maxTemp: 26, minRh: 30, maxRh: 60, vavCode: "VAV-05", shortName: "NICU" },
  PLANT_CHILLER_HALL: { minTemp: 18, maxTemp: 30, minRh: 25, maxRh: 75, vavCode: "CH-01", shortName: "Chiller & Pump Hall" },
  PLANT_TOWER_DECK: { minTemp: 18, maxTemp: 32, minRh: 25, maxRh: 80, vavCode: "CT-01", shortName: "Cooling Tower Deck" },
  B2_TANK_VAULT: { minTemp: 20, maxTemp: 28, minRh: 30, maxRh: 75, vavCode: "TANK-01", shortName: "B2 Tank Vault" },
  B2_LT_PANEL: { minTemp: 18, maxTemp: 26, minRh: 30, maxRh: 65, vavCode: "AHU-B2", shortName: "B2 LT Switchgear" },
  B1_CSSD_STERILE: { minTemp: 18, maxTemp: 23, minRh: 30, maxRh: 60, vavCode: "AHU-B1", shortName: "CSSD Sterile" },
  B1_RADIOLOGY_MRI: { minTemp: 19, maxTemp: 22, minRh: 40, maxRh: 60, vavCode: "AHU-B1", shortName: "MRI & CT Bay" },
  GF_EMERGENCY_ER: { minTemp: 20, maxTemp: 24, minRh: 30, maxRh: 60, vavCode: "AHU-GF", shortName: "Emergency & Trauma" },
  GF_PHARMACY_OPD: { minTemp: 21, maxTemp: 25, minRh: 30, maxRh: 60, vavCode: "AHU-GF", shortName: "OPD & Pharmacy" },
  "2F_CARDIAC_OT1": { minTemp: 18, maxTemp: 22, minRh: 30, maxRh: 60, vavCode: "OT-02", shortName: "Cardiac OT-01" },
  "2F_CARDIAC_OT2": { minTemp: 18, maxTemp: 22, minRh: 30, maxRh: 60, vavCode: "OT-03", shortName: "Cardiac OT-02" },
  "2F_CATH_LAB": { minTemp: 19, maxTemp: 23, minRh: 30, maxRh: 60, vavCode: "OT-07", shortName: "Hybrid Cath Lab" },
  "3F_NEURO_OT3": { minTemp: 18, maxTemp: 22, minRh: 30, maxRh: 60, vavCode: "OT-04", shortName: "Neuro OT-03" },
  "3F_ORTHO_OT4": { minTemp: 18, maxTemp: 22, minRh: 30, maxRh: 60, vavCode: "OT-05", shortName: "Ortho OT-04" },
  "3F_PACU_RECOVERY": { minTemp: 21, maxTemp: 24, minRh: 30, maxRh: 60, vavCode: "AHU-3F", shortName: "PACU Recovery" },
  "4F_BMT_ISO_1": { minTemp: 20, maxTemp: 24, minRh: 30, maxRh: 60, vavCode: "OT-09", shortName: "BMT Isolation" },
  "4F_ONCO_WARD": { minTemp: 21, maxTemp: 25, minRh: 30, maxRh: 60, vavCode: "AHU-4F", shortName: "Oncology Ward" },
};

export function isZoneOutOfEnvelope(zoneId: string, tempC: number, rhPercent: number): boolean {
  const limits = ZONE_ENVELOPE_LIMITS[zoneId] ?? {
    minTemp: 21,
    maxTemp: 25,
    minRh: 30,
    maxRh: 60,
  };
  return (
    tempC < limits.minTemp ||
    tempC > limits.maxTemp ||
    rhPercent < limits.minRh ||
    rhPercent > limits.maxRh
  );
}

export class BmsApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export function normalizeBaseUrl(rawUrl: string): string {
  return rawUrl.trim().replace(/\/+$/, "");
}

export function buildWsUrl(baseHttpUrl: string, token: string): string {
  const clean = normalizeBaseUrl(baseHttpUrl);
  const encodedToken = encodeURIComponent(token);
  if (!clean) {
    const proto = window.location.protocol === "https:" ? "wss:" : "ws:";
    return `${proto}//${window.location.host}/ws/telemetry?token=${encodedToken}`;
  }
  const wsBase = clean.replace(/^http:/i, "ws:").replace(/^https:/i, "wss:");
  return `${wsBase}/ws/telemetry?token=${encodedToken}`;
}

async function requestJson<T>(baseUrl: string, path: string, init?: RequestInit): Promise<T> {
  const prefix = normalizeBaseUrl(baseUrl);
  const url = `${prefix}${path}`;
  const res = await fetch(url, init);
  if (!res.ok) {
    let detail = `HTTP ${res.status}`;
    try {
      const body = (await res.json()) as { detail?: string; message?: string };
      detail = body.detail || body.message || detail;
    } catch {
      // ignore non-json body
    }
    throw new BmsApiError(res.status, detail);
  }
  return (await res.json()) as T;
}

export async function loginDemoUser(
  baseUrl: string,
  email: string,
  password = "demo-pass"
): Promise<TokenResponse> {
  return requestJson<TokenResponse>(baseUrl, "/api/v1/auth/login", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email, password }),
  });
}

export async function fetchSnapshot(baseUrl: string, token: string): Promise<BuildingSnapshotDto> {
  return requestJson<BuildingSnapshotDto>(baseUrl, "/api/v1/building/snapshot", {
    headers: { Authorization: `Bearer ${token}` },
  });
}

export async function fetchPoints(
  baseUrl: string,
  token: string,
  floorCode?: string
): Promise<PointDetailDto[]> {
  const qs = floorCode ? `?floor_code=${encodeURIComponent(floorCode)}` : "";
  return requestJson<PointDetailDto[]>(baseUrl, `/api/v1/points${qs}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
}

export async function fetchFloors(baseUrl: string, token: string): Promise<FloorSummaryDto[]> {
  return requestJson<FloorSummaryDto[]>(baseUrl, "/api/v1/floors", {
    headers: { Authorization: `Bearer ${token}` },
  });
}

export async function fetchFloorSnapshot(
  baseUrl: string,
  token: string,
  floorCode: string
): Promise<FloorSnapshotDto> {
  return requestJson<FloorSnapshotDto>(
    baseUrl,
    `/api/v1/floors/${encodeURIComponent(floorCode)}/snapshot`,
    { headers: { Authorization: `Bearer ${token}` } }
  );
}

export async function fetchEquipment(
  baseUrl: string,
  token: string,
  floorCode?: string
): Promise<EquipmentSummaryDto[]> {
  const qs = floorCode ? `?floor_code=${encodeURIComponent(floorCode)}` : "";
  return requestJson<EquipmentSummaryDto[]>(baseUrl, `/api/v1/equipment${qs}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
}

export async function fetchPointTrends(
  baseUrl: string,
  token: string,
  pointId: string,
  range = "24h"
): Promise<PointTrendsResponseDto> {
  return requestJson<PointTrendsResponseDto>(
    baseUrl,
    `/api/v1/points/${encodeURIComponent(pointId)}/trends?range=${encodeURIComponent(range)}`,
    { headers: { Authorization: `Bearer ${token}` } }
  );
}

export async function fetchAuditLogs(
  baseUrl: string,
  token: string,
  limit = 40
): Promise<AuditLogDto[]> {
  return requestJson<AuditLogDto[]>(baseUrl, `/api/v1/audit-logs?limit=${limit}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
}

export async function downloadAuditReport(
  baseUrl: string,
  token: string,
  format: "csv" | "xlsx"
): Promise<void> {
  const prefix = normalizeBaseUrl(baseUrl);
  const url = `${prefix}/api/v1/audit-logs/export?format=${format}`;
  const res = await fetch(url, {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!res.ok) {
    throw new BmsApiError(res.status, `Audit report export failed (HTTP ${res.status})`);
  }
  const blob = await res.blob();
  const stamp = new Date().toISOString().replace(/[:.]/g, "-").slice(0, 19);
  const disposition = res.headers.get("Content-Disposition") ?? "";
  const match = disposition.match(/filename="?([^"]+)"?/i);
  const filename = match?.[1] ?? `aetherbms_audit_report_${stamp}.${format}`;

  const objectUrl = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = objectUrl;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(objectUrl);
}

export async function sendPriorityOverride(
  baseUrl: string,
  token: string,
  params: {
    pointId: string;
    assetId: string;
    priorityLevel?: number;
    targetValue: number;
    autoRelinquishMinutes: number;
    operatorRole: string;
  }
): Promise<CommandAckResponseDto> {
  return requestJson<CommandAckResponseDto>(
    baseUrl,
    `/api/v1/points/${encodeURIComponent(params.pointId)}/override`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        asset_id: params.assetId,
        priority_level: params.priorityLevel ?? 8,
        target_value: params.targetValue,
        auto_relinquish_minutes: params.autoRelinquishMinutes,
        operator_role: params.operatorRole,
        pin_verified: true,
      }),
    }
  );
}

export async function sendRelinquish(
  baseUrl: string,
  token: string,
  params: {
    pointId: string;
    assetId: string;
    priorityLevel?: number;
    operatorRole: string;
  }
): Promise<CommandAckResponseDto> {
  return requestJson<CommandAckResponseDto>(
    baseUrl,
    `/api/v1/points/${encodeURIComponent(params.pointId)}/relinquish`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        asset_id: params.assetId,
        priority_level: params.priorityLevel ?? 8,
        operator_role: params.operatorRole,
      }),
    }
  );
}

export async function acknowledgeAlarm(
  baseUrl: string,
  token: string,
  alarmId: string,
  operatorRole: string,
  note?: string
): Promise<CommandAckResponseDto> {
  return requestJson<CommandAckResponseDto>(
    baseUrl,
    `/api/v1/alarms/${encodeURIComponent(alarmId)}/ack`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        operator_role: operatorRole,
        acknowledged_at_iso: new Date().toISOString(),
        note: note || "Acknowledged from Web 2D Simulation Twin",
      }),
    }
  );
}
