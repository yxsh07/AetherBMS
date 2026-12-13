import React from "react";
import { AlertCircle, Building2, Cpu, Zap } from "lucide-react";
import type { FloorSummaryDto } from "../types/bms";

interface FloorSwitcherBarProps {
  floors: FloorSummaryDto[];
  selectedFloorCode: string;
  onSelectFloor: (floorCode: string) => void;
}

export const FloorSwitcherBar: React.FC<FloorSwitcherBarProps> = ({
  floors,
  selectedFloorCode,
  onSelectFloor,
}) => {
  if (floors.length === 0) return null;

  return (
    <nav
      aria-label="Hospital Floor Switcher"
      className="flex items-center gap-1.5 overflow-x-auto rounded-2xl border border-[#E2E4E9] bg-white px-3 py-2 shadow-card"
    >
      <div className="mr-1 flex shrink-0 items-center gap-1.5 border-r border-[#E2E4E9] pr-2.5 text-xs font-medium text-[#5B616E]">
        <Building2 className="h-3.5 w-3.5 text-[#5B616E]" strokeWidth={1.75} />
        <span className="tabular-nums">Levels ({floors.length})</span>
      </div>

      {floors.map((fl) => {
        const isActive = fl.code === selectedFloorCode;
        const isPlant = fl.code === "PLANT";
        const hasAlarm = fl.active_alarm_count > 0;

        return (
          <button
            key={fl.code}
            type="button"
            onClick={() => onSelectFloor(fl.code)}
            title={`${fl.name} · ${fl.equipment_count} assets · ${fl.power_kw.toFixed(1)} kW`}
            className={`group flex shrink-0 items-center gap-1.5 rounded-lg border px-2.5 py-1.5 text-xs font-medium ease-unslop ${
              isActive
                ? "border-[#111316] bg-[#111316] text-white"
                : hasAlarm
                  ? "border-red-200 bg-red-50/70 text-[#B91C1C] hover:bg-red-50"
                  : "border-[#E2E4E9] bg-[#F4F5F6] text-[#111316] hover:bg-[#EAECEF]"
            }`}
          >
            {isPlant && <Cpu className="h-3 w-3" strokeWidth={1.75} />}
            <span>{isPlant ? "Central Plant" : fl.code}</span>
            <span
              className={`inline-flex items-center gap-0.5 font-mono text-[10.5px] tabular-nums ${
                isActive ? "text-white/75" : "text-[#6E7684]"
              }`}
            >
              <Zap className="h-2.5 w-2.5" strokeWidth={1.75} />
              {fl.power_kw.toFixed(0)} kW
            </span>
            {hasAlarm && (
              <span
                className={`inline-flex items-center gap-0.5 rounded px-1 py-0.2 font-mono text-[10px] font-semibold tabular-nums ${
                  isActive ? "bg-red-500 text-white" : "bg-red-600 text-white"
                }`}
              >
                <AlertCircle className="h-2.5 w-2.5" strokeWidth={1.75} />
                {fl.active_alarm_count}
              </span>
            )}
          </button>
        );
      })}
    </nav>
  );
};
