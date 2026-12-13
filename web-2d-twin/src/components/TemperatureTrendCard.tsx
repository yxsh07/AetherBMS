import React, { useEffect, useMemo, useRef } from "react";
import * as echarts from "echarts";
import { TREND_POINT_OPTIONS } from "../hooks/useBmsTwin";
import type { ClinicalZoneDto, TrendSampleDto } from "../types/bms";

interface TemperatureTrendCardProps {
  selectedFloorCode: string;
  zones: ClinicalZoneDto[];
  selectedPointId: string;
  onSelectPointId: (pointId: string) => void;
  samples: TrendSampleDto[];
  unit: string;
  liveTempFallback?: number;
}

export const TemperatureTrendCard: React.FC<TemperatureTrendCardProps> = ({
  selectedFloorCode,
  zones,
  selectedPointId,
  onSelectPointId,
  samples,
  unit,
  liveTempFallback,
}) => {
  const options = useMemo(() => {
    if (selectedFloorCode === "1F") return [...TREND_POINT_OPTIONS];
    const dyn: Array<{ id: string; label: string }> = zones.map((z) => ({
      id: `${z.id}.temp`,
      label: z.name,
    }));
    if (selectedFloorCode !== "PLANT") {
      dyn.push({ id: `ahu_${selectedFloorCode.toLowerCase()}.sup_air_temp`, label: `${selectedFloorCode} AHU SAT` });
      dyn.push({ id: `${selectedFloorCode}.power_kw`, label: `${selectedFloorCode} Power (kW)` });
    } else {
      dyn.push({ id: "ch01.chws_temp", label: "CH-01 CHWS Temp" });
      dyn.push({ id: "ch02.chws_temp", label: "CH-02 CHWS Temp" });
      dyn.push({ id: "PLANT.power_kw", label: "Total Plant Power (kW)" });
    }
    return dyn;
  }, [selectedFloorCode, zones]);
  const chartElRef = useRef<HTMLDivElement | null>(null);
  const instanceRef = useRef<echarts.ECharts | null>(null);

  const latestVal =
    samples.length > 0
      ? samples[samples.length - 1].value
      : typeof liveTempFallback === "number"
        ? liveTempFallback
        : 22.0;

  useEffect(() => {
    if (!chartElRef.current) return;
    const chart = echarts.init(chartElRef.current);
    instanceRef.current = chart;
    const ro = new ResizeObserver(() => chart.resize());
    ro.observe(chartElRef.current);
    return () => {
      ro.disconnect();
      chart.dispose();
      instanceRef.current = null;
    };
  }, []);

  useEffect(() => {
    const chart = instanceRef.current;
    if (!chart) return;

    const effectiveSamples =
      samples.length > 1
        ? samples
        : [
            { timestamp_iso: new Date(Date.now() - 180000).toISOString(), value: latestVal },
            { timestamp_iso: new Date().toISOString(), value: latestVal },
          ];

    const labels = effectiveSamples.map((s) => {
      const dt = new Date(s.timestamp_iso);
      return Number.isNaN(dt.getTime())
        ? s.timestamp_iso
        : dt.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
    });
    const values = effectiveSamples.map((s) => Number(s.value.toFixed(2)));
    const minVal = Math.floor(Math.min(...values) - 1);
    const maxVal = Math.ceil(Math.max(...values) + 1);

    chart.setOption({
      animationDuration: 350,
      grid: { top: 18, right: 14, bottom: 24, left: 38 },
      tooltip: {
        trigger: "axis",
        backgroundColor: "#0F172A",
        borderColor: "#334155",
        borderWidth: 1,
        textStyle: { color: "#F8FAFC", fontSize: 12, fontWeight: 600 },
        formatter: (params: unknown) => {
          const arr = Array.isArray(params) ? params : [params];
          const first = arr[0] as { name?: string; value?: number } | undefined;
          if (!first) return "";
          return `${first.name ?? ""}<br/><strong>${first.value ?? ""}${unit}</strong>`;
        },
      },
      xAxis: {
        type: "category",
        boundaryGap: false,
        data: labels,
        axisLine: { show: false },
        axisTick: { show: false },
        axisLabel: { color: "#64748B", fontSize: 11, hideOverlap: true },
      },
      yAxis: {
        type: "value",
        min: minVal,
        max: maxVal,
        splitNumber: 3,
        axisLabel: {
          color: "#64748B",
          fontSize: 11,
          formatter: `{value}${unit}`,
        },
        splitLine: { lineStyle: { color: "#F1F5F9" } },
      },
      series: [
        {
          type: "line",
          smooth: 0.35,
          showSymbol: false,
          symbolSize: 7,
          data: values,
          lineStyle: { color: "#2563EB", width: 2.2 },
          itemStyle: { color: "#2563EB" },
          areaStyle: {
            color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
              { offset: 0, color: "rgba(37, 99, 235, 0.14)" },
              { offset: 1, color: "rgba(37, 99, 235, 0.01)" },
            ]),
          },
          markPoint: {
            symbol: "circle",
            symbolSize: 7,
            itemStyle: { color: "#2563EB", borderColor: "#FFFFFF", borderWidth: 2 },
            data: [{ coord: [labels.length - 1, values[values.length - 1]] }],
          },
        },
      ],
    });
  }, [samples, unit, latestVal]);

  return (
    <section className="rounded-2xl border border-[#E2E4E9] bg-white p-4 shadow-card">
      <div className="mb-1 flex items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <h2 className="text-[15px] font-semibold text-[#111316]">Temperature trend</h2>
          <span className="rounded bg-[#111316] px-2 py-0.5 font-mono text-[11px] font-medium text-white tabular-nums">
            {latestVal.toFixed(1)}
            {unit}
          </span>
        </div>

        <select
          aria-label="Select Trend Point"
          value={selectedPointId}
          onChange={(e) => onSelectPointId(e.target.value)}
          className="rounded-lg border border-[#E2E4E9] bg-[#F4F5F6] px-2 py-1 text-xs font-medium text-[#374151] outline-none focus:border-[#2563EB]"
        >
          {options.map((opt) => (
            <option key={opt.id} value={opt.id}>
              {opt.label}
            </option>
          ))}
        </select>
      </div>

      <div ref={chartElRef} className="h-[132px] w-full" />
    </section>
  );
};
