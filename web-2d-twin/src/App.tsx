import { useState } from "react";
import { Activity, Download, LogOut, RefreshCw, Server, ShieldCheck, Wifi, WifiOff } from "lucide-react";
import { DEMO_USERS } from "./api/bmsClient";
import { ControlInspectorDrawer } from "./components/ControlInspectorDrawer";
import { FloorSwitcherBar } from "./components/FloorSwitcherBar";
import { HospitalFloorCard } from "./components/HospitalFloorCard";
import { LoginGate } from "./components/LoginGate";
import { PlantSchematicCard, type SchematicSelection } from "./components/PlantSchematicCard";
import { TemperatureTrendCard } from "./components/TemperatureTrendCard";
import { ZonesStatusCard } from "./components/ZonesStatusCard";
import { useBmsTwin } from "./hooks/useBmsTwin";

export function App() {
  const twin = useBmsTwin();
  const [selectedTarget, setSelectedTarget] = useState<SchematicSelection | null>(null);
  const [showEndpointEditor, setShowEndpointEditor] = useState<boolean>(false);
  const [endpointDraft, setEndpointDraft] = useState<string>(twin.backendUrl);

  if (!twin.isAuthenticated) {
    return (
      <LoginGate
        backendUrl={twin.backendUrl}
        onUpdateBackendUrl={twin.updateBackendUrl}
        onSignIn={twin.signInWithCredentials}
      />
    );
  }

  const activeZones =
    twin.floorSnapshot && twin.floorSnapshot.floor.code === twin.selectedFloorCode
      ? twin.floorSnapshot.zones
      : twin.snapshot?.zones ?? [];
  const selectedZoneId = selectedTarget?.type === "zone" ? selectedTarget.zoneId : null;
  const selectedEquipId = selectedTarget?.type === "equipment" ? selectedTarget.equipId : null;
  const selectedZone =
    activeZones.find((z) => z.id === selectedZoneId) ?? activeZones[0];

  const handleSelectZone = (zoneId: string) => {
    setSelectedTarget({ type: "zone", zoneId });
    twin.setSelectedTrendPointId(`${zoneId}.temp`);
  };

  return (
    <div className="min-h-screen bg-[#F4F5F6] px-4 py-4 md:px-6">
      <div className="mx-auto max-w-[1440px] space-y-4">
        {/* Header */}
        <header className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-[#E2E4E9] bg-white px-4 py-2.5 shadow-card">
          <div className="flex items-center gap-3">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-[#111316] text-white">
              <Activity className="h-4 w-4" strokeWidth={1.75} />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h1 className="text-sm font-semibold text-[#111316]">
                  AetherBMS · 2D Hospital Simulation Twin
                </h1>
                <span
                  className={`inline-flex items-center gap-1 rounded px-2 py-0.5 text-[11px] font-medium ${
                    twin.connectionHealth === "LIVE"
                      ? "bg-emerald-50 text-[#16A34A]"
                      : twin.connectionHealth === "STALE"
                        ? "bg-amber-50 text-[#D97706]"
                        : "bg-red-50 text-[#DC2626]"
                  }`}
                >
                  {twin.connectionHealth === "LIVE" ? (
                    <Wifi className="h-3 w-3" strokeWidth={1.75} />
                  ) : (
                    <WifiOff className="h-3 w-3" strokeWidth={1.75} />
                  )}
                  {twin.connectionHealth} · BOPTEST
                </span>
              </div>
              <p className="text-xs text-[#5B616E]">
                {twin.snapshot?.site_name ?? "Virtual Multispecialty Hospital — Floor 1"} · Last sync{" "}
                {twin.lastUpdateMs
                  ? new Date(twin.lastUpdateMs).toLocaleTimeString()
                  : "Connecting"}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <label className="flex items-center gap-1.5 rounded-lg border border-[#E2E4E9] bg-[#F4F5F6] px-2.5 py-1 text-xs">
              <ShieldCheck className="h-3.5 w-3.5 text-[#5B616E]" strokeWidth={1.75} />
              <select
                aria-label="Operator Role"
                value={twin.selectedUser.role}
                onChange={(e) => {
                  const found = DEMO_USERS.find((u) => u.role === e.target.value);
                  if (found) twin.setSelectedUser(found);
                }}
                className="bg-transparent font-medium text-[#111316] outline-none"
              >
                {DEMO_USERS.map((u) => (
                  <option key={u.role} value={u.role}>
                    {u.label}
                  </option>
                ))}
              </select>
            </label>

            <button
              type="button"
              onClick={() => {
                setEndpointDraft(twin.backendUrl);
                setShowEndpointEditor((v) => !v);
              }}
              className="inline-flex items-center gap-1.5 rounded-lg border border-[#E2E4E9] bg-[#F4F5F6] px-2.5 py-1.5 text-xs font-medium text-[#374151] hover:bg-[#EAECEF]"
            >
              <Server className="h-3.5 w-3.5 text-[#5B616E]" strokeWidth={1.75} />
              Server
            </button>

            <button
              type="button"
              onClick={() => void twin.exportAuditReport("xlsx")}
              title="Download written Excel audit report"
              className="inline-flex items-center gap-1 rounded-lg border border-[#E2E4E9] bg-[#F4F5F6] px-2.5 py-1.5 text-xs font-medium text-[#374151] hover:bg-[#EAECEF]"
            >
              <Download className="h-3.5 w-3.5 text-[#5B616E]" strokeWidth={1.75} />
              Audit Excel
            </button>

            <button
              type="button"
              onClick={() => void twin.forceRefresh()}
              className="inline-flex items-center gap-1 rounded-lg border border-[#E2E4E9] bg-[#F4F5F6] px-2.5 py-1.5 text-xs font-medium text-[#374151] hover:bg-[#EAECEF]"
            >
              <RefreshCw className="h-3.5 w-3.5 text-[#5B616E]" strokeWidth={1.75} />
              Sync
            </button>

            <button
              type="button"
              onClick={twin.signOut}
              title="Sign out"
              className="inline-flex items-center gap-1 rounded-lg border border-[#E2E4E9] bg-[#F4F5F6] px-2.5 py-1.5 text-xs font-medium text-[#374151] hover:bg-[#EAECEF]"
            >
              <LogOut className="h-3.5 w-3.5 text-[#5B616E]" strokeWidth={1.75} />
              Sign out
            </button>
          </div>
        </header>

        {showEndpointEditor && (
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-[#E2E4E9] bg-white px-4 py-2 text-xs">
            <span className="font-medium text-[#374151]">
              Backend URL (blank = Vite Proxy to http://127.0.0.1:8080):
            </span>
            <div className="flex items-center gap-2">
              <input
                type="text"
                placeholder="http://localhost:8080"
                value={endpointDraft}
                onChange={(e) => setEndpointDraft(e.target.value)}
                className="w-64 rounded-lg border border-[#D1D5DB] bg-white px-2.5 py-1 font-mono text-xs"
              />
              <button
                type="button"
                onClick={() => {
                  twin.updateBackendUrl(endpointDraft);
                  setShowEndpointEditor(false);
                }}
                className="rounded-lg bg-[#2563EB] px-3 py-1 font-medium text-white hover:bg-[#1D4ED8]"
              >
                Save URL
              </button>
            </div>
          </div>
        )}

        {twin.authError && !twin.snapshot && (
          <div className="rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-xs font-medium text-red-800">
            Backend connection error: {twin.authError}. Ensure Docker FastAPI is up on port 8080.
          </div>
        )}

        {twin.snapshot ? (
          <>
            <FloorSwitcherBar
              floors={twin.floors}
              selectedFloorCode={twin.selectedFloorCode}
              onSelectFloor={(code) => {
                setSelectedTarget(null);
                twin.setSelectedFloorCode(code);
              }}
            />

            {/* Top Grid matching uploaded layout: Left Floorplan + Right (Zones Status & Temp Trend) */}
            <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
              <div className="lg:col-span-8">
                <HospitalFloorCard
                  selectedFloorCode={twin.selectedFloorCode}
                  floorSnapshot={twin.floorSnapshot}
                  zones={activeZones}
                  points={twin.points}
                  alarms={twin.snapshot.alarms}
                  selectedZoneId={selectedZoneId}
                  selectedEquipId={selectedEquipId}
                  onSelectZone={handleSelectZone}
                  onSelectEquip={(equipId) => setSelectedTarget({ type: "equipment", equipId })}
                />
              </div>

              <div className="flex flex-col gap-4 lg:col-span-4">
                <ZonesStatusCard
                  zones={activeZones}
                  points={twin.points}
                  selectedZoneId={selectedZoneId}
                  onSelectZone={handleSelectZone}
                />
                <TemperatureTrendCard
                  selectedFloorCode={twin.selectedFloorCode}
                  zones={activeZones}
                  selectedPointId={twin.selectedTrendPointId}
                  onSelectPointId={twin.setSelectedTrendPointId}
                  samples={twin.trendSamples}
                  unit={twin.trendUnit}
                  liveTempFallback={selectedZone?.temp_c}
                />
              </div>
            </div>

            {/* Bottom Full-Width HVAC Mechanical Schematic (Simulation Layer) */}
            <PlantSchematicCard
              selectedFloorCode={twin.selectedFloorCode}
              snapshot={twin.snapshot}
              floorSnapshot={twin.floorSnapshot}
              points={twin.points}
              selectedTarget={selectedTarget}
              onSelectTarget={(next) => {
                setSelectedTarget(next);
                if (next.type === "zone") {
                  twin.setSelectedTrendPointId(`${next.zoneId}.temp`);
                }
              }}
            />

            {/* Slide-Over Inspection, Priority 8 Control & Audit Drawer */}
            <ControlInspectorDrawer
              target={selectedTarget}
              onSelectTarget={(next) => setSelectedTarget(next)}
              onClose={() => setSelectedTarget(null)}
              snapshot={twin.snapshot}
              points={twin.points}
              auditLogs={twin.auditLogs}
              user={twin.selectedUser}
              connectionHealth={twin.connectionHealth}
              onIssueOverride={twin.issueOverride}
              onIssueRelinquish={twin.issueRelinquish}
              onAckAlarm={twin.ackAlarm}
              onExportAuditReport={twin.exportAuditReport}
            />
          </>
        ) : (
          <div className="flex h-64 items-center justify-center rounded-2xl border border-[#E2E4E9] bg-white text-sm font-medium text-[#5B616E] shadow-card">
            Connecting to AetherBMS and BOPTEST telemetry stream
          </div>
        )}
      </div>
    </div>
  );
}

export default App;
