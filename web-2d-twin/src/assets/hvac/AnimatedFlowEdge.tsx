import React from "react";
import { BaseEdge, EdgeLabelRenderer, getSmoothStepPath, type EdgeProps } from "@xyflow/react";

export interface HvacFlowEdgeData extends Record<string, unknown> {
  kind: "chws" | "chwr" | "supply_air";
  label?: string;
  active?: boolean;
  labelOffsetY?: number;
}

export const AnimatedFlowEdge: React.FC<EdgeProps> = ({
  id,
  sourceX,
  sourceY,
  targetX,
  targetY,
  sourcePosition,
  targetPosition,
  data,
}) => {
  const edgeData = (data || {}) as HvacFlowEdgeData;
  const kind = edgeData.kind || "chws";
  const isActive = edgeData.active !== false;

  const [edgePath, labelX, labelY] = getSmoothStepPath({
    sourceX,
    sourceY,
    targetX,
    targetY,
    sourcePosition,
    targetPosition,
    borderRadius: 12,
  });

  const baseStroke =
    kind === "supply_air" ? "#7DD3FC" : kind === "chws" ? "#2563EB" : "#3B82F6";
  const flowDashStroke =
    kind === "supply_air" ? "#0284C7" : kind === "chws" ? "#DBEAFE" : "#BFDBFE";
  const baseWidth = kind === "supply_air" ? 10 : 6;

  return (
    <>
      {/* Outer pipe / duct casing */}
      <BaseEdge
        id={id}
        path={edgePath}
        style={{
          stroke: baseStroke,
          strokeWidth: baseWidth,
          strokeLinecap: "round",
          strokeLinejoin: "round",
          opacity: isActive ? 0.95 : 0.4,
        }}
      />
      {/* Animated directional dashed stream */}
      {isActive && (
        <path
          d={edgePath}
          fill="none"
          stroke={flowDashStroke}
          strokeWidth={kind === "supply_air" ? 3 : 2.2}
          strokeDasharray="8 10"
          strokeLinecap="round"
          className={kind === "chwr" ? "animate-pipe-reverse" : "animate-pipe-forward"}
        />
      )}
      {edgeData.label && (
        <EdgeLabelRenderer>
          <div
            style={{
              position: "absolute",
              transform: `translate(-50%, -50%) translate(${labelX}px, ${labelY + (edgeData.labelOffsetY ?? 0)}px)`,
              pointerEvents: "none",
            }}
            className="rounded-md border border-slate-200/90 bg-white/95 px-2 py-0.5 text-[11px] font-semibold text-slate-700 shadow-sm tabular-nums"
          >
            {edgeData.label}
          </div>
        </EdgeLabelRenderer>
      )}
    </>
  );
};
