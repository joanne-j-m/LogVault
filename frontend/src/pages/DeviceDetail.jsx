import { ArrowLeft } from "lucide-react";
import { api } from "../services/api.js";
import { usePolling } from "../hooks/usePolling.js";
import { formatDuration } from "../utils/format.js";
import StatCard from "../components/StatCard.jsx";
import RecentAlerts from "../components/RecentAlerts.jsx";
import ActivityFeed from "../components/ActivityFeed.jsx";
import ActivityChart from "../charts/ActivityChart.jsx";
import SeverityChart from "../charts/SeverityChart.jsx";

export default function DeviceDetail({ id, onBack }) {
  // Both calls go to the Java backend every 2 seconds
  const dev = usePolling(() => api.device(id), 2000);
  const timeline = usePolling(() => api.timeline({ minutes: 5, bucket: 10, device: id }), 2000);

  const back = (
    <button className="back-link" onClick={onBack}>
      <ArrowLeft size={15} /> All devices
    </button>
  );

  if (!dev.data) {
    return (
      <div className="stack">
        {back}
        <div className="card empty">
          {dev.error ? `Could not load ${id}: ${dev.error}` : "Loading…"}
        </div>
      </div>
    );
  }

  const d = dev.data;
  const connected = d.status === "CONNECTED";

  return (
    <div className="stack">
      {back}

      <div className="card">
        <div className="detail-head">
          <div>
            <div className="detail-title">
              <h2>{d.deviceId}</h2>
              <span className={"badge " + (connected ? "badge-ok" : "badge-neutral")}>
                {connected ? "Connected" : "Disconnected"}
              </span>
            </div>
            <div className="detail-meta">
              IP {d.ip || "unknown"}
              {d.connectedSince && ` · last connected ${d.connectedSince}`}
            </div>
          </div>
          <span className={"badge badge-" + d.riskCategory}>{d.riskCategory} risk</span>
        </div>
      </div>

      <div className="grid detail-stats">
        <StatCard
          label="Connection status"
          value={connected ? "Online" : "Offline"}
          valueClass={connected ? "risk-Low" : ""}
          note={connected ? "Live TCP connection" : "No active socket"}
        />
        <StatCard
          label={connected ? "Connected for" : "Last session length"}
          value={formatDuration(d.durationSeconds)}
          note={d.connectedSince ? `Since ${d.connectedSince.slice(11)}` : "Never connected"}
        />
        <StatCard label="Logs sent" value={d.totalLogs} note="Received by the server" />
        <StatCard
          label="Device risk"
          value={d.risk.toFixed(1) + "%"}
          valueClass={"risk-" + d.riskCategory}
          note={d.riskCategory + " risk"}
        >
          <div className="meter">
            <div
              className={"meter-fill " + d.riskCategory}
              style={{ width: Math.min(100, Math.max(0, d.risk)) + "%" }}
            />
          </div>
        </StatCard>
      </div>

      <div className="grid row-main">
        <div className="card">
          <div className="card-head">
            <h2>Log frequency</h2>
            <span className="muted">Last 5 minutes · 10 s intervals</span>
          </div>
          <ActivityChart points={timeline.data && timeline.data.points} />
        </div>
        <div className="card">
          <div className="card-head">
            <h2>Severity distribution</h2>
          </div>
          <SeverityChart counts={d.severityCounts} />
        </div>
      </div>

      <div className="grid row-half">
        <div className="card">
          <div className="card-head">
            <h2>Recent events</h2>
            <span className="muted">Latest 20</span>
          </div>
          <ActivityFeed logs={d.recentLogs} />
        </div>
        <div className="card">
          <div className="card-head">
            <h2>Recent alerts</h2>
            <span className="muted">Latest 10</span>
          </div>
          <RecentAlerts alerts={d.recentAlerts} />
        </div>
      </div>
    </div>
  );
}