import React, { useMemo, useState } from "react";
import {
  AlertTriangle,
  CheckCircle2,
  Download,
  Lock,
  ShieldAlert,
  Sliders,
  Unlock,
  X,
} from "lucide-react";
import type { ConnectionHealth } from "../hooks/useBmsTwin";
import type {
  AlarmDto,
  AuditLogDto,
  BuildingSnapshotDto,
  DemoUserOption,
  PointDetailDto,
} from "../types/bms";
import type { SchematicSelection } from "./PlantSchematicCard";

interface ControlInspectorDrawerProps {
  target: SchematicSelection | null;
  onSelectTarget: (target: SchematicSelection) => void;
  onClose: () => void;
  snapshot: BuildingSnapshotDto;
  points: PointDetailDto[];
  auditLogs: AuditLogDto[];
  user: DemoUserOption;
  connectionHealth: ConnectionHealth;
  onIssueOverride: (
    pointId: string,
    assetId: string,
    targetValue: number,
    autoRelinquishMinutes: number
  ) => Promise<unknown>;
  onIssueRelinquish: (pointId: string, assetId: string) => Promise<unknown>;
  onAckAlarm: (alarmId: string) => Promise<unknown>;
  onExportAuditReport: (format: "csv" | "xlsx") => Promise<unknown>;
}

const EXPIRY_OPTIONS = [
  { label: "30 mins", minutes: 30 },
  { label: "1 hour", minutes: 60 },
  { label: "2 hours", minutes: 120 },
  { label: "4 hours (Max)", minutes: 240 },
];

export const ControlInspectorDrawer: React.FC<ControlInspectorDrawerProps> = ({
  target,
  onSelectTarget,
  onClose,
  snapshot,
  points,
  auditLogs,
  user,
  connectionHealth,
  onIssueOverride,
  onIssueRelinquish,
  onAckAlarm,
  onExportAuditReport,
}) => {
  const [selectedPointId, setSelectedPointId] = useState<string>("");
  const [targetValueStr, setTargetValueStr] = useState<string>("");
  const [expiryMinutes, setExpiryMinutes] = useState<number>(60);
  const [pinInput, setPinInput] = useState<string>("");
  const [busy, setBusy] = useState<boolean>(false);
  const [feedback, setFeedback] = useState<{ kind: "ok" | "err"; text: string } | null>(null);

  const equipPoints = useMemo(() => {
    if (!target) return [];
    const equipId = target.type === "equipment" ? target.equipId : target.zoneId;
    const altEquipId =
      target.type === "zone"
        ? {
            NORTH_ICU: "VAV-01",
            WEST_OPD: "VAV-02",
            CORE_OT: "VAV-03",
            EAST_BMT: "VAV-04",
            SOUTH_NICU: "VAV-05",
          }[target.zoneId]
        : undefined;
    return points.filter((p) => p.equip_id === equipId || (altEquipId && p.equip_id === altEquipId));
  }, [target, points]);

  const activePoint = useMemo(() => {
    const writable = equipPoints.filter((p) => p.is_writable);
    const chosen = equipPoints.find((p) => p.id === selectedPointId);
    return chosen ?? writable[0] ?? equipPoints[0] ?? null;
  }, [equipPoints, selectedPointId]);

  if (!target) return null;

  const targetTitle =
    target.type === "equipment"
      ? `${target.equipId} Control & Priority Array`
      : `${snapshot.zones.find((z) => z.id === target.zoneId)?.name ?? target.zoneId} Inspection`;

  const canControl = user.canControl && connectionHealth === "LIVE";
  const effectiveValueStr = targetValueStr || (activePoint ? String(activePoint.cur_val) : "");

  const handleOverride = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activePoint) return;
    setFeedback(null);
    if (!canControl) {
      setFeedback({
        kind: "err",
        text:
          connectionHealth !== "LIVE"
            ? "Actuation blocked while telemetry is STALE or OFFLINE."
            : "Mechanic role is strictly read-only for Priority 8 actuation.",
      });
      return;
    }
    if (pinInput.trim() !== "1234") {
      setFeedback({ kind: "err", text: "Operator PIN required (demo PIN: 1234)." });
      return;
    }
    const parsedVal = Number(effectiveValueStr);
    if (Number.isNaN(parsedVal)) {
      setFeedback({ kind: "err", text: "Enter a valid numeric setpoint." });
      return;
    }
    setBusy(true);
    try {
      await onIssueOverride(activePoint.id, activePoint.equip_id, parsedVal, expiryMinutes);
      setPinInput("");
      setFeedback({
        kind: "ok",
        text: `Priority 8 override sent to BOPTEST & Android (${activePoint.id} -> ${parsedVal} ${activePoint.unit}).`,
      });
    } catch (err: unknown) {
      setFeedback({
        kind: "err",
        text: err instanceof Error ? err.message : "Override failed",
      });
    } finally {
      setBusy(false);
    }
  };

  const handleRelinquish = async () => {
    if (!activePoint) return;
    setFeedback(null);
    if (!canControl) {
      setFeedback({
        kind: "err",
        text: "Relinquish blocked while offline or under Mechanic read-only role.",
      });
      return;
    }
    setBusy(true);
    try {
      await onIssueRelinquish(activePoint.id, activePoint.equip_id);
      setTargetValueStr("");
      setFeedback({
        kind: "ok",
        text: `Priority 8 relinquished (NULL written) on ${activePoint.id}.`,
      });
    } catch (err: unknown) {
      setFeedback({
        kind: "err",
        text: err instanceof Error ? err.message : "Relinquish failed",
      });
    } finally {
      setBusy(false);
    }
  };

  const activeAlarms: AlarmDto[] = snapshot.alarms.filter((a) => !a.is_acknowledged);

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-slate-900/30 backdrop-blur-[1px]">
      <aside className="flex h-full w-full max-w-[460px] flex-col bg-white shadow-2xl">
        <div className="flex items-center justify-between border-b border-slate-200 px-5 py-4">
          <div className="flex items-center gap-2.5">
            <Sliders className="h-4 w-4 text-[#5B616E]" strokeWidth={1.75} />
            <h3 className="text-base font-semibold text-[#111316]">{targetTitle}</h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-900"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="flex-1 space-y-5 overflow-y-auto p-5">
          {/* Safety & Connection Banner */}
          {!user.canControl && (
            <div className="flex items-start gap-2 rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900">
              <Lock className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
              <span>
                <strong>Mechanic Role (Read-Only):</strong> Priority 8 actuation requires Engineer,
                Facility Admin, or Super Admin authorization.
              </span>
            </div>
          )}
          {connectionHealth !== "LIVE" && (
            <div className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-900">
              <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
              <span>
                <strong>Actuation Locked ({connectionHealth}):</strong> Equipment commands are disabled
                whenever telemetry or BOPTEST adapter is offline/stale.
              </span>
            </div>
          )}

          {/* Point Selector */}
          {equipPoints.length > 0 && (
            <div>
              <label className="mb-1.5 block text-xs font-medium text-[#5B616E]">
                Asset telemetry and control points
              </label>
              <div className="grid grid-cols-1 gap-1.5">
                {equipPoints.map((pt) => (
                  <button
                    key={pt.id}
                    type="button"
                    onClick={() => {
                      setSelectedPointId(pt.id);
                      setTargetValueStr(String(pt.cur_val));
                      setFeedback(null);
                    }}
                    className={`flex items-center justify-between rounded-lg border px-3 py-2 text-left text-xs transition-colors ${
                      activePoint?.id === pt.id
                        ? "border-[#2563EB] bg-[#EFF6FF]"
                        : "border-[#E2E4E9] hover:bg-[#F4F5F6]"
                    }`}
                  >
                    <div>
                      <div className="font-medium text-[#111316]">{pt.label}</div>
                      <div className="font-mono text-[11px] text-[#6E7684]">{pt.id}</div>
                    </div>
                    <div className="text-right font-mono tabular-nums">
                      <div className="font-semibold text-[#111316]">
                        {pt.cur_val.toFixed(1)} {pt.unit}
                      </div>
                      <div
                        className={`text-[10.5px] font-medium ${
                          pt.active_priority === 8
                            ? "text-[#2563EB]"
                            : pt.active_priority <= 6
                              ? "text-[#DC2626]"
                              : "text-[#6E7684]"
                        }`}
                      >
                        P{pt.active_priority} {pt.is_writable ? "· Writable" : "· Read-only"}
                      </div>
                    </div>
                  </button>
                ))}
              </div>
            </div>
          )}

          {/* Priority 8 Bounded Override Form */}
          {activePoint && !activePoint.is_writable && target.type === "zone" && (
            <div className="flex items-center justify-between gap-3 rounded-xl border border-[#E2E4E9] bg-[#F4F5F6] p-3.5 text-xs text-[#374151]">
              <span>
                Terminal zone sensors are read-only telemetry. Issue cooling supply overrides on the
                parent <strong className="font-semibold text-[#111316]">AHU-01</strong> or <strong className="font-semibold text-[#111316]">CH-01</strong>.
              </span>
              <button
                type="button"
                onClick={() => {
                  setSelectedPointId("AHU01_SAT_SP");
                  onSelectTarget({ type: "equipment", equipId: "AHU-01" });
                }}
                className="shrink-0 rounded-lg bg-[#2563EB] px-3 py-1.5 font-medium text-white hover:bg-[#1D4ED8]"
              >
                Control AHU-01
              </button>
            </div>
          )}

          {activePoint && activePoint.is_writable && (
            <form
              onSubmit={handleOverride}
              className="space-y-3 rounded-xl border border-[#E2E4E9] bg-[#F8F9FA] p-4"
            >
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold text-[#111316]">
                  Priority 8 manual override
                </span>
                <span className="rounded bg-[#EFF6FF] px-2 py-0.5 text-[10.5px] font-medium text-[#2563EB]">
                  Synced to BOPTEST and Android
                </span>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="mb-1 block text-[11px] font-semibold text-slate-600">
                    Target ({activePoint.min_val}–{activePoint.max_val} {activePoint.unit})
                  </label>
                  <input
                    type="number"
                    step={activePoint.step_val}
                    min={activePoint.min_val}
                    max={activePoint.max_val}
                    value={effectiveValueStr}
                    onChange={(e) => setTargetValueStr(e.target.value)}
                    disabled={!canControl || busy}
                    className="w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-mono text-sm font-semibold text-slate-900"
                  />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] font-semibold text-slate-600">
                    Mandatory Expiry
                  </label>
                  <select
                    value={expiryMinutes}
                    onChange={(e) => setExpiryMinutes(Number(e.target.value))}
                    disabled={!canControl || busy}
                    className="w-full rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-sm font-medium text-slate-800"
                  >
                    {EXPIRY_OPTIONS.map((opt) => (
                      <option key={opt.minutes} value={opt.minutes}>
                        {opt.label}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              <div className="flex items-end gap-2">
                <div className="flex-1">
                  <label className="mb-1 block text-[11px] font-semibold text-slate-600">
                    Operator PIN (Demo: 1234)
                  </label>
                  <input
                    type="password"
                    inputMode="numeric"
                    maxLength={6}
                    placeholder="••••"
                    value={pinInput}
                    onChange={(e) => setPinInput(e.target.value)}
                    disabled={!canControl || busy}
                    className="w-full rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-mono text-sm"
                  />
                </div>
                <button
                  type="submit"
                  disabled={!canControl || busy}
                  className="rounded-lg bg-[#2563EB] px-4 py-2 text-xs font-medium text-white hover:bg-[#1D4ED8] disabled:cursor-not-allowed disabled:bg-slate-300"
                >
                  Apply P8 Override
                </button>
                {activePoint.active_priority === 8 && (
                  <button
                    type="button"
                    onClick={handleRelinquish}
                    disabled={!canControl || busy}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-bold text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                  >
                    <Unlock className="h-3.5 w-3.5" />
                    Relinquish
                  </button>
                )}
              </div>

              {feedback && (
                <div
                  className={`rounded-lg px-3 py-2 text-xs font-medium ${
                    feedback.kind === "ok"
                      ? "bg-emerald-50 text-emerald-800"
                      : "bg-red-50 text-red-700"
                  }`}
                >
                  {feedback.text}
                </div>
              )}
            </form>
          )}

          {/* BACnet 16-Level Priority Array Viewer (P1-P6 Locked Read-Only) */}
          {activePoint && (
            <div>
              <h4 className="mb-2 text-xs font-medium text-[#5B616E]">
                BACnet 16-level priority array ({activePoint.id})
              </h4>
              <div className="overflow-hidden rounded-xl border border-[#E2E4E9]">
                <div className="max-h-52 divide-y divide-[#F0F1F4] overflow-y-auto text-xs">
                  {activePoint.priority_array.map((slot) => {
                    const isActive = slot.level === activePoint.active_priority;
                    return (
                      <div
                        key={slot.level}
                        className={`flex items-center justify-between px-3 py-1.5 ${
                          slot.is_locked_safety
                            ? "bg-[#F4F5F6] text-[#6E7684]"
                            : isActive
                              ? "bg-[#EFF6FF] font-semibold text-[#1E40AF]"
                              : "bg-white text-[#374151]"
                        }`}
                      >
                        <div className="flex items-center gap-2">
                          <span className="w-6 font-mono font-semibold">P{slot.level}</span>
                          <span>{slot.name}</span>
                          {slot.is_locked_safety && (
                            <span className="inline-flex items-center gap-0.5 rounded bg-[#EAECEF] px-1.5 py-0.5 text-[10px] font-medium text-[#5B616E]">
                              <Lock className="h-2.5 w-2.5" /> Read-only
                            </span>
                          )}
                        </div>
                        <span className="font-mono tabular-nums">
                          {slot.value !== null ? `${slot.value.toFixed(1)} ${activePoint.unit}` : "NULL"}
                        </span>
                      </div>
                    );
                  })}
                </div>
              </div>
            </div>
          )}

          {/* Active Facility Alarms + Recent Synchronized Audit Log */}
          <div>
            <h4 className="mb-2 text-xs font-medium text-[#5B616E]">
              Active FDD alarms ({activeAlarms.length})
            </h4>
            {activeAlarms.length === 0 ? (
              <div className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50/70 px-3 py-2 text-xs text-emerald-800">
                <CheckCircle2 className="h-4 w-4 text-emerald-600" />
                All plant & clinical zone envelopes normal.
              </div>
            ) : (
              <div className="space-y-2">
                {activeAlarms.slice(0, 4).map((alarm) => (
                  <div
                    key={alarm.id}
                    className="flex items-center justify-between gap-2 rounded-xl border border-red-200 bg-red-50/60 px-3 py-2 text-xs"
                  >
                    <div>
                      <div className="flex items-center gap-1.5 font-bold text-red-900">
                        <AlertTriangle className="h-3.5 w-3.5 text-red-600" />
                        [{alarm.priority}] {alarm.title}
                      </div>
                      <div className="text-[11px] text-red-700">
                        {alarm.asset_id} · {alarm.measured_value} (Limit {alarm.limit_value})
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => onAckAlarm(alarm.id)}
                      className="rounded-lg border border-red-300 bg-white px-2.5 py-1 text-[11px] font-bold text-red-700 hover:bg-red-100"
                    >
                      Ack
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div>
            <div className="mb-2 flex items-center justify-between gap-2">
              <h4 className="text-xs font-medium text-[#5B616E]">
                Recent audit log
              </h4>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => void onExportAuditReport("csv")}
                  className="inline-flex items-center gap-1 rounded border border-[#E2E4E9] bg-[#F4F5F6] px-2 py-1 text-[11px] font-medium text-[#111316] hover:bg-[#EAECEF]"
                >
                  <Download className="h-3 w-3 text-[#5B616E]" strokeWidth={1.75} />
                  CSV
                </button>
                <button
                  type="button"
                  onClick={() => void onExportAuditReport("xlsx")}
                  className="inline-flex items-center gap-1 rounded border border-[#E2E4E9] bg-[#EFF6FF] px-2 py-1 text-[11px] font-medium text-[#2563EB] hover:bg-[#DBEAFE]"
                >
                  <Download className="h-3 w-3" strokeWidth={1.75} />
                  Excel
                </button>
              </div>
            </div>
            <div className="max-h-40 space-y-1.5 overflow-y-auto text-[11px]">
              {auditLogs.slice(0, 8).map((log) => (
                <div key={log.id} className="rounded-lg border border-slate-100 bg-slate-50 px-2.5 py-1.5">
                  <div className="flex justify-between font-semibold text-slate-800">
                    <span>
                      {log.action} · {log.point_id ?? log.asset_id}
                    </span>
                    <span className="text-slate-400">{log.actor_role}</span>
                  </div>
                  <div className="text-slate-600">{log.reason}</div>
                </div>
              ))}
            </div>
          </div>
        </div>
      </aside>
    </div>
  );
};
