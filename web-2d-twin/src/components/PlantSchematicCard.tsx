import React, { useMemo } from "react";
import {
  Handle,
  Position,
  ReactFlow,
  type Edge,
  type EdgeTypes,
  type Node,
  type NodeProps,
  type NodeTypes,
} from "@xyflow/react";
import "@xyflow/react/dist/style.css";
import { Settings } from "lucide-react";
import { AnimatedFlowEdge } from "../assets/hvac/AnimatedFlowEdge";
import { ChillerAsset } from "../assets/hvac/ChillerAsset";
import { MainAhuAsset } from "../assets/hvac/MainAhuAsset";
import { PrimaryPumpAsset } from "../assets/hvac/PrimaryPumpAsset";
import { VavDamperAsset } from "../assets/hvac/VavDamperAsset";
import { ZONE_ENVELOPE_LIMITS, isZoneOutOfEnvelope } from "../api/bmsClient";
import type {
  BuildingSnapshotDto,
  ClinicalZoneDto,
  EquipmentSummaryDto,
  FloorSnapshotDto,
  PointDetailDto,
} from "../types/bms";

export type SchematicSelection =
  | { type: "equipment"; equipId: string }
  | { type: "zone"; zoneId: string };

interface PlantSchematicCardProps {
  selectedFloorCode: string;
  snapshot: BuildingSnapshotDto;
  floorSnapshot: FloorSnapshotDto | null;
  points: PointDetailDto[];
  selectedTarget: SchematicSelection | null;
  onSelectTarget: (target: SchematicSelection) => void;
}

const StatusPill: React.FC<{ state: string; hasP8?: boolean }> = ({ state, hasP8 }) => {
  const isFault = state.toLowerCase() === "fault" || state.toLowerCase() === "alarm";
  const label = state.charAt(0).toUpperCase() + state.slice(1).toLowerCase();
  return (
    <span
      className={`inline-flex items-center gap-1 rounded px-2 py-0.5 text-[11px] font-medium ${
        isFault
          ? "bg-red-50 text-[#DC2626]"
          : hasP8
            ? "bg-[#EFF6FF] text-[#2563EB]"
            : "bg-emerald-50 text-[#16A34A]"
      }`}
    >
      {label}
      {hasP8 ? " · P8" : ""}
    </span>
  );
};

const ChillerNode: React.FC<NodeProps> = ({ data }) => {
  const { snapshot, hasP8, selected, onSelect } = data as {
    snapshot: BuildingSnapshotDto;
    hasP8: boolean;
    selected: boolean;
    onSelect: () => void;
  };
  return (
    <div
      onClick={onSelect}
      className={`flex w-[198px] flex-col items-center rounded-xl p-2 text-center ease-unslop ${
        selected ? "bg-[#EFF6FF] ring-2 ring-[#2563EB]" : "hover:bg-[#F4F5F6]"
      }`}
    >
      <div className="text-[12.5px] font-bold text-slate-900">CH-01</div>
      <div className="mb-1 text-[11px] font-medium text-slate-500">Air-Cooled Chiller</div>
      <StatusPill state={snapshot.chiller.state} hasP8={hasP8} />
      <ChillerAsset state={snapshot.chiller.state} hasP8={hasP8} className="my-1.5 h-[84px] w-[166px]" />
      <div className="space-y-0.5 font-mono text-[11.5px] text-slate-700 tabular-nums">
        <div>
          Leaving Water <span className="font-bold">{snapshot.chiller.chws_temp_c.toFixed(1)}°C</span>
        </div>
        <div>
          Entering Water <span className="font-bold">{snapshot.chiller.chwr_temp_c.toFixed(1)}°C</span>
        </div>
      </div>
      <Handle id="chws-out" type="source" position={Position.Right} style={{ top: "48%" }} />
      <Handle id="chwr-in" type="target" position={Position.Right} style={{ top: "68%" }} />
    </div>
  );
};

const PumpNode: React.FC<NodeProps> = ({ data }) => {
  const { snapshot, hasP8, selected, onSelect } = data as {
    snapshot: BuildingSnapshotDto;
    hasP8: boolean;
    selected: boolean;
    onSelect: () => void;
  };
  const flowLpm = Math.round(snapshot.chiller.flow_lps * 60);
  return (
    <div
      onClick={onSelect}
      className={`flex w-[158px] flex-col items-center rounded-xl p-2 text-center ease-unslop ${
        selected ? "bg-[#EFF6FF] ring-2 ring-[#2563EB]" : "hover:bg-[#F4F5F6]"
      }`}
    >
      <div className="text-[12.5px] font-bold text-slate-900">CHWP-01</div>
      <div className="mb-1 text-[11px] font-medium text-slate-500">Primary Pump</div>
      <StatusPill state={snapshot.primary_pump.state} hasP8={hasP8} />
      <PrimaryPumpAsset state={snapshot.primary_pump.state} hasP8={hasP8} className="my-1.5 h-[82px] w-[132px]" />
      <div className="font-mono text-[11.5px] text-slate-700 tabular-nums">
        Flow: <span className="font-bold">{flowLpm} LPM</span> ({snapshot.primary_pump.vfd_percent}%)
      </div>
      <Handle id="pump-in" type="target" position={Position.Left} style={{ top: "52%" }} />
      <Handle id="pump-out" type="source" position={Position.Right} style={{ top: "48%" }} />
    </div>
  );
};

const AhuNode: React.FC<NodeProps> = ({ data }) => {
  const { snapshot, hasP8, selected, onSelect } = data as {
    snapshot: BuildingSnapshotDto;
    hasP8: boolean;
    selected: boolean;
    onSelect: () => void;
  };
  return (
    <div
      onClick={onSelect}
      className={`flex w-[205px] flex-col items-center rounded-xl p-2 text-center ease-unslop ${
        selected ? "bg-[#EFF6FF] ring-2 ring-[#2563EB]" : "hover:bg-[#F4F5F6]"
      }`}
    >
      <div className="text-[12.5px] font-bold text-slate-900">AHU-01</div>
      <div className="mb-1 text-[11px] font-medium text-slate-500">Main AHU</div>
      <StatusPill state={snapshot.main_ahu.state} hasP8={hasP8} />
      <MainAhuAsset state={snapshot.main_ahu.state} hasP8={hasP8} className="my-1.5 h-[84px] w-[178px]" />
      <div className="space-y-0.5 font-mono text-[11.5px] text-slate-700 tabular-nums">
        <div>
          Supply Air: <span className="font-bold">{snapshot.main_ahu.supply_air_temp_c.toFixed(1)}°C</span>
        </div>
        <div>
          Fan Speed: <span className="font-bold">{snapshot.main_ahu.fan_speed_percent}%</span>
        </div>
      </div>
      <Handle id="ahu-chws-in" type="target" position={Position.Left} style={{ top: "48%" }} />
      <Handle id="ahu-chwr-out" type="source" position={Position.Left} style={{ top: "68%" }} />
      <Handle id="ahu-air-out" type="source" position={Position.Right} style={{ top: "50%" }} />
    </div>
  );
};

const AirHeaderBadgeNode: React.FC<NodeProps> = ({ data }) => {
  const { sat } = data as { sat: number };
  return (
    <div className="rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-center shadow-sm">
      <div className="text-[11px] font-semibold text-slate-500">Supply Air</div>
      <div className="font-mono text-[12.5px] font-bold text-slate-900 tabular-nums">{sat.toFixed(1)}°C</div>
      <Handle id="header-in" type="target" position={Position.Left} />
      <Handle id="header-out" type="source" position={Position.Right} />
    </div>
  );
};

const VavBranchNode: React.FC<NodeProps> = ({ data }) => {
  const { zone, vavCode, shortName, hasP8, selected, onSelect } = data as {
    zone: ClinicalZoneDto;
    vavCode: string;
    shortName: string;
    hasP8: boolean;
    selected: boolean;
    onSelect: () => void;
  };
  const breached = isZoneOutOfEnvelope(zone.id, zone.temp_c, zone.rh_percent);

  return (
    <div
      onClick={onSelect}
      className={`flex w-[98px] flex-col items-center rounded-xl p-1.5 ease-unslop ${
        selected ? "bg-[#EFF6FF] ring-2 ring-[#2563EB]" : "hover:bg-[#F4F5F6]"
      }`}
    >
      <Handle id="vav-in" type="target" position={Position.Top} />
      <div className="rounded border border-[#D1D5DB] bg-white px-2 py-0.5 text-[10.5px] font-semibold text-[#374151]">
        {vavCode}
      </div>
      <VavDamperAsset damperPercent={zone.vav_damper_percent} isBreached={breached} className="my-1 h-9 w-9" />
      <div
        className={`w-full rounded-lg border px-1.5 py-2 text-center ${
          breached
            ? "border-red-300 bg-red-50/70"
            : hasP8
              ? "border-[#93C5FD] bg-[#EFF6FF]"
              : "border-[#E2E4E9] bg-white"
        }`}
      >
        <div className="text-[11.5px] font-semibold leading-tight text-slate-800">{shortName}</div>
        <div className="mt-1 font-mono text-[10.5px] font-medium text-slate-500 tabular-nums">
          {zone.temp_c.toFixed(1)}°C · {zone.vav_damper_percent}%
        </div>
      </div>
    </div>
  );
};

const GenericEquipNode: React.FC<NodeProps> = ({ data }) => {
  const { equip, selected, onSelect } = data as {
    equip: EquipmentSummaryDto;
    selected: boolean;
    onSelect: () => void;
  };
  const isChiller = equip.brick_class === "brick:Chiller";
  const isPump = equip.brick_class.includes("Pump");
  const isAhu = equip.brick_class.includes("Handling_Unit") || equip.brick_class.includes("Operating_Room");
  const topMetric = Object.entries(equip.key_metrics).slice(0, 2);
  return (
    <div
      onClick={onSelect}
      className={`flex w-[166px] flex-col items-center rounded-xl border bg-white p-2 text-center ease-unslop ${
        selected ? "border-[#2563EB] bg-[#EFF6FF] ring-2 ring-[#2563EB]" : "border-[#E2E4E9] hover:bg-[#F4F5F6]"
      }`}
    >
      <div className="text-[12px] font-bold text-slate-900">{equip.id}</div>
      <div className="mb-1 line-clamp-1 text-[10px] font-medium text-slate-500">{equip.name}</div>
      <StatusPill state={equip.status} hasP8={equip.has_manual_p8} />
      {isChiller ? (
        <ChillerAsset state={equip.status} hasP8={equip.has_manual_p8} className="my-1 h-[62px] w-[124px]" />
      ) : isPump ? (
        <PrimaryPumpAsset state={equip.status} hasP8={equip.has_manual_p8} className="my-1 h-[62px] w-[108px]" />
      ) : isAhu ? (
        <MainAhuAsset state={equip.status} hasP8={equip.has_manual_p8} className="my-1 h-[62px] w-[132px]" />
      ) : (
        <div className="my-2 rounded-lg bg-slate-100 px-2.5 py-1 text-[10.5px] font-bold text-slate-700">
          {equip.brick_class.replace("brick:", "")}
        </div>
      )}
      <div className="w-full space-y-0.5 font-mono text-[10.5px] text-slate-700 tabular-nums">
        {topMetric.map(([k, v]) => (
          <div key={k} className="flex justify-between">
            <span className="text-slate-400">{k.split(".").pop()}</span>
            <span className="font-bold">{v}</span>
          </div>
        ))}
      </div>
      <Handle id="in" type="target" position={Position.Left} />
      <Handle id="out" type="source" position={Position.Right} />
    </div>
  );
};

const nodeTypes: NodeTypes = {
  chillerNode: ChillerNode,
  pumpNode: PumpNode,
  ahuNode: AhuNode,
  airHeaderBadge: AirHeaderBadgeNode,
  vavBranch: VavBranchNode,
  genericEquipNode: GenericEquipNode,
};

const edgeTypes: EdgeTypes = {
  hvacFlow: AnimatedFlowEdge,
};

const VAV_SLOTS = [
  { zoneId: "NORTH_ICU", vavCode: "VAV-01", shortName: "North ICU", x: 752 },
  { zoneId: "WEST_OPD", vavCode: "VAV-02", shortName: "West OPD", x: 862 },
  { zoneId: "CORE_OT", vavCode: "VAV-03", shortName: "Core OT", x: 972 },
  { zoneId: "EAST_BMT", vavCode: "VAV-04", shortName: "East BMT", x: 1082 },
  { zoneId: "SOUTH_NICU", vavCode: "VAV-05", shortName: "South NICU", x: 1192 },
];

export const PlantSchematicCard: React.FC<PlantSchematicCardProps> = ({
  selectedFloorCode,
  snapshot,
  floorSnapshot,
  points,
  selectedTarget,
  onSelectTarget,
}) => {
  const p8Equips = useMemo(
    () => new Set(points.filter((p) => p.active_priority === 8).map((p) => p.equip_id)),
    [points]
  );

  const isRunningWater = snapshot.primary_pump.state.toLowerCase() === "running";
  const isRunningAir = snapshot.main_ahu.state.toLowerCase() === "running";
  const isFloor1View = selectedFloorCode === "1F";

  const nodes: Node[] = useMemo(() => {
    if (!isFloor1View && floorSnapshot) {
      if (selectedFloorCode === "PLANT") {
        const chillers = floorSnapshot.equipment.filter((e) => e.brick_class === "brick:Chiller");
        const pchp = floorSnapshot.equipment.filter((e) => e.brick_class === "brick:Chilled_Water_Pump");
        const cdp = floorSnapshot.equipment.filter((e) => e.brick_class === "brick:Condenser_Water_Pump");
        const towers = floorSnapshot.equipment.filter((e) => e.brick_class === "brick:Cooling_Tower");
        const res: Node[] = [];
        const addCol = (items: EquipmentSummaryDto[], colX: number) => {
          items.slice(0, 4).forEach((eq, idx) => {
            res.push({
              id: eq.id,
              type: "genericEquipNode",
              position: { x: colX, y: 12 + idx * 185 },
              data: {
                equip: eq,
                selected: selectedTarget?.type === "equipment" && selectedTarget.equipId === eq.id,
                onSelect: () => onSelectTarget({ type: "equipment", equipId: eq.id }),
              },
              draggable: false,
            });
          });
        };
        addCol(chillers, 20);
        addCol(pchp, 260);
        addCol(cdp, 500);
        addCol(towers, 740);
        return res;
      }

      // Any non-1F clinical/basement floor: Primary Header CH-01 -> Floor AHUs & OT Suites -> Floor VAVs
      const res: Node[] = [
        {
          id: "CH-01",
          type: "chillerNode",
          position: { x: 16, y: 24 },
          data: {
            snapshot,
            hasP8: p8Equips.has("CH-01"),
            selected: selectedTarget?.type === "equipment" && selectedTarget.equipId === "CH-01",
            onSelect: () => onSelectTarget({ type: "equipment", equipId: "CH-01" }),
          },
          draggable: false,
        },
      ];
      const airUnits = floorSnapshot.equipment.filter(
        (e) => e.brick_class === "brick:Air_Handling_Unit" || e.brick_class === "brick:Operating_Room_AHU"
      );
      airUnits.slice(0, 3).forEach((eq, idx) => {
        res.push({
          id: eq.id,
          type: "genericEquipNode",
          position: { x: 270, y: 16 + idx * 195 },
          data: {
            equip: eq,
            selected: selectedTarget?.type === "equipment" && selectedTarget.equipId === eq.id,
            onSelect: () => onSelectTarget({ type: "equipment", equipId: eq.id }),
          },
          draggable: false,
        });
      });
      floorSnapshot.zones.forEach((zone, idx) => {
        res.push({
          id: zone.id,
          type: "vavBranch",
          position: { x: 540 + idx * 130, y: 78 },
          data: {
            zone,
            vavCode: `VAV-${selectedFloorCode}-${idx + 1}`,
            shortName: zone.name,
            hasP8: p8Equips.has(zone.id),
            selected: selectedTarget?.type === "zone" && selectedTarget.zoneId === zone.id,
            onSelect: () => onSelectTarget({ type: "zone", zoneId: zone.id }),
          },
          draggable: false,
        });
      });
      return res;
    }

    const zonesById = new Map(snapshot.zones.map((z) => [z.id, z]));
    const baseNodes: Node[] = [
      {
        id: "CH-01",
        type: "chillerNode",
        position: { x: 16, y: 24 },
        data: {
          snapshot,
          hasP8: p8Equips.has("CH-01"),
          selected: selectedTarget?.type === "equipment" && selectedTarget.equipId === "CH-01",
          onSelect: () => onSelectTarget({ type: "equipment", equipId: "CH-01" }),
        },
        draggable: false,
      },
      {
        id: "CHWP-01",
        type: "pumpNode",
        position: { x: 266, y: 24 },
        data: {
          snapshot,
          hasP8: p8Equips.has("CHWP-01"),
          selected: selectedTarget?.type === "equipment" && selectedTarget.equipId === "CHWP-01",
          onSelect: () => onSelectTarget({ type: "equipment", equipId: "CHWP-01" }),
        },
        draggable: false,
      },
      {
        id: "AHU-01",
        type: "ahuNode",
        position: { x: 500, y: 24 },
        data: {
          snapshot,
          hasP8: p8Equips.has("AHU-01"),
          selected: selectedTarget?.type === "equipment" && selectedTarget.equipId === "AHU-01",
          onSelect: () => onSelectTarget({ type: "equipment", equipId: "AHU-01" }),
        },
        draggable: false,
      },
      {
        id: "SAT-BADGE",
        type: "airHeaderBadge",
        position: { x: 758, y: 12 },
        data: { sat: snapshot.main_ahu.supply_air_temp_c },
        draggable: false,
        selectable: false,
      },
    ];

    for (const slot of VAV_SLOTS) {
      const zone = zonesById.get(slot.zoneId);
      if (!zone) continue;
      baseNodes.push({
        id: slot.zoneId,
        type: "vavBranch",
        position: { x: slot.x, y: 92 },
        data: {
          zone,
          vavCode: slot.vavCode,
          shortName: ZONE_ENVELOPE_LIMITS[slot.zoneId]?.shortName ?? slot.shortName,
          hasP8: p8Equips.has(slot.zoneId) || p8Equips.has(slot.vavCode),
          selected: selectedTarget?.type === "zone" && selectedTarget.zoneId === slot.zoneId,
          onSelect: () => onSelectTarget({ type: "zone", zoneId: slot.zoneId }),
        },
        draggable: false,
      });
    }
    return baseNodes;
  }, [isFloor1View, selectedFloorCode, floorSnapshot, snapshot, p8Equips, selectedTarget, onSelectTarget]);

  const edges: Edge[] = useMemo(() => {
    if (!isFloor1View && floorSnapshot) {
      const dynEdges: Edge[] = [];
      if (selectedFloorCode === "PLANT") {
        const chillers = floorSnapshot.equipment.filter((e) => e.brick_class === "brick:Chiller").slice(0, 4);
        const pchp = floorSnapshot.equipment.filter((e) => e.brick_class === "brick:Chilled_Water_Pump").slice(0, 4);
        const cdp = floorSnapshot.equipment.filter((e) => e.brick_class === "brick:Condenser_Water_Pump").slice(0, 4);
        const towers = floorSnapshot.equipment.filter((e) => e.brick_class === "brick:Cooling_Tower").slice(0, 4);
        chillers.forEach((ch, idx) => {
          if (pchp[idx]) {
            dynEdges.push({ id: `ch-pchp-${idx}`, type: "hvacFlow", source: ch.id, sourceHandle: "out", target: pchp[idx].id, targetHandle: "in", data: { kind: "chws", active: true } });
          }
          if (pchp[idx] && cdp[idx]) {
            dynEdges.push({ id: `pchp-cdp-${idx}`, type: "hvacFlow", source: pchp[idx].id, sourceHandle: "out", target: cdp[idx].id, targetHandle: "in", data: { kind: "chwr", active: true } });
          }
          if (cdp[idx] && towers[idx]) {
            dynEdges.push({ id: `cdp-ct-${idx}`, type: "hvacFlow", source: cdp[idx].id, sourceHandle: "out", target: towers[idx].id, targetHandle: "in", data: { kind: "supply_air", active: true } });
          }
        });
        return dynEdges;
      }

      const airUnits = floorSnapshot.equipment.filter(
        (e) => e.brick_class === "brick:Air_Handling_Unit" || e.brick_class === "brick:Operating_Room_AHU"
      );
      airUnits.slice(0, 3).forEach((eq) => {
        dynEdges.push({
          id: `ch-to-${eq.id}`,
          type: "hvacFlow",
          source: "CH-01",
          sourceHandle: "chws-out",
          target: eq.id,
          targetHandle: "in",
          data: { kind: "chws", active: isRunningWater },
        });
      });
      const leadAhu = airUnits[0]?.id;
      if (leadAhu) {
        floorSnapshot.zones.forEach((zone) => {
          dynEdges.push({
            id: `${leadAhu}-to-${zone.id}`,
            type: "hvacFlow",
            source: leadAhu,
            sourceHandle: "out",
            target: zone.id,
            targetHandle: "vav-in",
            data: { kind: "supply_air", active: isRunningAir },
          });
        });
      }
      return dynEdges;
    }

    const e: Edge[] = [
      {
        id: "ch-to-pump",
        type: "hvacFlow",
        source: "CH-01",
        sourceHandle: "chws-out",
        target: "CHWP-01",
        targetHandle: "pump-in",
        data: { kind: "chws", active: isRunningWater },
      },
      {
        id: "pump-to-ahu-chws",
        type: "hvacFlow",
        source: "CHWP-01",
        sourceHandle: "pump-out",
        target: "AHU-01",
        targetHandle: "ahu-chws-in",
        data: {
          kind: "chws",
          label: `CHWS ${snapshot.chiller.chws_temp_c.toFixed(1)}°C`,
          labelOffsetY: -18,
          active: isRunningWater,
        },
      },
      {
        id: "ahu-to-ch-chwr",
        type: "hvacFlow",
        source: "AHU-01",
        sourceHandle: "ahu-chwr-out",
        target: "CH-01",
        targetHandle: "chwr-in",
        data: {
          kind: "chwr",
          label: `CHWR ${snapshot.chiller.chwr_temp_c.toFixed(1)}°C`,
          labelOffsetY: 16,
          active: isRunningWater,
        },
      },
      {
        id: "ahu-to-header",
        type: "hvacFlow",
        source: "AHU-01",
        sourceHandle: "ahu-air-out",
        target: "SAT-BADGE",
        targetHandle: "header-in",
        data: { kind: "supply_air", active: isRunningAir },
      },
    ];

    for (const slot of VAV_SLOTS) {
      e.push({
        id: `header-to-${slot.zoneId}`,
        type: "hvacFlow",
        source: "SAT-BADGE",
        sourceHandle: "header-out",
        target: slot.zoneId,
        targetHandle: "vav-in",
        data: { kind: "supply_air", active: isRunningAir },
      });
    }
    return e;
  }, [isFloor1View, selectedFloorCode, floorSnapshot, snapshot.chiller.chws_temp_c, snapshot.chiller.chwr_temp_c, isRunningWater, isRunningAir]);

  return (
    <section className="rounded-2xl border border-[#E2E4E9] bg-white p-4 shadow-card">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2.5">
          <Settings className="h-[18px] w-[18px] text-[#5B616E]" strokeWidth={1.75} />
          <h2 className="text-[15px] font-semibold text-[#111316]">
            HVAC plant · Mechanical schematic
          </h2>
        </div>

        <div className="flex flex-wrap items-center gap-2 font-mono text-xs text-[#374151] tabular-nums">
          <span className="rounded-md border border-[#E2E4E9] bg-[#F4F5F6] px-2.5 py-1 font-medium">
            ΔT {snapshot.chiller.delta_t_c.toFixed(1)}°C
          </span>
          <span className="rounded-md border border-[#E2E4E9] bg-[#F4F5F6] px-2.5 py-1 font-medium">
            {snapshot.chiller.efficiency_kw_per_tr.toFixed(2)} kW/TR
          </span>
          <span className="rounded-md border border-[#E2E4E9] bg-[#F4F5F6] px-2.5 py-1 font-medium">
            {snapshot.chiller.power_kw.toFixed(1)} kW
          </span>
        </div>
      </div>

      <div className="h-[255px] w-full overflow-hidden rounded-xl border border-[#E2E4E9] bg-[#FAFBFD]">
        <ReactFlow
          nodes={nodes}
          edges={edges}
          nodeTypes={nodeTypes}
          edgeTypes={edgeTypes}
          fitView
          fitViewOptions={{ padding: 0.08 }}
          panOnDrag={false}
          zoomOnScroll={false}
          zoomOnPinch={false}
          nodesDraggable={false}
          nodesConnectable={false}
          elementsSelectable={true}
        />
      </div>
    </section>
  );
};
