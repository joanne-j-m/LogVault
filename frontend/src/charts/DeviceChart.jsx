import {
  Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from "recharts";
import { AXIS, GRID, SEVERITIES, SEVERITY_COLORS, TOOLTIP_STYLE } from "./chartColors.js";

export default function DeviceChart({ devices }) {
  if (!devices) return <div className="empty">Loading…</div>;
  const rows = devices
    .filter((d) => d.totalLogs > 0)
    .map((d) => ({ name: d.deviceId, ...d.severityCounts }));
  if (rows.length === 0) return <div className="empty">No device has sent logs yet.</div>;

  return (
    <div className="chart-box">
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={rows} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
          <CartesianGrid stroke={GRID} vertical={false} />
          <XAxis
            dataKey="name"
            interval={0}
            tick={{ fill: AXIS, fontSize: 11 }}
            tickLine={false}
            axisLine={{ stroke: GRID }}
          />
          <YAxis
            allowDecimals={false}
            tick={{ fill: AXIS, fontSize: 11 }}
            tickLine={false}
            axisLine={false}
            width={34}
          />
          <Tooltip contentStyle={TOOLTIP_STYLE} cursor={{ fill: "#f1f5f9" }} />
          <Legend iconType="square" iconSize={9} wrapperStyle={{ fontSize: 12 }} />
          {SEVERITIES.map((s) => (
            <Bar
              key={s}
              dataKey={s}
              stackId="dev"
              fill={SEVERITY_COLORS[s]}
              maxBarSize={44}
              isAnimationActive={false}
            />
          ))}
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}