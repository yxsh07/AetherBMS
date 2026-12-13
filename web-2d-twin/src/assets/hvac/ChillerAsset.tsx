import React from "react";

interface ChillerAssetProps {
  state: string;
  hasP8?: boolean;
  className?: string;
}

/**
 * Custom illustrated Air-Cooled Chiller SVG matching media_1796869565172_7c378b15.jpg.
 */
export const ChillerAsset: React.FC<ChillerAssetProps> = ({ state, hasP8, className = "w-36 h-20" }) => {
  const isFault = state.toLowerCase() === "fault" || state.toLowerCase() === "alarm";
  const accent = isFault ? "#DC2626" : hasP8 ? "#4F46E5" : "#4A78B8";
  const shellDark = isFault ? "#7F1D1D" : "#35537E";
  const shellLight = isFault ? "#FECACA" : "#C9DBF2";

  return (
    <svg viewBox="0 0 210 112" className={className} fill="none" aria-label="CH-01 Air-Cooled Chiller">
      <defs>
        <linearGradient id="chillerBarrel" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#94B5DF" />
          <stop offset="42%" stopColor="#DCE8F8" />
          <stop offset="100%" stopColor="#5D82B5" />
        </linearGradient>
        <linearGradient id="chillerPanel" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#E6EFFB" />
          <stop offset="100%" stopColor="#9AB6DA" />
        </linearGradient>
      </defs>

      {/* Mounting skid */}
      <rect x="14" y="94" width="182" height="7" rx="2.5" fill="#475569" />
      <rect x="26" y="88" width="16" height="8" rx="1.5" fill="#64748B" />
      <rect x="168" y="88" width="16" height="8" rx="1.5" fill="#64748B" />

      {/* Main horizontal evaporator/condenser barrel */}
      <rect x="22" y="42" width="144" height="46" rx="14" fill="url(#chillerBarrel)" stroke={shellDark} strokeWidth="2.2" />
      <ellipse cx="32" cy="65" rx="9" ry="22" fill={shellLight} stroke={shellDark} strokeWidth="1.8" />
      <ellipse cx="156" cy="65" rx="9" ry="22" fill="#7CA0CE" stroke={shellDark} strokeWidth="1.8" />

      {/* Top twin compressor heads + suction piping */}
      <rect x="44" y="18" width="28" height="24" rx="4" fill="url(#chillerPanel)" stroke={shellDark} strokeWidth="1.8" />
      <rect x="88" y="18" width="28" height="24" rx="4" fill="url(#chillerPanel)" stroke={shellDark} strokeWidth="1.8" />
      <rect x="52" y="12" width="12" height="8" rx="2" fill={accent} />
      <rect x="96" y="12" width="12" height="8" rx="2" fill={accent} />
      <path d="M58 18 V32 H132 V42" stroke={shellDark} strokeWidth="4" strokeLinecap="round" strokeLinejoin="round" />
      <path d="M102 18 V32" stroke={shellDark} strokeWidth="4" strokeLinecap="round" />

      {/* Barrel reinforcement bands & sight gauge */}
      <line x1="72" y1="42" x2="72" y2="88" stroke={shellDark} strokeWidth="1.6" strokeOpacity="0.6" />
      <line x1="120" y1="42" x2="120" y2="88" stroke={shellDark} strokeWidth="1.6" strokeOpacity="0.6" />
      <rect x="84" y="54" width="26" height="14" rx="3" fill="#0F172A" fillOpacity="0.82" stroke={accent} strokeWidth="1.2" />
      <circle cx="91" cy="61" r="2.5" fill={isFault ? "#F87171" : "#34D399"} />
      <rect x="97" y="59" width="9" height="4" rx="1" fill="#60A5FA" />

      {/* Side control cabinet + right header stubs */}
      <rect x="162" y="34" width="32" height="54" rx="4" fill="url(#chillerPanel)" stroke={shellDark} strokeWidth="2" />
      <rect x="168" y="42" width="20" height="14" rx="2" fill="#1E293B" />
      <circle cx="174" cy="66" r="2.5" fill={isFault ? "#EF4444" : "#22C55E"} />
      <circle cx="182" cy="66" r="2.5" fill="#3B82F6" />

      {/* CHWS / CHWR Nozzle flanges */}
      <rect x="194" y="47" width="12" height="10" rx="2" fill="#2563EB" stroke="#1E3A8A" strokeWidth="1.5" />
      <rect x="194" y="69" width="12" height="10" rx="2" fill="#3B82F6" stroke="#1E3A8A" strokeWidth="1.5" />
    </svg>
  );
};
