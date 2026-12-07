import {
  Bar, BarChart, CartesianGrid, Cell, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from "recharts";
import { AXIS, GRID, TOOLTIP_STYLE } from "./chartColors.js";
import { RISK_COLORS } from "./riskColors.js";

export default function RiskBarChart({ devices }) {
  if (!devices) return <div className="empty">Loading…</div>;
  if (devices.length === 0) return <div className="empty">No devices yet.</div>;

  const rows = devices.map((d) => ({ name: d.deviceId, risk: d.risk, category: d.category }));
  return (
    <div className="chart-box">
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={rows} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
          <CartesianGrid stroke={GRID} vertical={false} />
          <XAxis dataKey="name" interval={0} tick={{ fill: AXIS, fontSize: 11 }} tickLine={false} axisLine={{ stroke: GRID }} />
          <YAxis domain={[0, 100]} ticks={[0, 25, 50, 75, 100]} tick={{ fill: AXIS, fontSize: 11 }} tickLine={false} axisLine={false} width={34} />
          <Tooltip
            contentStyle={TOOLTIP_STYLE}
            cursor={{ fill: "#f1f5f9" }}
            formatter={(v, _n, item) => [`${Number(v).toFixed(1)}% (${item.payload.category})`, "Risk"]}
          />
          <ReferenceLine y={25} stroke="#cbd5e1" strokeDasharray="4 4" />
          <ReferenceLine y={50} stroke="#cbd5e1" strokeDasharray="4 4" />
          <ReferenceLine y={75} stroke="#cbd5e1" strokeDasharray="4 4" />
          <Bar dataKey="risk" maxBarSize={48} isAnimationActive={false}>
            {rows.map((r) => (
              <Cell key={r.name} fill={RISK_COLORS[r.category]} />
            ))}
          </Bar>
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}