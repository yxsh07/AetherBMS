import React from "react";

interface MainAhuAssetProps {
  state: string;
  hasP8?: boolean;
  className?: string;
}

/**
 * Custom isometric Modular Main AHU SVG matching media_1796869565172_7c378b15.jpg.
 */
export const MainAhuAsset: React.FC<MainAhuAssetProps> = ({ state, hasP8, className = "w-40 h-20" }) => {
  const isFault = state.toLowerCase() === "fault" || state.toLowerCase() === "alarm";
  const borderColor = isFault ? "#991B1B" : hasP8 ? "#4338CA" : "#475569";

  return (
    <svg viewBox="0 0 220 112" className={className} fill="none" aria-label="AHU-01 Main AHU">
      <defs>
        <linearGradient id="ahuFront" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#F1F5F9" />
          <stop offset="100%" stopColor="#CBD5E1" />
        </linearGradient>
        <linearGradient id="ahuSide" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#CBD5E1" />
          <stop offset="100%" stopColor="#94A3B8" />
        </linearGradient>
      </defs>

      {/* Base rails */}
      <rect x="14" y="88" width="184" height="8" rx="2" fill="#475569" />

      {/* Isometric Roof & Side Face */}
      <polygon points="18,28 42,16 196,16 176,28" fill="#E2E8F0" stroke={borderColor} strokeWidth="1.8" />
      <polygon points="176,28 196,16 196,76 176,88" fill="url(#ahuSide)" stroke={borderColor} strokeWidth="1.8" />

      {/* Main Front Cabinet */}
      <rect x="18" y="28" width="158" height="60" rx="3" fill="url(#ahuFront)" stroke={borderColor} strokeWidth="2" />

      {/* 4 Modular Section Doors (Intake/Filter/Coil/Fan) */}
      {[24, 62, 100, 138].map((x, idx) => (
        <g key={x}>
          <rect x={x} y="34" width="32" height="48" rx="2" fill="#F8FAFC" stroke="#64748B" strokeWidth="1.4" />
          {/* Door handle latch */}
          <rect x={x + 25} y="54" width="3" height="8" rx="1" fill="#334155" />
          {/* Viewport windows on filter & coil bays */}
          {(idx === 1 || idx === 2) && (
            <rect x={x + 7} y="41" width="16" height="12" rx="2" fill="#93C5FD" fillOpacity="0.45" stroke="#475569" strokeWidth="1.2" />
          )}
          {/* Fan scroll symbol inside bay 4 */}
          {idx === 3 && (
            <g>
              <circle cx={x + 15} cy="56" r="10" fill="#E0F2FE" stroke="#0284C7" strokeWidth="1.5" />
              <circle cx={x + 15} cy="56" r="3" fill="#0369A1" />
            </g>
          )}
        </g>
      ))}

      {/* Chilled Water Coil Side Pipe Stubs */}
      <rect x="8" y="42" width="10" height="8" rx="1.5" fill="#2563EB" stroke="#1E3A8A" strokeWidth="1.4" />
      <rect x="8" y="64" width="10" height="8" rx="1.5" fill="#3B82F6" stroke="#1E3A8A" strokeWidth="1.4" />

      {/* Supply Duct Discharge Collar */}
      <rect x="196" y="42" width="14" height="26" rx="2" fill="#7DD3FC" stroke="#0284C7" strokeWidth="1.8" />
    </svg>
  );
};
