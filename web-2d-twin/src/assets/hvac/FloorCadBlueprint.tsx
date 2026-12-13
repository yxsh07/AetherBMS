import React from "react";
import type {
  AlarmDto,
  ClinicalZoneDto,
  EquipmentSummaryDto,
  FloorSnapshotDto,
  PointDetailDto,
} from "../../types/bms";
import { ZONE_ENVELOPE_LIMITS, isZoneOutOfEnvelope } from "../../api/bmsClient";

interface FloorCadBlueprintProps {
  floorCode: string;
  floorSnapshot: FloorSnapshotDto | null;
  zones: ClinicalZoneDto[];
  points: PointDetailDto[];
  alarms?: AlarmDto[];
  selectedZoneId: string | null;
  selectedEquipId: string | null;
  onSelectZone: (zoneId: string) => void;
  onSelectEquip: (equipId: string) => void;
}

interface RoomGeometry {
  zoneId: string;
  title: string;
  x: number;
  y: number;
  w: number;
  h: number;
  subLabel?: string;
}

/**
 * Architectural CAD drafting primitives (double concrete walls, doors, clinical beds,
 * OT tables + booms, MRI gantry, dialysis bays, chillers, and tanks).
 */
const CadBed: React.FC<{ x: number; y: number; horizontal?: boolean }> = ({
  x,
  y,
  horizontal = true,
}) =>
  horizontal ? (
    <g stroke="#9CA3AF" strokeWidth="1" fill="#F8FAFC">
      <rect x={x} y={y} width={44} height={24} rx={3} />
      <rect x={x + 2} y={y + 4} width={9} height={16} rx={2} fill="#E5E7EB" />
      <line x1={x + 15} y1={y} x2={x + 15} y2={y + 24} strokeOpacity="0.55" />
    </g>
  ) : (
    <g stroke="#9CA3AF" strokeWidth="1" fill="#F8FAFC">
      <rect x={x} y={y} width={24} height={42} rx={3} />
      <rect x={x + 4} y={y + 2} width={16} height={9} rx={2} fill="#E5E7EB" />
      <line x1={x} y1={y + 15} x2={x + 24} y2={y + 15} strokeOpacity="0.55" />
    </g>
  );

const CadOtSuiteTable: React.FC<{ cx: number; cy: number }> = ({ cx, cy }) => (
  <g stroke="#94A3B8" strokeWidth="1.05" fill="#F8FAFC">
    {/* Laminar diffuser halo */}
    <rect
      x={cx - 56}
      y={cy - 34}
      width={112}
      height={68}
      rx={6}
      fill="none"
      stroke="#CBD5E1"
      strokeDasharray="4 3"
    />
    {/* Surgical table + base column */}
    <rect x={cx - 32} y={cy + 6} width={64} height={18} rx={3} />
    <rect x={cx - 10} y={cy + 24} width={20} height={6} rx={1.5} fill="#E2E8F0" />
    {/* Dual overhead surgical lamps */}
    <circle cx={cx - 16} cy={cy - 12} r={10} fill="none" />
    <circle cx={cx + 16} cy={cy - 10} r={8.5} fill="none" />
    <circle cx={cx - 16} cy={cy - 12} r={3} fill="#CBD5E1" />
    <circle cx={cx + 16} cy={cy - 10} r={2.5} fill="#CBD5E1" />
    <path d={`M${cx - 16} ${cy - 22} L${cx} ${cy - 32} L${cx + 16} ${cy - 18}`} fill="none" />
  </g>
);

const CadMriGantry: React.FC<{ cx: number; cy: number }> = ({ cx, cy }) => (
  <g stroke="#94A3B8" strokeWidth="1.15" fill="#F8FAFC">
    <circle cx={cx} cy={cy} r={34} />
    <circle cx={cx} cy={cy} r={17} fill="#E5E7EB" />
    <rect x={cx - 10} y={cy + 14} width={20} height={44} rx={3} />
    <rect x={cx - 64} y={cy - 44} width={34} height={16} rx={2} />
  </g>
);

const CadSwingDoor: React.FC<{
  x: number;
  y: number;
  r?: number;
  dir?: "down-right" | "up-left" | "right-up" | "left-down";
}> = ({ x, y, r = 18, dir = "down-right" }) => {
  if (dir === "up-left") {
    return (
      <g stroke="#9CA3AF" strokeWidth="1" fill="none">
        <line x1={x} y1={y} x2={x - r} y2={y} />
        <path d={`M${x - r} ${y} A${r} ${r} 0 0 1 ${x} ${y - r}`} strokeOpacity="0.6" />
      </g>
    );
  }
  if (dir === "right-up") {
    return (
      <g stroke="#9CA3AF" strokeWidth="1" fill="none">
        <line x1={x} y1={y} x2={x} y2={y - r} />
        <path d={`M${x} ${y - r} A${r} ${r} 0 0 1 ${x + r} ${y}`} strokeOpacity="0.6" />
      </g>
    );
  }
  return (
    <g stroke="#9CA3AF" strokeWidth="1" fill="none">
      <line x1={x} y1={y} x2={x} y2={y + r} />
      <path d={`M${x + r} ${y} A${r} ${r} 0 0 1 ${x} ${y + r}`} strokeOpacity="0.6" />
    </g>
  );
};

const CadCoreShafts: React.FC<{ x: number; y: number }> = ({ x, y }) => (
  <g stroke="#64748B" strokeWidth="1.25" fill="none">
    {/* Elevator */}
    <rect x={x} y={y} width={44} height={44} fill="#EEF1F5" />
    <line x1={x} y1={y} x2={x + 44} y2={y + 44} strokeOpacity="0.4" />
    <line x1={x + 44} y1={y} x2={x} y2={y + 44} strokeOpacity="0.4" />
    {/* Stairwell */}
    <rect x={x + 50} y={y} width={52} height={58} fill="#F8FAFC" />
    {[8, 16, 24, 32, 40, 48].map((dy) => (
      <line key={dy} x1={x + 50} y1={y + dy} x2={x + 102} y2={y + dy} strokeOpacity="0.55" />
    ))}
  </g>
);

const ZoneBadgeOverlay: React.FC<{
  title: string;
  zone: ClinicalZoneDto | undefined;
  subLabel?: string;
  x: number;
  y: number;
  w: number;
  h: number;
  breached: boolean;
  isSelected: boolean;
  hasP8: boolean;
  alignTop?: boolean;
}> = ({ title, zone, subLabel, x, y, w, h, breached, isSelected, hasP8, alignTop = false }) => {
  const temp = zone?.temp_c ?? 22.8;
  const rh = zone?.rh_percent ?? 52;
  const cx = x + w / 2;
  const labelY = alignTop ? y + 26 : y + h / 2 - 4;
  const boxW = Math.min(w - 18, Math.max(170, Math.min(254, w * 0.78)));
  const boxH = Math.min(h - 14, 72);
  const boxX = cx - boxW / 2;
  const boxY = labelY - 26;

  return (
    <g>
      {breached && (
        <rect
          x={boxX}
          y={boxY}
          width={boxW}
          height={boxH}
          rx={10}
          fill="rgba(220, 38, 38, 0.11)"
          stroke="#EF4444"
          strokeWidth={2}
        />
      )}

      {isSelected && !breached && (
        <rect
          x={x + 3}
          y={y + 3}
          width={w - 6}
          height={h - 6}
          rx={6}
          fill="rgba(37, 99, 235, 0.05)"
          stroke="#2563EB"
          strokeWidth={2}
        />
      )}

      <g transform={`translate(${cx}, ${labelY})`}>
        {breached ? (
          <g transform="translate(-44, -8)">
            <path
              d="M7 1.5 L13.5 12.5 H0.5 Z"
              fill="none"
              stroke="#EF4444"
              strokeWidth="1.6"
              strokeLinejoin="round"
            />
            <line x1="7" y1="5.5" x2="7" y2="8.8" stroke="#EF4444" strokeWidth="1.5" strokeLinecap="round" />
            <circle cx="7" cy="10.7" r="0.8" fill="#EF4444" />
          </g>
        ) : (
          <circle cx={-Math.min(w * 0.25, title.length * 3.8 + 10)} cy={-2} r={5} fill="#22C55E" />
        )}

        <text
          x={breached ? 6 : 4}
          y={2}
          textAnchor="middle"
          fontSize="13.5"
          fontWeight="600"
          fill="#111316"
        >
          {title}
        </text>

        <text
          x={0}
          y={21}
          textAnchor="middle"
          fontSize="12.5"
          fontWeight="500"
          fill={breached ? "#DC2626" : "#4B5563"}
          className="tabular-nums"
        >
          {temp.toFixed(1)}°C · {Math.round(rh)}% RH
          {zone && Math.abs(zone.pressure_pa) >= 5 ? ` · ${zone.pressure_pa >= 0 ? "+" : ""}${Math.round(zone.pressure_pa)} Pa` : ""}
        </text>

        {subLabel && !breached && (
          <text x={0} y={36} textAnchor="middle" fontSize="10" fontWeight="500" fill="#6B7280">
            {subLabel}
          </text>
        )}

        {hasP8 && (
          <g transform={`translate(${boxW / 2 - 26}, -20)`}>
            <rect width="24" height="15" rx="4" fill="#EFF6FF" stroke="#2563EB" strokeWidth="1" />
            <text x="12" y="10.5" textAnchor="middle" fontSize="9.5" fontWeight="600" fill="#2563EB">
              P8
            </text>
          </g>
        )}
      </g>
    </g>
  );
};

export const FloorCadBlueprint: React.FC<FloorCadBlueprintProps> = ({
  floorCode,
  floorSnapshot,
  zones,
  points,
  alarms = [],
  selectedZoneId,
  selectedEquipId,
  onSelectZone,
  onSelectEquip,
}) => {
  const zonesById = new Map(zones.map((z) => [z.id, z]));
  const equipmentList: EquipmentSummaryDto[] = floorSnapshot?.equipment ?? [];
  const p8ByEquip = new Set(points.filter((p) => p.active_priority === 8).map((p) => p.equip_id));
  const activeAlarmAssets = new Set(
    alarms.filter((a) => !a.is_acknowledged).map((a) => a.asset_id)
  );

  const isZoneBreached = (zone: ClinicalZoneDto | undefined, zoneId: string) => {
    if (!zone) return activeAlarmAssets.has(zoneId);
    const meta = ZONE_ENVELOPE_LIMITS[zoneId];
    return (
      isZoneOutOfEnvelope(zoneId, zone.temp_c, zone.rh_percent) ||
      activeAlarmAssets.has(zoneId) ||
      (meta?.vavCode ? activeAlarmAssets.has(meta.vavCode) : false)
    );
  };

  // Floor 1F keeps the flagship cruciform hospital layout matching media_1796874631633_6731ce76.png
  if (floorCode === "1F") {
    const rooms: RoomGeometry[] = [
      { zoneId: "NORTH_ICU", title: "ICU", x: 245, y: 22, w: 365, h: 96 },
      { zoneId: "WEST_OPD", title: "WEST · OPD / Ward", x: 32, y: 120, w: 205, h: 204 },
      { zoneId: "CORE_OT", title: "OT", x: 274, y: 152, w: 302, h: 126 },
      { zoneId: "EAST_BMT", title: "EAST · BMT Isolation", x: 614, y: 120, w: 214, h: 204 },
      { zoneId: "SOUTH_NICU", title: "NICU", x: 256, y: 312, w: 344, h: 102 },
    ];

    return (
      <svg
        viewBox="0 0 860 440"
        className="h-full w-full select-none"
        role="img"
        aria-label="Floor 1F Clinical Zone Map"
      >
        <defs>
          <pattern id="cadGrid1F" width="24" height="24" patternUnits="userSpaceOnUse">
            <path d="M 24 0 L 0 0 0 24" fill="none" stroke="#ECEEF2" strokeWidth="0.7" />
          </pattern>
        </defs>
        <rect x="0" y="0" width="860" height="440" fill="#FAFBFD" />
        <rect x="0" y="0" width="860" height="440" fill="url(#cadGrid1F)" />

        {/* Ancillary Corner Wings */}
        <rect x="86" y="22" width="159" height="96" fill="#F2F4F8" stroke="#64748B" strokeWidth="3.2" />
        <rect x="610" y="22" width="156" height="96" fill="#F2F4F8" stroke="#64748B" strokeWidth="3.2" />
        <rect x="108" y="324" width="148" height="90" fill="#F2F4F8" stroke="#64748B" strokeWidth="3.2" />
        <rect x="600" y="324" width="150" height="90" fill="#F2F4F8" stroke="#64748B" strokeWidth="3.2" />
        <rect x="237" y="118" width="377" height="194" fill="#F5F7FA" stroke="#CBD5E1" strokeWidth="1" />

        {/* Restroom & Core Shafts */}
        <g stroke="#64748B" strokeWidth="1.2" fill="none">
          <rect x="122" y="34" width="54" height="54" rx="2" fill="#FFFFFF" />
          <circle cx="142" cy="52" r="3" fill="#94A3B8" stroke="none" />
          <rect x="138" y="57" width="8" height="12" rx="2" fill="#94A3B8" stroke="none" />
          <circle cx="157" cy="52" r="3" fill="#94A3B8" stroke="none" />
          <path d="M153 57 H161 L163 69 H151 Z" fill="#94A3B8" stroke="none" />
        </g>
        <CadCoreShafts x={624} y={32} />

        {/* Clickable Clinical Zones */}
        {rooms.map((room) => {
          const zone = zonesById.get(room.zoneId);
          const meta = ZONE_ENVELOPE_LIMITS[room.zoneId];
          const breached = isZoneBreached(zone, room.zoneId);
          const isSelected = selectedZoneId === room.zoneId;
          const hasP8 =
            p8ByEquip.has(room.zoneId) || (meta?.vavCode ? p8ByEquip.has(meta.vavCode) : false);

          return (
            <g
              key={room.zoneId}
              onClick={() => onSelectZone(room.zoneId)}
              className="cursor-pointer ease-unslop"
              role="button"
              tabIndex={0}
            >
              <rect
                x={room.x}
                y={room.y}
                width={room.w}
                height={room.h}
                fill="#FFFFFF"
                stroke="#58616E"
                strokeWidth="3.2"
              />
              <rect
                x={room.x + 4}
                y={room.y + 4}
                width={room.w - 8}
                height={room.h - 8}
                fill="#F4F6FA"
                stroke="#CBD5E1"
                strokeWidth="0.9"
              />

              {room.zoneId === "WEST_OPD" && (
                <>
                  <CadBed x={room.x + 12} y={room.y + 12} />
                  <CadBed x={room.x + 12} y={room.y + room.h - 36} />
                </>
              )}
              {room.zoneId === "EAST_BMT" && (
                <>
                  <CadBed x={room.x + room.w - 56} y={room.y + 12} />
                  <CadBed x={room.x + room.w - 56} y={room.y + room.h - 36} />
                </>
              )}
              {room.zoneId === "SOUTH_NICU" && (
                <>
                  <CadBed x={room.x + 54} y={room.y + room.h - 32} />
                  <CadBed x={room.x + room.w - 98} y={room.y + room.h - 32} />
                </>
              )}
              {room.zoneId === "CORE_OT" && <CadOtSuiteTable cx={room.x + room.w / 2} cy={room.y + room.h - 34} />}

              <ZoneBadgeOverlay
                title={room.title}
                zone={zone}
                x={room.x}
                y={room.y}
                w={room.w}
                h={room.h}
                breached={breached}
                isSelected={isSelected}
                hasP8={hasP8}
                alignTop={room.zoneId === "CORE_OT" || room.zoneId === "SOUTH_NICU"}
              />
            </g>
          );
        })}
      </svg>
    );
  }

  // PLANT Floor: Central Chiller & Pump Hall + Condenser & Cooling Tower Yard
  if (floorCode === "PLANT") {
    const chillers = equipmentList.filter((e) => e.brick_class === "brick:Chiller");
    const pumps = equipmentList.filter((e) => e.brick_class === "brick:Chilled_Water_Pump");
    const towers = equipmentList.filter((e) => e.brick_class === "brick:Cooling_Tower");
    const chillerHall = zonesById.get("PLANT_CHILLER_HALL");
    const towerDeck = zonesById.get("PLANT_TOWER_DECK");

    return (
      <svg
        viewBox="0 0 860 440"
        className="h-full w-full select-none"
        role="img"
        aria-label="Central Chiller Plant CAD Blueprint"
      >
        <defs>
          <pattern id="cadGridPlant" width="24" height="24" patternUnits="userSpaceOnUse">
            <path d="M 24 0 L 0 0 0 24" fill="none" stroke="#ECEEF2" strokeWidth="0.7" />
          </pattern>
        </defs>
        <rect x="0" y="0" width="860" height="440" fill="#FAFBFD" />
        <rect x="0" y="0" width="860" height="440" fill="url(#cadGridPlant)" />

        {/* Left Bay: Chiller & Primary Pump Hall */}
        <g onClick={() => onSelectZone("PLANT_CHILLER_HALL")} className="cursor-pointer" role="button">
          <rect x="28" y="26" width="528" height="388" fill="#FFFFFF" stroke="#58616E" strokeWidth="3.2" />
          <rect x="33" y="31" width="518" height="378" fill="#F4F6FA" stroke="#CBD5E1" strokeWidth="0.9" />
          {/* Header Pipes */}
          <line x1="60" y1="226" x2="520" y2="226" stroke="#2563EB" strokeWidth="3" strokeOpacity="0.45" />
          <line x1="60" y1="240" x2="520" y2="240" stroke="#64748B" strokeWidth="2.5" strokeOpacity="0.45" />

          {/* 4 Chiller Bays */}
          {(chillers.length > 0 ? chillers : [{ id: "CH-01" }, { id: "CH-02" }, { id: "CH-03" }, { id: "CH-04" }]).slice(0, 4).map((ch, idx) => {
            const bx = 56 + idx * 120;
            const by = 82;
            const sel = selectedEquipId === ch.id;
            const p8 = p8ByEquip.has(ch.id);
            return (
              <g
                key={ch.id}
                onClick={(ev) => {
                  ev.stopPropagation();
                  onSelectEquip(ch.id);
                }}
                className="cursor-pointer"
                role="button"
              >
                <rect
                  x={bx}
                  y={by}
                  width={102}
                  height={118}
                  rx={6}
                  fill="#FFFFFF"
                  stroke={sel ? "#2563EB" : "#64748B"}
                  strokeWidth={sel ? 2.2 : 1.3}
                />
                {/* CAD Chiller Evaporator + Compressor Cylinders */}
                <rect x={bx + 14} y={by + 20} width={74} height={26} rx={12} fill="#E5E7EB" stroke="#64748B" />
                <rect x={bx + 14} y={by + 56} width={74} height={26} rx={12} fill="#EFF6FF" stroke="#64748B" />
                <circle cx={bx + 24} cy={by + 102} r={4} fill="#22C55E" />
                <text x={bx + 54} y={by + 106} textAnchor="middle" fontSize="11.5" fontWeight="600" fill="#111316">
                  {ch.id}
                </text>
                {p8 && (
                  <rect x={bx + 72} y={by + 6} width={22} height={13} rx={3} fill="#EFF6FF" stroke="#2563EB" />
                )}
              </g>
            );
          })}

          {/* Primary Pump Skids */}
          {(pumps.length > 0 ? pumps : [{ id: "CHWP-01" }, { id: "CHWP-02" }, { id: "CHWP-03" }, { id: "CHWP-04" }, { id: "CHWP-05" }]).slice(0, 5).map((pmp, idx) => {
            const bx = 56 + idx * 96;
            const by = 276;
            const sel = selectedEquipId === pmp.id;
            return (
              <g
                key={pmp.id}
                onClick={(ev) => {
                  ev.stopPropagation();
                  onSelectEquip(pmp.id);
                }}
                className="cursor-pointer"
                role="button"
              >
                <rect
                  x={bx}
                  y={by}
                  width={84}
                  height={82}
                  rx={6}
                  fill="#FFFFFF"
                  stroke={sel ? "#2563EB" : "#64748B"}
                  strokeWidth={sel ? 2.2 : 1.2}
                />
                <circle cx={bx + 42} cy={by + 30} r={14} fill="#E5E7EB" stroke="#64748B" />
                <circle cx={bx + 42} cy={by + 30} r={5} fill="#2563EB" fillOpacity="0.65" />
                <text x={bx + 42} y={by + 64} textAnchor="middle" fontSize="10.5" fontWeight="600" fill="#111316">
                  {pmp.id}
                </text>
              </g>
            );
          })}

          <ZoneBadgeOverlay
            title="Chiller & Pump Hall"
            zone={chillerHall}
            x={28}
            y={26}
            w={528}
            h={70}
            breached={isZoneBreached(chillerHall, "PLANT_CHILLER_HALL")}
            isSelected={selectedZoneId === "PLANT_CHILLER_HALL"}
            hasP8={false}
            alignTop
          />
        </g>

        {/* Right Bay: Condenser & Cooling Tower Deck */}
        <g onClick={() => onSelectZone("PLANT_TOWER_DECK")} className="cursor-pointer" role="button">
          <rect x="572" y="26" width="260" height="388" fill="#FFFFFF" stroke="#58616E" strokeWidth="3.2" />
          <rect x="577" y="31" width="250" height="378" fill="#F4F6FA" stroke="#CBD5E1" strokeWidth="0.9" />
          <CadSwingDoor x={556} y={210} dir="down-right" />

          {(towers.length > 0 ? towers : [{ id: "CT-01" }, { id: "CT-02" }, { id: "CT-03" }, { id: "CT-04" }]).slice(0, 4).map((ct, idx) => {
            const col = idx % 2;
            const row = Math.floor(idx / 2);
            const bx = 594 + col * 112;
            const by = 114 + row * 136;
            const sel = selectedEquipId === ct.id;
            return (
              <g
                key={ct.id}
                onClick={(ev) => {
                  ev.stopPropagation();
                  onSelectEquip(ct.id);
                }}
                className="cursor-pointer"
                role="button"
              >
                <rect
                  x={bx}
                  y={by}
                  width={98}
                  height={116}
                  rx={6}
                  fill="#FFFFFF"
                  stroke={sel ? "#2563EB" : "#64748B"}
                  strokeWidth={sel ? 2.2 : 1.25}
                />
                <circle cx={bx + 49} cy={by + 48} r={28} fill="#F1F5F9" stroke="#64748B" />
                <line x1={bx + 29} y1={by + 28} x2={bx + 69} y2={by + 68} stroke="#94A3B8" strokeWidth="2" />
                <line x1={bx + 69} y1={by + 28} x2={bx + 29} y2={by + 68} stroke="#94A3B8" strokeWidth="2" />
                <text x={bx + 49} y={by + 98} textAnchor="middle" fontSize="11" fontWeight="600" fill="#111316">
                  {ct.id}
                </text>
              </g>
            );
          })}

          <ZoneBadgeOverlay
            title="Cooling Tower Deck"
            zone={towerDeck}
            x={572}
            y={26}
            w={260}
            h={88}
            breached={isZoneBreached(towerDeck, "PLANT_TOWER_DECK")}
            isSelected={selectedZoneId === "PLANT_TOWER_DECK"}
            hasP8={false}
            alignTop
          />
        </g>
      </svg>
    );
  }

  // B2 Floor: Tank Vault (TANK-01..05) + Main LT Electrical Switchgear Vault
  if (floorCode === "B2") {
    const tanks = equipmentList.filter((e) => e.brick_class === "brick:Water_Tank");
    const ltPanel = zonesById.get("B2_LT_PANEL");
    const tankVault = zonesById.get("B2_TANK_VAULT");

    return (
      <svg
        viewBox="0 0 860 440"
        className="h-full w-full select-none"
        role="img"
        aria-label="Basement 2 Tank Vault & LT Panel CAD Blueprint"
      >
        <defs>
          <pattern id="cadGridB2" width="24" height="24" patternUnits="userSpaceOnUse">
            <path d="M 24 0 L 0 0 0 24" fill="none" stroke="#ECEEF2" strokeWidth="0.7" />
          </pattern>
        </defs>
        <rect x="0" y="0" width="860" height="440" fill="#FAFBFD" />
        <rect x="0" y="0" width="860" height="440" fill="url(#cadGridB2)" />

        {/* Left: B2 Main LT Electrical Vault */}
        <g onClick={() => onSelectZone("B2_LT_PANEL")} className="cursor-pointer" role="button">
          <rect x="30" y="28" width="294" height="384" fill="#FFFFFF" stroke="#58616E" strokeWidth="3.2" />
          <rect x="35" y="33" width="284" height="374" fill="#F4F6FA" stroke="#CBD5E1" strokeWidth="0.9" />
          {[0, 1, 2, 3].map((row) => (
            <rect
              key={row}
              x={58}
              y={128 + row * 58}
              width={236}
              height={36}
              rx={3}
              fill="#FFFFFF"
              stroke="#94A3B8"
              strokeWidth="1.2"
            />
          ))}
          <ZoneBadgeOverlay
            title="B2 Main LT Vault"
            zone={ltPanel}
            subLabel="Switchgear & Transformer"
            x={30}
            y={28}
            w={294}
            h={96}
            breached={isZoneBreached(ltPanel, "B2_LT_PANEL")}
            isSelected={selectedZoneId === "B2_LT_PANEL"}
            hasP8={false}
            alignTop
          />
        </g>

        {/* Center Service Core */}
        <rect x="324" y="28" width="122" height="384" fill="#F2F4F8" stroke="#94A3B8" strokeWidth="1" />
        <CadCoreShafts x={334} y={38} />
        <CadSwingDoor x={324} y={240} dir="down-right" />
        <CadSwingDoor x={446} y={240} dir="up-left" />

        {/* Right: B2 Domestic & CHW Tank Vault */}
        <g onClick={() => onSelectZone("B2_TANK_VAULT")} className="cursor-pointer" role="button">
          <rect x="446" y="28" width="384" height="384" fill="#FFFFFF" stroke="#58616E" strokeWidth="3.2" />
          <rect x="451" y="33" width="374" height="374" fill="#F4F6FA" stroke="#CBD5E1" strokeWidth="0.9" />

          {(tanks.length > 0
            ? tanks
            : [{ id: "TANK-01" }, { id: "TANK-02" }, { id: "TANK-03" }, { id: "TANK-04" }, { id: "TANK-05" }].map(
                (item): Partial<EquipmentSummaryDto> & { id: string } => item
              )
          )
            .slice(0, 5)
            .map((t, idx) => {
              const col = idx % 3;
              const row = Math.floor(idx / 3);
              const cx = 524 + col * 116;
              const cy = 178 + row * 124;
              const metrics = (t as Partial<EquipmentSummaryDto>).key_metrics;
              const lvl = metrics?.[`tank0${idx + 1}.level`] ?? 70.5;
              const sel = selectedEquipId === t.id;
            return (
              <g
                key={t.id}
                onClick={(ev) => {
                  ev.stopPropagation();
                  onSelectEquip(t.id);
                }}
                className="cursor-pointer"
                role="button"
              >
                <circle
                  cx={cx}
                  cy={cy}
                  r={44}
                  fill="#FFFFFF"
                  stroke={sel ? "#2563EB" : "#64748B"}
                  strokeWidth={sel ? 2.2 : 1.5}
                />
                <circle cx={cx} cy={cy} r={34} fill="#EFF6FF" stroke="#93C5FD" strokeWidth="1" />
                <text x={cx} y={cy - 2} textAnchor="middle" fontSize="11" fontWeight="600" fill="#111316">
                  {t.id}
                </text>
                <text x={cx} y={cy + 14} textAnchor="middle" fontSize="10.5" fontWeight="500" fill="#2563EB" className="tabular-nums">
                  {lvl.toFixed(0)}%
                </text>
              </g>
            );
          })}

          <ZoneBadgeOverlay
            title="B2 Domestic & CHW Tank Vault"
            zone={tankVault}
            x={446}
            y={28}
            w={384}
            h={96}
            breached={isZoneBreached(tankVault, "B2_TANK_VAULT")}
            isSelected={selectedZoneId === "B2_TANK_VAULT"}
            hasP8={false}
            alignTop
          />
        </g>
      </svg>
    );
  }

  // Remaining Levels: B1, GF, 2F, 3F, 4F, 5F..11F mapped to clinical wings & architectural rooms
  const resolveRooms = (): RoomGeometry[] => {
    if (floorCode === "B1") {
      return [
        { zoneId: "B1_CSSD_STERILE", title: "CSSD Sterile Supply", subLabel: "Autoclaves & Airlock (+12 Pa)", x: 180, y: 26, w: 460, h: 118 },
        { zoneId: "B1_RADIOLOGY_MRI", title: "MRI & CT Scan Bay", subLabel: "RF Shielded Gantry (+5 Pa)", x: 130, y: 178, w: 600, h: 232 },
      ];
    }
    if (floorCode === "GF") {
      return [
        { zoneId: "GF_EMERGENCY_ER", title: "Emergency & Trauma Triage", subLabel: "Trauma Resuscitation Bays", x: 34, y: 26, w: 390, h: 384 },
        { zoneId: "GF_PHARMACY_OPD", title: "Central OPD & Pharmacy", subLabel: "Atrium Reception & Dispensary", x: 448, y: 26, w: 382, h: 384 },
      ];
    }
    if (floorCode === "2F") {
      return [
        { zoneId: "2F_CARDIAC_OT2", title: "Cardiac OT-02", subLabel: "Class A Laminar (+22 Pa)", x: 245, y: 22, w: 340, h: 122 },
        { zoneId: "2F_CARDIAC_OT1", title: "Cardiac OT-01", subLabel: "Class A Laminar (+22 Pa)", x: 245, y: 174, w: 340, h: 240 },
        { zoneId: "2F_CATH_LAB", title: "Hybrid Cath Lab", subLabel: "C-Arm Shielded (+15 Pa)", x: 606, y: 124, w: 224, h: 290 },
      ];
    }
    if (floorCode === "3F") {
      return [
        { zoneId: "3F_ORTHO_OT4", title: "Ortho OT-04", subLabel: "Class A Laminar (+20 Pa)", x: 245, y: 22, w: 365, h: 112 },
        { zoneId: "3F_NEURO_OT3", title: "Neuro OT-03", subLabel: "Class A Laminar (+20 Pa)", x: 245, y: 158, w: 365, h: 132 },
        { zoneId: "3F_PACU_RECOVERY", title: "PACU Post-Op Recovery", subLabel: "6 Recovery Bays", x: 185, y: 312, w: 485, h: 104 },
      ];
    }
    if (floorCode === "4F") {
      return [
        { zoneId: "4F_ONCO_WARD", title: "Oncology Day Care", subLabel: "Infusion & Prep Wing", x: 34, y: 112, w: 342, h: 298 },
        { zoneId: "4F_BMT_ISO_1", title: "BMT Positive Isolation", subLabel: "HEPA Ante-Room (+18 Pa)", x: 484, y: 112, w: 342, h: 298 },
      ];
    }
    // 5F..11F Twin Clinical Wings flanking elevator/stairwell + nurse core
    const zWest = zones.find((z) => z.id.endsWith("WING_B")) ?? zones[1];
    const zEast = zones.find((z) => z.id.endsWith("WING_A")) ?? zones[0];
    return [
      {
        zoneId: zWest?.id ?? `${floorCode}_WING_B`,
        title: zWest?.name ?? `${floorCode} West Wing`,
        subLabel: floorCode === "10F" ? "Dialysis Stations" : floorCode === "11F" ? "Medical Ed & Admin" : "Inpatient West Beds",
        x: 34,
        y: 112,
        w: 342,
        h: 298,
      },
      {
        zoneId: zEast?.id ?? `${floorCode}_WING_A`,
        title: zEast?.name ?? `${floorCode} East Wing`,
        subLabel: floorCode === "10F" ? "RO & Lab Diagnostics" : floorCode === "11F" ? "Roof AHU Penthouse" : "Inpatient East Beds",
        x: 484,
        y: 112,
        w: 342,
        h: 298,
      },
    ];
  };

  const rooms = resolveRooms();

  return (
    <svg
      viewBox="0 0 860 440"
      className="h-full w-full select-none"
      role="img"
      aria-label={`Floor ${floorCode} Clinical Zone Map`}
    >
      <defs>
        <pattern id="cadGridFloor" width="24" height="24" patternUnits="userSpaceOnUse">
          <path d="M 24 0 L 0 0 0 24" fill="none" stroke="#ECEEF2" strokeWidth="0.7" />
        </pattern>
      </defs>
      <rect x="0" y="0" width="860" height="440" fill="#FAFBFD" />
      <rect x="0" y="0" width="860" height="440" fill="url(#cadGridFloor)" />

      {/* Outer Hospital Shell Frame + Core Shafts */}
      <rect x="34" y="22" width="792" height="392" fill="#F2F4F8" stroke="#64748B" strokeWidth="2.8" />
      <CadCoreShafts x={380} y={28} />
      <rect x="380" y="112" width="104" height="298" fill="#F8FAFC" stroke="#CBD5E1" strokeWidth="1" />
      <text x="432" y="256" textAnchor="middle" fontSize="11" fontWeight="600" fill="#64748B">
        {floorCode} Nurse
      </text>
      <text x="432" y="272" textAnchor="middle" fontSize="11" fontWeight="600" fill="#64748B">
        Spine &amp; AHU
      </text>

      {rooms.map((room) => {
        const zone = zonesById.get(room.zoneId);
        const meta = ZONE_ENVELOPE_LIMITS[room.zoneId];
        const breached = isZoneBreached(zone, room.zoneId);
        const isSelected = selectedZoneId === room.zoneId;
        const hasP8 =
          p8ByEquip.has(room.zoneId) || (meta?.vavCode ? p8ByEquip.has(meta.vavCode) : false);
        const isOtRoom =
          room.zoneId.includes("_OT") || room.zoneId === "2F_CATH_LAB";

        return (
          <g
            key={room.zoneId}
            onClick={() => onSelectZone(room.zoneId)}
            className="cursor-pointer ease-unslop"
            role="button"
            tabIndex={0}
          >
            <rect
              x={room.x}
              y={room.y}
              width={room.w}
              height={room.h}
              fill="#FFFFFF"
              stroke="#58616E"
              strokeWidth="3"
            />
            <rect
              x={room.x + 4}
              y={room.y + 4}
              width={room.w - 8}
              height={room.h - 8}
              fill="#F4F6FA"
              stroke="#CBD5E1"
              strokeWidth="0.9"
            />

            {/* Room-Specific CAD Architectural Fixtures */}
            {room.zoneId === "B1_RADIOLOGY_MRI" && (
              <CadMriGantry cx={room.x + room.w - 118} cy={room.y + room.h / 2} />
            )}
            {isOtRoom && (
              <CadOtSuiteTable cx={room.x + room.w / 2} cy={room.y + room.h - 40} />
            )}
            {!isOtRoom && room.zoneId !== "B1_RADIOLOGY_MRI" && (
              <>
                <CadBed x={room.x + 14} y={room.y + 14} />
                <CadBed x={room.x + room.w - 58} y={room.y + 14} />
                {room.h > 200 && (
                  <>
                    <CadBed x={room.x + 14} y={room.y + room.h - 40} />
                    <CadBed x={room.x + room.w - 58} y={room.y + room.h - 40} />
                  </>
                )}
              </>
            )}

            <ZoneBadgeOverlay
              title={room.title}
              zone={zone}
              subLabel={room.subLabel}
              x={room.x}
              y={room.y}
              w={room.w}
              h={room.h}
              breached={breached}
              isSelected={isSelected}
              hasP8={hasP8}
              alignTop={isOtRoom}
            />
          </g>
        );
      })}
    </svg>
  );
};
