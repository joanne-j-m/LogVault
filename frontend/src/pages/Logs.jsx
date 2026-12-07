import { useEffect, useState } from "react";
import { Pause, Play, X } from "lucide-react";
import "./logs.css";
import { api } from "../services/api.js";
import { usePolling } from "../hooks/usePolling.js";

const SEVERITIES = ["ALL", "INFO", "WARNING", "ERROR", "CRITICAL"];
const LIMITS = [50, 100, 250, 500];

export default function Logs() {
  const [severity, setSeverity] = useState("ALL");
  const [device, setDevice] = useState("ALL");
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [limit, setLimit] = useState(100);
  const [paused, setPaused] = useState(false);
  const [frozen, setFrozen] = useState(null);

  // Wait 300 ms after the last keystroke before searching
  useEffect(() => {
    const t = setTimeout(() => setSearch(searchInput.trim()), 300);
    return () => clearTimeout(t);
  }, [searchInput]);

  // The Java backend does the filtering; we only pass the parameters
  const logs = usePolling(() => {
    const params = { limit };
    if (severity !== "ALL") params.severity = severity;
    if (device !== "ALL") params.device = device;
    if (search) params.search = search;
    return api.logs(params);
  }, 2000);

  const devices = usePolling(api.devices, 5000);

  // Refresh immediately when a filter changes
  const refreshLogs = logs.refresh;
  useEffect(() => {
    refreshLogs();
  }, [severity, device, search, limit, refreshLogs]);

  function togglePause() {
    if (!paused) setFrozen(logs.data);
    setPaused(!paused);
  }

  function clearFilters() {
    setSeverity("ALL");
    setDevice("ALL");
    setSearchInput("");
    setSearch("");
  }

  const shown = paused ? frozen : logs.data;
  const rows = shown ? shown.logs : null;
  const deviceIds = (devices.data || []).map((d) => d.deviceId);
  if (device !== "ALL" && !deviceIds.includes(device)) deviceIds.push(device);
  const filtered = severity !== "ALL" || device !== "ALL" || search !== "";

  return (
    <div className="stack">
      <div className="card">
        <div className="log-filters">
          <div className="field">
            <label htmlFor="fSev">Severity</label>
            <select id="fSev" value={severity} onChange={(e) => setSeverity(e.target.value)}>
              {SEVERITIES.map((s) => (
                <option key={s} value={s}>{s === "ALL" ? "All severities" : s}</option>
              ))}
            </select>
          </div>
          <div className="field">
            <label htmlFor="fDev">Device</label>
            <select id="fDev" value={device} onChange={(e) => setDevice(e.target.value)}>
              <option value="ALL">All devices</option>
              {deviceIds.map((id) => (
                <option key={id} value={id}>{id}</option>
              ))}
            </select>
          </div>
          <div className="field">
            <label htmlFor="fSearch">Search</label>
            <input
              id="fSearch"
              type="search"
              placeholder="Message or device…"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="fLimit">Rows</label>
            <select id="fLimit" value={limit} onChange={(e) => setLimit(Number(e.target.value))}>
              {LIMITS.map((n) => (
                <option key={n} value={n}>{n}</option>
              ))}
            </select>
          </div>
          <div className="spacer" />
          {filtered && (
            <button className="btn btn-sm" onClick={clearFilters}>
              <X size={14} /> Clear filters
            </button>
          )}
          <button className="btn btn-sm" onClick={togglePause}>
            {paused ? <Play size={14} /> : <Pause size={14} />} {paused ? "Resume" : "Pause"}
          </button>
        </div>
      </div>

      <div className="card">
        <div className="log-summary">
          <div>
            <strong>{rows ? rows.length : 0}</strong>{" "}
            <span className="muted">
              {rows && rows.length === 1 ? "log" : "logs"} shown
              {filtered ? " (filtered)" : ""}
            </span>
          </div>
          {paused ? (
            <span className="paused-tag">Paused · new logs are still being collected</span>
          ) : (
            <span className="live-tag">
              <span className={"dot " + (logs.error ? "bad" : "ok")} />
              {logs.error ? "Backend unreachable" : "Live · updates every 2 s"}
            </span>
          )}
        </div>

        {!rows ? (
          <div className="empty">{logs.error ? "Backend unreachable." : "Loading…"}</div>
        ) : rows.length === 0 ? (
          <div className="empty">
            {filtered
              ? "No logs match the current filters."
              : "No logs yet. Start a device on the Device Simulator page."}
          </div>
        ) : (
          <div className="table-wrap log-scroll">
            <table className="log-table">
              <thead>
                <tr>
                  <th>Timestamp</th>
                  <th>Device</th>
                  <th>Severity</th>
                  <th>Event</th>
                  <th>Risk class</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((l, i) => (
                  <tr key={l.timestamp + l.deviceId + l.message + i}>
                    <td className="mono log-time">{l.timestamp}</td>
                    <td className="log-device">{l.deviceId}</td>
                    <td><span className={"badge badge-" + l.severity}>{l.severity}</span></td>
                    <td className="log-msg">{l.message}</td>
                    <td><span className={"badge badge-" + l.riskClass}>{l.riskClass}</span></td>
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