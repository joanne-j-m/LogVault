import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from "recharts";
import { SEVERITIES, SEVERITY_COLORS, TOOLTIP_STYLE } from "./chartColors.js";

export default function SeverityChart({ counts }) {
  const total = SEVERITIES.reduce((n, s) => n + ((counts && counts[s]) || 0), 0);
  if (!counts || total === 0) return <div className="empty">No logs received yet.</div>;

  const data = SEVERITIES.map((s) => ({ name: s, value: counts[s] || 0 }));

  return (
    <div>
      <div className="donut">
        <ResponsiveContainer width="100%" height="100%">
          <PieChart>
            <Pie
              data={data}
              dataKey="value"
              nameKey="name"
              innerRadius={58}
              outerRadius={84}
              paddingAngle={2}
              stroke="#ffffff"
              strokeWidth={2}
              isAnimationActive={false}
            >
              {data.map((d) => (
                <Cell key={d.name} fill={SEVERITY_COLORS[d.name]} />
              ))}
            </Pie>
            <Tooltip contentStyle={TOOLTIP_STYLE} />
          </PieChart>
        </ResponsiveContainer>
        <div className="donut-center">
          <div className="donut-total">{total}</div>
          <div className="donut-label">total logs</div>
        </div>
      </div>

      <ul className="legend-list">
        {data.map((d) => (
          <li key={d.name}>
            <span className="swatch" style={{ background: SEVERITY_COLORS[d.name] }} />
            <span className="legend-name">{d.name}</span>
            <span className="legend-count">{d.value}</span>
            <span className="legend-pct muted">{((d.value / total) * 100).toFixed(0)}%</span>
          </li>
        ))}
      </ul>
    </div>
  );
}