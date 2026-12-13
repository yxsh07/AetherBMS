import React from "react";

interface PrimaryPumpAssetProps {
  state: string;
  hasP8?: boolean;
  className?: string;
}

/**
 * Custom illustrated Blue Centrifugal Primary CHW Pump + Motor SVG matching media_1796869565172_7c378b15.jpg.
 */
export const PrimaryPumpAsset: React.FC<PrimaryPumpAssetProps> = ({ state, hasP8, className = "w-28 h-20" }) => {
  const isFault = state.toLowerCase() === "fault" || state.toLowerCase() === "alarm";
  const shellStroke = isFault ? "#991B1B" : "#1E3A8A";
  const motorHighlight = isFault ? "#FCA5A5" : hasP8 ? "#818CF8" : "#60A5FA";

  return (
    <svg viewBox="0 0 160 100" className={className} fill="none" aria-label="CHWP-01 Primary Pump">
      <defs>
        <linearGradient id="pumpMotor" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={motorHighlight} />
          <stop offset="45%" stopColor="#2563EB" />
          <stop offset="100%" stopColor="#1E3A8A" />
        </linearGradient>
        <radialGradient id="pumpVolute" cx="45%" cy="40%" r="60%">
          <stop offset="0%" stopColor="#93C5FD" />
          <stop offset="65%" stopColor="#2563EB" />
          <stop offset="100%" stopColor="#1D4ED8" />
        </radialGradient>
      </defs>

      {/* Baseplate */}
      <rect x="14" y="82" width="132" height="8" rx="3" fill="#475569" />
      <rect x="26" y="74" width="14" height="9" fill="#334155" />
      <rect x="64" y="74" width="14" height="9" fill="#334155" />
      <rect x="108" y="72" width="20" height="11" fill="#334155" />

      {/* TEFC Ribbed Electric Motor */}
      <rect x="20" y="34" width="58" height="40" rx="6" fill="url(#pumpMotor)" stroke={shellStroke} strokeWidth="2" />
      {/* Cooling fins */}
      {[40, 47, 54, 61, 68].map((y) => (
        <line key={y} x1="25" y1={y} x2="73" y2={y} stroke="#BFDBFE" strokeOpacity="0.55" strokeWidth="1.4" />
      ))}
      {/* Terminal box on top of motor */}
      <rect x="38" y="21" width="22" height="13" rx="2.5" fill="#3B82F6" stroke={shellStroke} strokeWidth="1.8" />

      {/* Drive shaft & coupling guard */}
      <rect x="78" y="48" width="18" height="13" rx="2" fill="#64748B" stroke="#334155" strokeWidth="1.5" />

      {/* Top discharge flange */}
      <rect x="110" y="16" width="16" height="16" rx="2" fill="#2563EB" stroke={shellStroke} strokeWidth="1.8" />
      <rect x="106" y="12" width="24" height="5" rx="1.5" fill="#1E40AF" />

      {/* Centrifugal Volute Casing */}
      <circle cx="118" cy="54" r="24" fill="url(#pumpVolute)" stroke={shellStroke} strokeWidth="2.2" />
      <circle cx="118" cy="54" r="10" fill="#DBEAFE" stroke={shellStroke} strokeWidth="1.8" />
      <circle cx="118" cy="54" r="3.5" fill={isFault ? "#DC2626" : "#1E3A8A"} />

      {/* Right suction flange */}
      <rect x="140" y="47" width="10" height="14" rx="2" fill="#3B82F6" stroke={shellStroke} strokeWidth="1.6" />
    </svg>
  );
};
