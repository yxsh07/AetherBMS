import React from "react";
import type { ClinicalZoneDto, PointDetailDto } from "../../types/bms";
import { ZONE_ENVELOPE_LIMITS, isZoneOutOfEnvelope } from "../../api/bmsClient";

interface HospitalFloorplanBlueprintProps {
  zones: ClinicalZoneDto[];
  points: PointDetailDto[];
  selectedZoneId: string | null;
  onSelectZone: (zoneId: string) => void;
}

interface RoomGeometry {
  zoneId: string;
  title: string;
  x: number;
  y: number;
  w: number;
  h: number;
}

const ROOMS: RoomGeometry[] = [
  { zoneId: "NORTH_ICU", title: "NORTH – General ICU", x: 245, y: 22, w: 365, h: 96 },
  { zoneId: "WEST_OPD", title: "WEST – OPD / Ward", x: 32, y: 120, w: 205, h: 204 },
  { zoneId: "CORE_OT", title: "CORE – OT / ICU", x: 274, y: 152, w: 302, h: 126 },
  { zoneId: "EAST_BMT", title: "EAST – BMT Isolation", x: 614, y: 120, w: 214, h: 204 },
  { zoneId: "SOUTH_NICU", title: "SOUTH – NICU", x: 256, y: 312, w: 344, h: 102 },
];

/**
 * CAD-style 5-Zone Hospital Floor Blueprint matching media_1796869565172_7c378b15.jpg.
 */
export const HospitalFloorplanBlueprint: React.FC<HospitalFloorplanBlueprintProps> = ({
  zones,
  points,
  selectedZoneId,
  onSelectZone,
}) => {
  const zonesById = new Map(zones.map((z) => [z.id, z]));
  const p8ByEquip = new Set(
    points.filter((p) => p.active_priority === 8).map((p) => p.equip_id)
  );

  return (
    <svg
      viewBox="0 0 860 440"
      className="w-full h-full select-none"
      role="img"
      aria-label="Hospital Floor 2D CAD Simulation Blueprint"
    >
      <defs>
        <pattern id="cadGrid" width="24" height="24" patternUnits="userSpaceOnUse">
          <path d="M 24 0 L 0 0 0 24" fill="none" stroke="#E2E8F0" strokeWidth="0.7" />
        </pattern>
      </defs>

      {/* Blueprint Paper Grid */}
      <rect x="0" y="0" width="860" height="440" fill="#F8FAFF" />
      <rect x="0" y="0" width="860" height="440" fill="url(#cadGrid)" />

      {/* Outer Hospital Shell Corridor / Utility Wing Outlines */}
      <rect x="86" y="22" width="159" height="96" fill="#EFF4FB" stroke="#486790" strokeWidth="3.5" />
      <rect x="610" y="22" width="156" height="96" fill="#EFF4FB" stroke="#486790" strokeWidth="3.5" />
      <rect x="108" y="324" width="148" height="90" fill="#EFF4FB" stroke="#486790" strokeWidth="3.5" />
      <rect x="600" y="324" width="150" height="90" fill="#EFF4FB" stroke="#486790" strokeWidth="3.5" />

      {/* Central Corridor Floor */}
      <rect x="237" y="118" width="377" height="194" fill="#F1F5FC" stroke="#94A3B8" strokeWidth="1" />

      {/* Architectural Ancillary Symbols: Restrooms, Elevator Shaft & Stairwell */}
      <g stroke="#52719B" strokeWidth="1.3" fill="none">
        {/* Top-left Staff Locker / Restroom */}
        <rect x="122" y="34" width="54" height="54" rx="2" fill="#F8FBFF" />
        <circle cx="142" cy="52" r="3.5" fill="#7D98BC" />
        <rect x="138" y="57" width="8" height="13" rx="2" fill="#7D98BC" />
        <circle cx="157" cy="52" r="3.5" fill="#7D98BC" />
        <path d="M153 57 H161 L163 70 H151 Z" fill="#7D98BC" />

        {/* Top-right Elevator */}
        <rect x="624" y="32" width="46" height="46" fill="#E8F0FB" strokeWidth="1.6" />
        <line x1="624" y1="32" x2="670" y2="78" strokeOpacity="0.4" />
        <line x1="670" y1="32" x2="624" y2="78" strokeOpacity="0.4" />

        {/* Top-right Stairwell */}
        <rect x="678" y="32" width="54" height="62" fill="#F8FBFF" strokeWidth="1.6" />
        {[40, 48, 56, 64, 72, 80, 88].map((y) => (
          <line key={y} x1="678" y1={y} x2="732" y2={y} strokeWidth="1" />
        ))}
        <path d="M705 84 V44 L700 50 M705 44 L710 50" strokeWidth="1.4" />

        {/* Supply Diffuser Grilles in Corridor */}
        <rect x="248" y="176" width="12" height="24" rx="1.5" fill="#DBEAFE" stroke="#3B82F6" />
        <rect x="592" y="176" width="12" height="24" rx="1.5" fill="#DBEAFE" stroke="#3B82F6" />
      </g>

      {/* Interactive 5 Clinical Zone Rooms */}
      {ROOMS.map((room) => {
        const zone = zonesById.get(room.zoneId);
        const tempC = zone?.temp_c ?? 22.0;
        const rh = zone?.rh_percent ?? 50;
        const outOfEnvelope = isZoneOutOfEnvelope(room.zoneId, tempC, rh);
        const isSelected = selectedZoneId === room.zoneId;
        const vavCode = ZONE_ENVELOPE_LIMITS[room.zoneId]?.vavCode ?? "VAV";
        const hasP8 =
          p8ByEquip.has(room.zoneId) || p8ByEquip.has(vavCode);

        const fillColor = outOfEnvelope
          ? "#FEE2E2"
          : isSelected
            ? "#DBEAFE"
            : "#E8F1FD";
        const wallColor = outOfEnvelope
          ? "#DC2626"
          : isSelected
            ? "#2563EB"
            : "#37557F";
        const dotColor = outOfEnvelope ? "#DC2626" : "#16A34A";

        return (
          <g
            key={room.zoneId}
            onClick={() => onSelectZone(room.zoneId)}
            className="cursor-pointer transition-all"
            role="button"
            tabIndex={0}
            aria-label={`${room.title} ${tempC.toFixed(1)} degrees Celsius ${rh} percent humidity`}
          >
            {/* Room fill & double CAD structural wall */}
            <rect
              x={room.x}
              y={room.y}
              width={room.w}
              height={room.h}
              fill={fillColor}
              stroke={wallColor}
              strokeWidth={isSelected ? "4.5" : "3.5"}
            />
            <rect
              x={room.x + 5}
              y={room.y + 5}
              width={room.w - 10}
              height={room.h - 10}
              fill="none"
              stroke={wallColor}
              strokeOpacity="0.35"
              strokeWidth="1"
            />

            {/* Architectural interior furniture details (beds / OT table) */}
            {room.zoneId === "NORTH_ICU" && (
              <g fill="#C6D9F3" stroke="#7E9AC0" strokeWidth="1">
                <rect x={room.x + 18} y={room.y + 52} width="32" height="34" rx="2" />
                <rect x={room.x + 314} y={room.y + 52} width="32" height="34" rx="2" />
              </g>
            )}
            {room.zoneId === "WEST_OPD" && (
              <g fill="#C6D9F3" stroke="#7E9AC0" strokeWidth="1">
                <rect x={room.x + 14} y={room.y + 18} width="46" height="28" rx="2" />
                <rect x={room.x + 14} y={room.y + 148} width="46" height="28" rx="2" />
              </g>
            )}
            {room.zoneId === "EAST_BMT" && (
              <g fill="#C6D9F3" stroke="#7E9AC0" strokeWidth="1">
                <rect x={room.x + room.w - 60} y={room.y + 18} width="46" height="28" rx="2" />
                <rect x={room.x + room.w - 60} y={room.y + 148} width="46" height="28" rx="2" />
              </g>
            )}
            {room.zoneId === "CORE_OT" && (
              <g fill="#CBDDF6" stroke="#7E9AC0" strokeWidth="1.2">
                {/* Surgical Operating Table & Boom Lights */}
                <rect x={room.x + 98} y={room.y + 84} width="96" height="20" rx="4" />
                <circle cx={room.x + 132} cy={room.y + 66} r="9" fill="none" />
                <circle cx={room.x + 162} cy={room.y + 66} r="9" fill="none" />
                {/* Corridor double swing door arc */}
                <path
                  d={`M ${room.x + 126} ${room.y} A 24 24 0 0 0 ${room.x + 150} ${room.y - 18}`}
                  fill="none"
                  stroke="#52719B"
                  strokeDasharray="3 2"
                />
              </g>
            )}
            {room.zoneId === "SOUTH_NICU" && (
              <g fill="#C6D9F3" stroke="#7E9AC0" strokeWidth="1">
                <rect x={room.x + 96} y={room.y + 64} width="42" height="22" rx="3" />
                <rect x={room.x + 204} y={room.y + 64} width="42" height="22" rx="3" />
              </g>
            )}

            {/* Room label & live BOPTEST telemetry */}
            <g transform={`translate(${room.x + room.w / 2}, ${room.y + (room.h > 140 ? 84 : 36)})`}>
              <circle cx="-78" cy="-4" r="5" fill={dotColor} />
              <text
                x="4"
                y="0"
                textAnchor="middle"
                fill="#0F172A"
                fontSize="13.5"
                fontWeight="700"
                fontFamily="Plus Jakarta Sans, Inter, sans-serif"
              >
                {room.title}
              </text>
              <text
                x="0"
                y="21"
                textAnchor="middle"
                fill={outOfEnvelope ? "#B91C1C" : "#1E293B"}
                fontSize="13.5"
                fontWeight="600"
                fontFamily="JetBrains Mono, monospace"
              >
                {`${tempC.toFixed(1)}°C  ·  ${rh}% RH`}
              </text>
              {hasP8 && (
                <g transform="translate(-32, 30)">
                  <rect width="64" height="17" rx="8.5" fill="#4338CA" />
                  <text
                    x="32"
                    y="12"
                    textAnchor="middle"
                    fill="#FFFFFF"
                    fontSize="9.5"
                    fontWeight="700"
                  >
                    P8 OVERRIDE
                  </text>
                </g>
              )}
            </g>
          </g>
        );
      })}
    </svg>
  );
};
