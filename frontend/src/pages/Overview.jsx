import "./overview.css";
import { api } from "../services/api.js";
import { usePolling } from "../hooks/usePolling.js";
import StatCard from "../components/StatCard.jsx";
import RecentAlerts from "../components/RecentAlerts.jsx";
import ActivityFeed from "../components/ActivityFeed.jsx";
import ActivityChart from "../charts/ActivityChart.jsx";
import SeverityChart from "../charts/SeverityChart.jsx";
import DeviceChart from "../charts/DeviceChart.jsx";
import { SEVERITY_COLORS } from "../charts/chartColors.js";

export default function Overview({ stats }) {
  // Each call below is a real request to the Java backend, repeated every 2 seconds
  const timeline = usePolling(() => api.timeline({ minutes: 5, bucket: 10 }), 2000);
  const devices = usePolling(api.devices, 2000);
  const alerts = usePolling(() => api.alerts(6), 2000);
  const logs = usePolling(() => api.logs({ limit: 12 }), 2000);

  if (!stats) return <div className="card muted">Connecting to the backend…</div>;

  const sev = stats.severityCounts;
  const total = stats.totalLogs;
  const pct = (n) => (total > 0 ? `${((n / total) * 100).toFixed(0)}% of all logs` : "No logs yet");

  return (
    <div className="stack">
      {/* Row 1: devices, logs, network risk */}
      <div className="grid stats-5">
        <StatCard label="Total devices" value={stats.totalDevices} note="Seen by the server" />
        <StatCard label="Connected" value={stats.connectedDevices} note="Live TCP connections" />
        <StatCard label="Disconnected" value={stats.disconnectedDevices} note="Previously connected" />
        <StatCard label="Logs collected" value={stats.totalLogs} note={`${stats.invalidRecords} invalid rejected`} />
        <StatCard
          label="Network risk"
          value={stats.overallRisk.toFixed(1) + "%"}
          valueClass={"risk-" + stats.overallRiskCategory}
          note={stats.overallRiskCategory + " risk"}
        >
          <div className="meter">
            <div
              className={"meter-fill " + stats.overallRiskCategory}
              style={{ width: Math.min(100, Math.max(0, stats.overallRisk)) + "%" }}
            />
          </div>
        </StatCard>
      </div>

      {/* Row 2: severity counts */}
      <div className="grid stats-4">
        <StatCard label="Info" marker={SEVERITY_COLORS.INFO} value={sev.INFO} note={pct(sev.INFO)} />
        <StatCard label="Warning" marker={SEVERITY_COLORS.WARNING} value={sev.WARNING} note={pct(sev.WARNING)} />
        <StatCard label="Error" marker={SEVERITY_COLORS.ERROR} value={sev.ERROR} note={pct(sev.ERROR)} />
        <StatCard label="Critical" marker={SEVERITY_COLORS.CRITICAL} value={sev.CRITICAL} note={pct(sev.CRITICAL)} />
      </div>

      {/* Row 3: activity over time + severity donut */}
      <div className="grid row-main">
        <div className="card">
          <div className="card-head">
            <h2>Log activity</h2>
            <span className="muted">Last 5 minutes · 10 s intervals</span>
          </div>
          <ActivityChart points={timeline.data && timeline.data.points} />
        </div>
        <div className="card">
          <div className="card-head">
            <h2>Severity distribution</h2>
          </div>
          <SeverityChart counts={sev} />
        </div>
      </div>

      {/* Row 4: device comparison + recent alerts */}
      <div className="grid row-half">
        <div className="card">
          <div className="card-head">
            <h2>Logs by device</h2>
            <span className="muted">Stacked by severity</span>
          </div>
          <DeviceChart devices={devices.data} />
        </div>
        <div className="card">
          <div className="card-head">
            <h2>Recent alerts</h2>
            <span className="muted">{stats.totalAlerts} total</span>
          </div>
          <RecentAlerts alerts={alerts.data && alerts.data.alerts} />
        </div>
      </div>

      {/* Row 5: live feed */}
      <div className="card">
        <div className="card-head">
          <h2>Live activity</h2>
          <span className="live-tag">
            <span className="dot ok" /> Receiving from backend
          </span>
        </div>
        <ActivityFeed logs={logs.data && logs.data.logs} />
      </div>
    </div>
  );
}