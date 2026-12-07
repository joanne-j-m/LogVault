import { RISK_COLORS } from "./riskColors.js";

// Semi-circular gauge. pathLength="100" lets the dash length equal the percentage.
export default function RiskGauge({ value, category }) {
  const v = Math.min(100, Math.max(0, value || 0));
  const color = RISK_COLORS[category] || RISK_COLORS.Low;
  const arc = "M 20 100 A 80 80 0 0 1 180 100";
  return (
    <div className="gauge">
      <svg viewBox="0 0 200 112" role="img" aria-label={`Network risk ${v.toFixed(1)} percent, ${category}`}>
        <path d={arc} pathLength="100" fill="none" stroke="#eef1f5" strokeWidth="16" />
        <path
          d={arc}
          pathLength="100"
          fill="none"
          stroke={color}
          strokeWidth="16"
          strokeDasharray={`${v} 100`}
          className="gauge-arc"
        />
      </svg>
      <div className="gauge-center">
        <div className="gauge-value" style={{ color }}>{v.toFixed(1)}%</div>
        <span className={"badge badge-" + category}>{category}</span>
      </div>
      <div className="gauge-scale"><span>0</span><span>100</span></div>
    </div>
  );
}