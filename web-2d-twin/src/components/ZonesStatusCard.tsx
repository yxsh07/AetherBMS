import React from "react";
import { SlidersHorizontal } from "lucide-react";
import { ZONE_ENVELOPE_LIMITS, isZoneOutOfEnvelope } from "../api/bmsClient";
import type { ClinicalZoneDto, PointDetailDto } from "../types/bms";

interface ZonesStatusCardProps {
  zones: ClinicalZoneDto[];
  points: PointDetailDto[];
  selectedZoneId: string | null;
  onSelectZone: (zoneId: string) => void;
}

const ZONE_ORDER = ["NORTH_ICU", "CORE_OT", "SOUTH_NICU", "EAST_BMT", "WEST_OPD"];

export const ZonesStatusCard: React.FC<ZonesStatusCardProps> = ({
  zones,
  points,
  selectedZoneId,
  onSelectZone,
}) => {
  const ordered = [...zones].sort((a, b) => {
    const ia = ZONE_ORDER.indexOf(a.id);
    const ib = ZONE_ORDER.indexOf(b.id);
    if (ia !== -1 && ib !== -1) return ia - ib;
    if (ia !== -1) return -1;
    if (ib !== -1) return 1;
    return a.id.localeCompare(b.id);
  });
  const p8Equips = new Set(points.filter((p) => p.active_priority === 8).map((p) => p.equip_id));

  return (
    <section className="rounded-2xl border border-[#E2E4E9] bg-white p-4 shadow-card">
      <div className="mb-2.5 flex items-center justify-between">
        <h2 className="text-[15px] font-semibold text-[#111316]">Zones status</h2>
        <span className="text-xs font-medium text-[#6E7684] tabular-nums">
          {ordered.length} zone{ordered.length === 1 ? "" : "s"}
        </span>
      </div>

      <div className="divide-y divide-[#F0F1F4]">
        {ordered.map((zone) => {
          const meta = ZONE_ENVELOPE_LIMITS[zone.id];
          const label = meta?.shortName ?? zone.name;
          const outOfEnvelope = isZoneOutOfEnvelope(zone.id, zone.temp_c, zone.rh_percent);
          const isSelected = selectedZoneId === zone.id;
          const hasP8 =
            p8Equips.has(zone.id) || (meta?.vavCode ? p8Equips.has(meta.vavCode) : false);

          return (
            <button
              key={zone.id}
              type="button"
              onClick={() => onSelectZone(zone.id)}
              className={`flex w-full items-center justify-between rounded-lg px-2 py-2 text-left transition-colors ${
                isSelected ? "bg-[#EFF6FF]" : "hover:bg-[#F4F5F6]"
              }`}
            >
              <div className="flex items-center gap-2.5">
                <span
                  className={`h-2.5 w-2.5 rounded-full ${
                    outOfEnvelope ? "bg-[#DC2626]" : "bg-[#16A34A]"
                  }`}
                />
                <span className="text-[13.5px] font-medium text-[#111316]">{label}</span>
                {hasP8 && (
                  <span className="rounded bg-[#EFF6FF] px-1.5 py-0.5 text-[10px] font-semibold text-[#2563EB]">
                    P8
                  </span>
                )}
              </div>

              <div className="flex items-center gap-3 font-mono text-[13px] tabular-nums">
                <span className={outOfEnvelope ? "font-semibold text-[#DC2626]" : "font-medium text-[#111316]"}>
                  {zone.temp_c.toFixed(1)}°C
                </span>
                <span className="w-14 text-right text-[#5B616E]">{zone.rh_percent}% RH</span>
                <SlidersHorizontal className="h-3.5 w-3.5 text-[#8A92A0]" strokeWidth={1.75} />
              </div>
            </button>
          );
        })}
      </div>
    </section>
  );
};
