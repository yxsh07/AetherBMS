import React from "react";
import { Cpu, Droplets, Gauge, Thermometer, Wind } from "lucide-react";
import type { FloorSnapshotDto } from "../types/bms";

interface MultiFloorCadCanvasProps {
  floorSnapshot: FloorSnapshotDto;
  selectedEquipOrZoneId: string | null;
  onSelectZone: (zoneId: string) => void;
  onSelectEquip: (equipId: string) => void;
}

/**
 * Interactive multi-floor blueprint & subsystem card layout for PLANT, B2, B1, GF, and 2F..11F.
 */
export const MultiFloorCadCanvas: React.FC<MultiFloorCadCanvasProps> = ({
  floorSnapshot,
  selectedEquipOrZoneId,
  onSelectZone,
  onSelectEquip,
}) => {
  const { floor, zones, equipment } = floorSnapshot;
  const isPlant = floor.code === "PLANT";

  const otUnits = equipment.filter((e) => e.brick_class === "brick:Operating_Room_AHU");
  const waterTanks = equipment.filter((e) => e.brick_class === "brick:Water_Tank");
  const chillersAndTowers = equipment.filter((e) =>
    ["brick:Chiller", "brick:Chilled_Water_Pump", "brick:Condenser_Water_Pump", "brick:Cooling_Tower"].includes(
      e.brick_class
    )
  );
  const floorAhus = equipment.filter((e) => e.brick_class === "brick:Air_Handling_Unit");
  const meter = equipment.find((e) => e.brick_class === "brick:Electrical_Meter");

  return (
    <div className="flex h-full flex-col gap-3 overflow-y-auto p-3.5 bg-[#F8FAFF]">
      {/* Architectural Floor Banner */}
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-blue-200/80 bg-white/95 px-3.5 py-2 shadow-sm">
        <div>
          <div className="text-xs font-bold uppercase tracking-wide text-blue-700">
            {floor.code} · {floor.floor_type.replace("_", " ")}
          </div>
          <div className="text-sm font-bold text-slate-900">{floor.name}</div>
        </div>
        <div className="flex flex-wrap items-center gap-2 font-mono text-xs tabular-nums">
          <span className="rounded-lg bg-slate-100 px-2.5 py-1 font-semibold text-slate-800">
            Load {floor.power_kw.toFixed(1)} kW
          </span>
          <span className="rounded-lg bg-slate-100 px-2.5 py-1 font-semibold text-slate-800">
            {floor.ikw_per_tr.toFixed(2)} kW/TR
          </span>
          {meter?.key_metrics[`${floor.code}.co2_ppm`] !== undefined && (
            <span className="rounded-lg bg-emerald-50 px-2.5 py-1 font-semibold text-emerald-700">
              IAQ {meter.key_metrics[`${floor.code}.co2_ppm`].toFixed(0)} ppm CO₂
            </span>
          )}
        </div>
      </div>

      {/* Zones CAD Grid */}
      {zones.length > 0 && (
        <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
          {zones.map((z) => {
            const isSel = selectedEquipOrZoneId === z.id;
            const highTemp = z.temp_c > 25.5 || z.temp_c < 17.5;
            return (
              <button
                key={z.id}
                type="button"
                onClick={() => onSelectZone(z.id)}
                className={`relative flex flex-col justify-between rounded-xl border-2 p-3 text-left transition-all ${
                  isSel
                    ? "border-blue-600 bg-blue-50/90 shadow-sm"
                    : highTemp
                      ? "border-red-300 bg-red-50/60 hover:bg-red-50"
                      : "border-[#486790]/40 bg-[#E8F1FD]/70 hover:bg-[#DCE9FC]"
                }`}
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="text-xs font-bold text-slate-900">{z.name}</div>
                    <div className="font-mono text-[10.5px] text-slate-500">
                      {z.id} · Core `{z.boptest_zone_id}` · SP {z.cooling_setpoint_c.toFixed(1)}°C
                    </div>
                  </div>
                  <span className="inline-flex items-center gap-1 rounded-full bg-white px-2 py-0.5 font-mono text-[11px] font-bold text-slate-800 shadow-sm">
                    <Gauge className="h-3 w-3 text-blue-600" />
                    {z.pressure_pa >= 0 ? `+${z.pressure_pa}` : z.pressure_pa} Pa
                  </span>
                </div>
                <div className="mt-3 flex items-center justify-between font-mono text-xs tabular-nums">
                  <span className="inline-flex items-center gap-1 font-bold text-slate-900">
                    <Thermometer className="h-3.5 w-3.5 text-indigo-600" />
                    {z.temp_c.toFixed(1)}°C · {z.rh_percent}% RH
                  </span>
                  <span className="text-[11px] font-semibold text-slate-600">
                    Damper {z.vav_damper_percent}%
                  </span>
                </div>
              </button>
            );
          })}
        </div>
      )}

      {/* OT Cleanroom Suites + Floor AHUs / Tanks / Central Plant Cards */}
      <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-3">
        {(isPlant ? chillersAndTowers : [...floorAhus, ...otUnits, ...waterTanks]).map((eq) => {
          const isSel = selectedEquipOrZoneId === eq.id;
          const entries = Object.entries(eq.key_metrics).slice(0, 3);
          return (
            <button
              key={eq.id}
              type="button"
              onClick={() => onSelectEquip(eq.id)}
              className={`rounded-xl border p-2.5 text-left transition-all ${
                isSel
                  ? "border-indigo-600 bg-indigo-50/80 ring-1 ring-indigo-500"
                  : "border-slate-200 bg-white hover:border-blue-300"
              }`}
            >
              <div className="flex items-center justify-between gap-1">
                <span className="inline-flex items-center gap-1 text-xs font-bold text-slate-900">
                  {eq.brick_class.includes("Tank") ? (
                    <Droplets className="h-3.5 w-3.5 text-sky-600" />
                  ) : eq.brick_class.includes("Chiller") ? (
                    <Cpu className="h-3.5 w-3.5 text-blue-600" />
                  ) : (
                    <Wind className="h-3.5 w-3.5 text-teal-600" />
                  )}
                  {eq.id}
                </span>
                {eq.has_manual_p8 && (
                  <span className="rounded-full bg-indigo-600 px-1.5 py-0.5 text-[9.5px] font-bold text-white">
                    P8
                  </span>
                )}
              </div>
              <div className="truncate text-[11px] font-medium text-slate-500">{eq.name}</div>
              <div className="mt-1.5 space-y-0.5 font-mono text-[10.5px] text-slate-700 tabular-nums">
                {entries.map(([k, v]) => (
                  <div key={k} className="flex justify-between">
                    <span className="truncate text-slate-400">{k.split(".").pop()}</span>
                    <span className="font-bold">{v}</span>
                  </div>
                ))}
              </div>
            </button>
          );
        })}
      </div>
    </div>
  );
};
