import React, { useRef, useState } from "react";
import { Maximize2, Minimize2, Minus, Plus, RotateCcw, Map as MapIcon } from "lucide-react";
import { FloorCadBlueprint } from "../assets/hvac/FloorCadBlueprint";
import type { AlarmDto, ClinicalZoneDto, FloorSnapshotDto, PointDetailDto } from "../types/bms";

interface HospitalFloorCardProps {
  selectedFloorCode: string;
  floorSnapshot: FloorSnapshotDto | null;
  zones: ClinicalZoneDto[];
  points: PointDetailDto[];
  alarms?: AlarmDto[];
  selectedZoneId: string | null;
  selectedEquipId: string | null;
  onSelectZone: (zoneId: string) => void;
  onSelectEquip: (equipId: string) => void;
}

export const HospitalFloorCard: React.FC<HospitalFloorCardProps> = ({
  selectedFloorCode,
  floorSnapshot,
  zones,
  points,
  alarms = [],
  selectedZoneId,
  selectedEquipId,
  onSelectZone,
  onSelectEquip,
}) => {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const [zoomPercent, setZoomPercent] = useState<number>(100);
  const [pan, setPan] = useState<{ x: number; y: number }>({ x: 0, y: 0 });
  const [dragging, setDragging] = useState<boolean>(false);
  const [isFullscreen, setIsFullscreen] = useState<boolean>(false);
  const dragOriginRef = useRef<{ x: number; y: number }>({ x: 0, y: 0 });

  const zoomStep = (delta: number) => {
    setZoomPercent((prev) => Math.max(70, Math.min(200, prev + delta)));
  };

  const resetView = () => {
    setZoomPercent(100);
    setPan({ x: 0, y: 0 });
  };

  const toggleFullscreen = async () => {
    if (!containerRef.current) return;
    if (!document.fullscreenElement) {
      await containerRef.current.requestFullscreen().catch(() => undefined);
      setIsFullscreen(true);
    } else {
      await document.exitFullscreen().catch(() => undefined);
      setIsFullscreen(false);
    }
  };

  return (
    <section
      ref={containerRef}
      className="flex flex-col rounded-2xl border border-[#E2E4E9] bg-white p-4 shadow-card"
    >
      {/* Card Header matching Clinical Zone Map + Legend + Zoom Controls */}
      <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <MapIcon className="h-[18px] w-[18px] text-[#5B616E]" strokeWidth={1.75} />
          <h2 className="text-[15px] font-semibold text-[#111316]">
            Clinical Zone Map · {selectedFloorCode === "PLANT" ? "Central Plant" : selectedFloorCode}
          </h2>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          {/* Clinical Envelope Legend matching reference */}
          <div className="hidden items-center gap-2.5 text-xs text-[#5B616E] sm:flex">
            <span className="inline-flex items-center gap-1.5">
              <span className="h-2.5 w-2.5 rounded-full bg-[#22C55E]" />
              Normal
            </span>
            <span className="text-[#D1D5DB]">|</span>
            <span className="inline-flex items-center gap-1.5">
              <span className="h-3 w-3.5 rounded-[4px] border border-[#D8DEE9] bg-[#EEF2F7]" />
              Clinical envelope
            </span>
          </div>

          {/* Zoom & Fullscreen Controls */}
          <div className="flex items-center gap-1.5">
            <div className="flex items-center rounded-lg border border-[#E2E4E9] bg-[#F4F5F6] px-1 py-0.5 text-xs font-medium text-[#374151]">
              <button
                type="button"
                onClick={() => zoomStep(-15)}
                title="Zoom out"
                className="rounded p-1 hover:bg-white hover:text-[#111316]"
              >
                <Minus className="h-3.5 w-3.5" />
              </button>
              <span className="w-11 text-center tabular-nums">{zoomPercent}%</span>
              <button
                type="button"
                onClick={() => zoomStep(15)}
                title="Zoom in"
                className="rounded p-1 hover:bg-white hover:text-[#111316]"
              >
                <Plus className="h-3.5 w-3.5" />
              </button>
            </div>
            {zoomPercent !== 100 && (
              <button
                type="button"
                onClick={resetView}
                title="Reset pan and zoom"
                className="rounded-lg border border-[#E2E4E9] bg-[#F4F5F6] p-1.5 text-[#5B616E] hover:bg-white hover:text-[#111316]"
              >
                <RotateCcw className="h-3.5 w-3.5" />
              </button>
            )}
            <button
              type="button"
              onClick={toggleFullscreen}
              title="Toggle fullscreen"
              className="rounded-lg border border-[#E2E4E9] bg-[#F4F5F6] p-1.5 text-[#5B616E] hover:bg-white hover:text-[#111316]"
            >
              {isFullscreen ? <Minimize2 className="h-3.5 w-3.5" /> : <Maximize2 className="h-3.5 w-3.5" />}
            </button>
          </div>
        </div>
      </div>

      {/* Interactive Pan/Zoom Architectural CAD Viewport (All 15 Floors) */}
      <div
        className={`relative overflow-hidden rounded-xl border border-[#E2E4E9] bg-[#FAFBFD] ${
          isFullscreen ? "flex-1" : "h-[336px]"
        } ${dragging ? "cursor-grabbing" : "cursor-grab"}`}
        onPointerDown={(e) => {
          if ((e.target as HTMLElement).closest("[role='button']")) return;
          setDragging(true);
          dragOriginRef.current = { x: e.clientX - pan.x, y: e.clientY - pan.y };
        }}
        onPointerMove={(e) => {
          if (!dragging) return;
          setPan({
            x: e.clientX - dragOriginRef.current.x,
            y: e.clientY - dragOriginRef.current.y,
          });
        }}
        onPointerUp={() => setDragging(false)}
        onPointerLeave={() => setDragging(false)}
      >
        <div
          className="h-full w-full transition-transform duration-150 ease-out"
          style={{
            transform: `translate(${pan.x}px, ${pan.y}px) scale(${zoomPercent / 100})`,
            transformOrigin: "center center",
          }}
        >
          <FloorCadBlueprint
            floorCode={selectedFloorCode}
            floorSnapshot={floorSnapshot}
            zones={zones}
            points={points}
            alarms={alarms}
            selectedZoneId={selectedZoneId}
            selectedEquipId={selectedEquipId}
            onSelectZone={onSelectZone}
            onSelectEquip={onSelectEquip}
          />
        </div>
      </div>
    </section>
  );
};
