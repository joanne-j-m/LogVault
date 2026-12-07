import { useState } from "react";
import { Plug, Unplug, Play, Square, Trash2 } from "lucide-react";

const SPEEDS = [
  { ms: 2000, label: "Slow (2 s)" },
  { ms: 1000, label: "Normal (1 s)" },
  { ms: 500, label: "Fast (0.5 s)" },
  { ms: 200, label: "Very fast (0.2 s)" },
];

const QUICK = [
  { label: "Normal activity", scenario: "NORMAL", count: 10 },
  { label: "Warnings & errors", scenario: "ERRORS", count: 8 },
  { label: "Suspicious activity", scenario: "SUSPICIOUS", count: 8 },
];

const pretty = (s) => s.charAt(0) + s.slice(1).toLowerCase();

export default function DeviceCard({ device, server, scenarios, busy, onAction, onRemove }) {
  const [scenario, setScenario] = useState(device.scenario);
  const [delay, setDelay] = useState(
    SPEEDS.some((s) => s.ms === device.delayMs) ? device.delayMs : 1000
  );

  const id = device.deviceId;
  let statusLabel = "Offline";
  let statusClass = "badge-neutral";
  if (device.connected && device.simulating) {
    statusLabel = "Sending logs";
    statusClass = "badge-ok";
  } else if (device.connected) {
    statusLabel = "Connected";
    statusClass = "badge-INFO";
  }

  return (
    <div className="card sim-card">
      <div className="sim-head">
        <div>
          <div className="sim-id">{id}</div>
          <div className="sim-ip muted">{server && server.ip ? server.ip : "not connected yet"}</div>
        </div>
        <span className={"badge " + statusClass}>{statusLabel}</span>
      </div>

      <div className="sim-metrics">
        <div>
          <div className="stat-label">Risk</div>
          {server ? (
            <div className={"sim-metric risk-" + server.riskCategory}>
              {server.risk.toFixed(1)}%
            </div>
          ) : (
            <div className="sim-metric muted">–</div>
          )}
        </div>
        <div>
          <div className="stat-label">Sent (session)</div>
          <div className="sim-metric">{device.logsSent}</div>
        </div>
        <div>
          <div className="stat-label">Scenario</div>
          <div className="sim-metric sim-metric-sm">{pretty(device.scenario)}</div>
        </div>
      </div>

      {device.lastError && <div className="sim-error">{device.lastError}</div>}

      {/* connection */}
      <div className="sim-section">
        <div className="sim-section-title">Connection</div>
        {device.connected ? (
          <button className="btn btn-sm" disabled={busy} onClick={() => onAction(id, "disconnect")}>
            <Unplug size={14} /> Disconnect
          </button>
        ) : (
          <button className="btn btn-primary btn-sm" disabled={busy} onClick={() => onAction(id, "connect")}>
            <Plug size={14} /> Connect
          </button>
        )}
      </div>

      {/* continuous simulation */}
      <div className="sim-section">
        <div className="sim-section-title">Continuous simulation</div>
        <div className="sim-row">
          <select value={scenario} onChange={(e) => setScenario(e.target.value)} disabled={!device.connected}>
            {scenarios.map((s) => (
              <option key={s} value={s}>{pretty(s)}</option>
            ))}
          </select>
          <select value={delay} onChange={(e) => setDelay(Number(e.target.value))} disabled={!device.connected}>
            {SPEEDS.map((s) => (
              <option key={s.ms} value={s.ms}>{s.label}</option>
            ))}
          </select>
        </div>
        <div className="sim-row">
          <button
            className="btn btn-primary btn-sm"
            disabled={busy || !device.connected}
            onClick={() => onAction(id, "start", { scenario, delay })}
          >
            <Play size={14} /> {device.simulating ? "Apply changes" : "Start"}
          </button>
          <button
            className="btn btn-sm"
            disabled={busy || !device.simulating}
            onClick={() => onAction(id, "stop")}
          >
            <Square size={14} /> Stop
          </button>
        </div>
      </div>

      {/* one-off bursts */}
      <div className="sim-section">
        <div className="sim-section-title">Generate events</div>
        <div className="sim-row">
          {QUICK.map((q) => (
            <button
              key={q.label}
              className="btn btn-sm"
              disabled={busy || !device.connected}
              onClick={() => onAction(id, "burst", { scenario: q.scenario, count: q.count })}
            >
              {q.label}
            </button>
          ))}
        </div>
      </div>

      <div className="sim-foot">
        <button className="btn btn-danger btn-sm" disabled={busy} onClick={() => onRemove(id)}>
          <Trash2 size={14} /> Remove device
        </button>
      </div>
    </div>
  );
}