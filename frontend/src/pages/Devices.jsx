import { useState } from "react";
import "./devices.css";
import { api } from "../services/api.js";
import { usePolling } from "../hooks/usePolling.js";
import { formatDuration } from "../utils/format.js";
import DeviceDetail from "./DeviceDetail.jsx";

export default function Devices() {
  const [selected, setSelected] = useState(null);
  const devices = usePolling(api.devices, 2000);

  // key={selected} makes React start fresh when you switch devices
  if (selected) return <DeviceDetail key={selected} id={selected} onBack={() => setSelected(null)} />;

  const list = devices.data;
  return (
    <div className="stack">
      <div className="card">
        <div className="card-head">
          <h2>Devices</h2>
          <span className="muted">{list ? `${list.length} seen by the server` : ""}</span>
        </div>
        <p className="card-sub">
          Select a device to see its connection details, log frequency, risk and recent events.
        </p>

        {!list ? (
          <div className="empty">{devices.error ? "Backend unreachable." : "Loading…"}</div>
        ) : list.length === 0 ? (
          <div className="empty">
            No device has connected yet. Add one on the Device Simulator page.
          </div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Device</th>
                  <th>Status</th>
                  <th>IP address</th>
                  <th>Duration</th>
                  <th>Logs</th>
                  <th>Risk</th>
                </tr>
              </thead>
              <tbody>
                {list.map((d) => (
                  <tr
                    key={d.deviceId}
                    className="clickable"
                    tabIndex={0}
                    onClick={() => setSelected(d.deviceId)}
                    onKeyDown={(e) => e.key === "Enter" && setSelected(d.deviceId)}
                  >
                    <td><strong>{d.deviceId}</strong></td>
                    <td>
                      <span className={"badge " + (d.status === "CONNECTED" ? "badge-ok" : "badge-neutral")}>
                        {d.status === "CONNECTED" ? "Connected" : "Disconnected"}
                      </span>
                    </td>
                    <td className="mono">{d.ip || "–"}</td>
                    <td>{formatDuration(d.durationSeconds)}</td>
                    <td>{d.totalLogs}</td>
                    <td>
                      <div className="risk-cell">
                        <div className="meter">
                          <div
                            className={"meter-fill " + d.riskCategory}
                            style={{ width: Math.min(100, d.risk) + "%" }}
                          />
                        </div>
                        <strong className={"risk-" + d.riskCategory}>{d.risk.toFixed(1)}%</strong>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}