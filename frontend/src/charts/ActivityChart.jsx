import {
  Area, AreaChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from "recharts";
import { AXIS, GRID, SEVERITIES, SEVERITY_COLORS, TOOLTIP_STYLE } from "./chartColors.js";

export default function ActivityChart({ points }) {
  if (!points) return <div className="empty">Loading…</div>;
  if (!points.some((p) => p.total > 0)) {
    return <div className="empty">No log activity in the last 5 minutes.</div>;
  }
  return (
    <div className="chart-box">
      <ResponsiveContainer width="100%" height="100%">
        <AreaChart data={points} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
          <CartesianGrid stroke={GRID} vertical={false} />
          <XAxis
            dataKey="time"
            tick={{ fill: AXIS, fontSize: 11 }}
            tickLine={false}
            axisLine={{ stroke: GRID }}
            minTickGap={36}
          />
          <YAxis
            allowDecimals={false}
            tick={{ fill: AXIS, fontSize: 11 }}
            tickLine={false}
            axisLine={false}
            width={34}
          />
          <Tooltip contentStyle={TOOLTIP_STYLE} />
          <Legend iconType="square" iconSize={9} wrapperStyle={{ fontSize: 12 }} />
          {SEVERITIES.map((s) => (
            <Area
              key={s}
              type="monotone"
              dataKey={s}
              stackId="logs"
              stroke={SEVERITY_COLORS[s]}
              fill={SEVERITY_COLORS[s]}
              fillOpacity={0.35}
              strokeWidth={1.5}
              isAnimationActive={false}
            />
          ))}
        </AreaChart>
      </ResponsiveContainer>
    </div>
  );
}