import React from "react";

interface VavDamperAssetProps {
  damperPercent: number;
  isBreached?: boolean;
  className?: string;
}

/**
 * Compact VAV Box + Rotating Damper Actuator SVG matching media_1796869565172_7c378b15.jpg.
 */
export const VavDamperAsset: React.FC<VavDamperAssetProps> = ({
  damperPercent,
  isBreached = false,
  className = "w-8 h-8",
}) => {
  const clamped = Math.max(0, Math.min(100, damperPercent));
  // 0% = nearly closed horizontal, 100% = open vertical
  const angle = -75 + (clamped / 100) * 75;
  const stroke = isBreached ? "#DC2626" : "#475569";

  return (
    <svg viewBox="0 0 40 40" className={className} fill="none" aria-label={`VAV Damper ${clamped}%`}>
      {/* Duct collar top */}
      <rect x="11" y="2" width="18" height="6" rx="1.5" fill="#BAE6FD" stroke={stroke} strokeWidth="1.5" />
      {/* VAV Housing */}
      <rect x="7" y="8" width="26" height="24" rx="4" fill="#F1F5F9" stroke={stroke} strokeWidth="1.8" />
      {/* Circular damper airway */}
      <circle cx="20" cy="20" r="8" fill="#E0F2FE" stroke="#0284C7" strokeWidth="1.3" />
      {/* Damper vane rotating with live % */}
      <line
        x1="20"
        y1="13"
        x2="20"
        y2="27"
        stroke={isBreached ? "#DC2626" : "#0F172A"}
        strokeWidth="2.4"
        strokeLinecap="round"
        transform={`rotate(${angle} 20 20)`}
      />
      <circle cx="20" cy="20" r="2" fill={stroke} />
      {/* Bottom outlet */}
      <rect x="12" y="32" width="16" height="6" rx="1.5" fill="#BAE6FD" stroke={stroke} strokeWidth="1.5" />
    </svg>
  );
};
