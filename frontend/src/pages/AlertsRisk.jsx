import { useState } from "react";
import { X } from "lucide-react";
import "./alerts.css";
import { api } from "../services/api.js";
import { usePolling } from "../hooks/usePolling.js";
import StatCard from "../components/StatCard.jsx";
import RiskGauge from "../charts/RiskGauge.jsx";
import RiskBarChart from "../charts/RiskBarChart.jsx";
import { RISK_COLORS } from "../charts/riskColors.js";

export default function AlertsRisk() {
  const risk = usePolling(api.risk, 2000);
  const devices = usePolling(api.devices, 2000);
  const alerts = usePolling(() => api.alerts(500), 2000);

  const [level, setLevel] = useState("ALL");
  const [device, setDevice] = useState("ALL");
  const [rule, setRule] = useState("ALL");

  const all = alerts.data ? alerts.data.alerts : null;
  const countBy = (lvl) => (all ? all.filter((a) => a.level === lvl).length : 0);

  const deviceIds = [...new Set((all || []).map((a) => a.deviceId))].sort();
  const rules = [...new Set((all || []).map((a) => a.rule))].sort();

  const rows = all
    ? all.filter(
        (a) =>
          (level === "ALL" || a.level === level) &&
          (device === "ALL" || a.deviceId === device) &&
          (rule === "ALL" || a.rule === rule)
      )
    : null;
  const filtered = level !== "ALL" || device !== "ALL" || rule !== "ALL";

  return (
    <div className="stack">
      {/* Gauge + per-device chart */}
      <div className="grid risk-top">
        <div className="card">
          <div className="card-head">
            <h2>Network risk</h2>
            <span className="muted">60% worst device + 40% average</span>
          </div>
          {risk.data ? (
            <RiskGauge value={risk.data.overall} category={risk.data.overallCategory} />
          ) : (
            <div className="empty">{risk.error ? "Backend unreachable." : "Loading…"}</div>
          )}
        </div>
        <div className="card">
          <div className="card-head">
            <h2>Risk by device</h2>
            <span className="muted">Dashed lines mark category limits</span>
          </div>
          <RiskBarChart devices={risk.data && risk.data.devices} />
          <div className="legend-inline">
            {Object.entries(RISK_COLORS).map(([name, color]) => (
              <span key={name}>
                <span className="swatch" style={{ background: color }} />
                {name}
              </span>
            ))}
          </div>
        </div>
      </div>

      {/* Device risk table */}
      <div className="card">
        <div className="card-head">
          <h2>Device risk scores</h2>
          <span className="muted">Calculated by the Java backend</span>
        </div>
        {!devices.data ? (
          <div className="empty">Loading…</div>
        ) : devices.data.length === 0 ? (
          <div className="empty">No devices yet.</div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Device</th>
                  <th>Status</th>
                  <th>Warnings</th>
                  <th>Errors</th>
                  <th>Critical</th>
                  <th>Risk</th>
                  <th>Category</th>
                </tr>
              </thead>
              <tbody>
                {[...devices.data]
                  .sort((a, b) => b.risk - a.risk)
                  .map((d) => (
                    <tr key={d.deviceId}>
                      <td><strong>{d.deviceId}</strong></td>
                      <td>
                        <span className={"badge " + (d.status === "CONNECTED" ? "badge-ok" : "badge-neutral")}>
                          {d.status === "CONNECTED" ? "Connected" : "Disconnected"}
                        </span>
                      </td>
                      <td>{d.severityCounts.WARNING}</td>
                      <td>{d.severityCounts.ERROR}</td>
                      <td>{d.severityCounts.CRITICAL}</td>
                      <td>
                        <div className="risk-cell">
                          <div className="meter">
                            <div className={"meter-fill " + d.riskCategory} style={{ width: Math.min(100, d.risk) + "%" }} />
                          </div>
                          <strong className={"risk-" + d.riskCategory}>{d.risk.toFixed(1)}%</strong>
                        </div>
                      </td>
                      <td><span className={"badge badge-" + d.riskCategory}>{d.riskCategory}</span></td>
                    </tr>
                  ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Alert summary */}
      <div className="grid alert-summary">
        <StatCard label="Alerts raised" value={alerts.data ? alerts.data.total : 0} note="Since the backend started" />
        <StatCard label="Critical alerts" value={countBy("CRITICAL")} valueClass="risk-Critical" note="In the latest 500" />
        <StatCard label="Warning alerts" value={countBy("WARNING")} valueClass="risk-Medium" note="In the latest 500" />
      </div>

      {/* Alert history */}
      <div className="card">
        <div className="card-head">
          <h2>Alert history</h2>
          <span className="muted">{rows ? rows.length : 0} shown</span>
        </div>
        <div className="log-filters" style={{ marginBottom: 14 }}>
          <div className="field">
            <label htmlFor="aLevel">Level</label>
            <select id="aLevel" value={level} onChange={(e) => setLevel(e.target.value)}>
              <option value="ALL">All levels</option>
              <option value="CRITICAL">Critical</option>
              <option value="WARNING">Warning</option>
            </select>
          </div>
          <div className="field">
            <label htmlFor="aDev">Device</label>
            <select id="aDev" value={device} onChange={(e) => setDevice(e.target.value)}>
              <option value="ALL">All devices</option>
              {deviceIds.map((id) => <option key={id} value={id}>{id}</option>)}
            </select>
          </div>
          <div className="field">
            <label htmlFor="aRule">Rule</label>
            <select id="aRule" value={rule} onChange={(e) => setRule(e.target.value)}>
              <option value="ALL">All rules</option>
              {rules.map((r) => <option key={r} value={r}>{r}</option>)}
            </select>
          </div>
          {filtered && (
            <button className="btn btn-sm" onClick={() => { setLevel("ALL"); setDevice("ALL"); setRule("ALL"); }}>
              <X size={14} /> Clear filters
            </button>
          )}
        </div>

        {!rows ? (
          <div className="empty">{alerts.error ? "Backend unreachable." : "Loading…"}</div>
        ) : rows.length === 0 ? (
          <div className="empty">
            {filtered ? "No alerts match the current filters." : "No alerts raised yet."}
          </div>
        ) : (
          <div className="table-wrap alert-scroll">
            <table className="alert-table">
              <thead>
                <tr>
                  <th>Timestamp</th>
                  <th>Device</th>
                  <th>Level</th>
                  <th>Rule</th>
                  <th>Description</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((a, i) => (
                  <tr key={a.timestamp + a.rule + a.deviceId + i}>
                    <td className="mono al-time">{a.timestamp}</td>
                    <td className="al-device">{a.deviceId}</td>
                    <td><span className={"badge badge-" + a.level}>{a.level}</span></td>
                    <td className="mono">{a.rule}</td>
                    <td className="al-msg">{a.message}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Documentation of the scoring model */}
      <div className="card">
        <div className="card-head">
          <h2>How risk is calculated</h2>
          <span className="muted">Rule-based scoring, implemented in RiskAnalyzer.java</span>
        </div>
        <div className="formula">
          <div>
            <h3>Device risk (0 to 100)</h3>
            <p>
              Every WARNING, ERROR and CRITICAL event adds a weight. An event loses half of its
              influence every 60 seconds and is dropped after 5 minutes, so recent problems count
              more than old ones, and many events add up.
            </p>
            <p>
              <code>raw = Σ weight × 0.5^(age ÷ 60 s)</code>
              <br />
              <code>risk = 100 × (1 − e^(−raw ÷ 40))</code>
            </p>
            <p>The curve can never go below 0 or above 100.</p>
            <p>
              <strong>Network risk</strong> = 0.6 × highest device risk + 0.4 × average device risk.
            </p>
          </div>
          <div>
            <h3>Weights and categories</h3>
            <div className="table-wrap">
              <table>
                <tbody>
                  <tr><td>INFO</td><td>0</td><td rowSpan={4}>
                    <span className="badge badge-Low">Low</span> below 25<br />
                    <span className="badge badge-Medium">Medium</span> 25 to 49<br />
                    <span className="badge badge-High">High</span> 50 to 74<br />
                    <span className="badge badge-Critical">Critical</span> 75 and above
                  </td></tr>
                  <tr><td>WARNING</td><td>3</td></tr>
                  <tr><td>ERROR</td><td>8</td></tr>
                  <tr><td>CRITICAL</td><td>20</td></tr>
                </tbody>
              </table>
            </div>
          </div>
          <div>
            <h3>Alert rules</h3>
            <p>
              <code>CRITICAL_EVENT</code> any critical log.<br />
              <code>SUSPICIOUS_ACTIVITY</code> 2 or more critical in 60 s.<br />
              <code>REPEATED_ERRORS</code> 3 or more errors in 30 s.<br />
              <code>WARNING_BURST</code> 5 or more warnings in 30 s.<br />
              <code>RISK_HIGH / RISK_CRITICAL</code> device risk rises into that category.<br />
              <code>UNEXPECTED_DISCONNECT</code> connection lost without BYE.
            </p>
            <p>The same rule on the same device fires at most once every 20 seconds.</p>
          </div>
        </div>
      </div>
    </div>
  );
}