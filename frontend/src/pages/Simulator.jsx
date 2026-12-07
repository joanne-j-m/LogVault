import { useState } from "react";
import { Plus } from "lucide-react";
import "./simulator.css";
import { api } from "../services/api.js";
import { usePolling } from "../hooks/usePolling.js";
import DeviceCard from "../components/DeviceCard.jsx";

const FALLBACK_SCENARIOS = ["NORMAL", "WARNINGS", "ERRORS", "SUSPICIOUS", "MIXED"];
const pretty = (s) => s.charAt(0) + s.slice(1).toLowerCase();

export default function Simulator() {
  // Control state (what the simulator objects are doing) and server state (what the server sees)
  const sim = usePolling(api.simDevices, 1500);
  const server = usePolling(api.devices, 2000);

  const [newId, setNewId] = useState("");
  const [newScenario, setNewScenario] = useState("NORMAL");
  const [connectNow, setConnectNow] = useState(true);
  const [notice, setNotice] = useState(null);
  const [busy, setBusy] = useState(false);

  const scenarios = (sim.data && sim.data.scenarios) || FALLBACK_SCENARIOS;
  const devices = (sim.data && sim.data.devices) || [];
  const serverById = {};
  (server.data || []).forEach((d) => { serverById[d.deviceId] = d; });

  function refreshAll() {
    sim.refresh();
    server.refresh();
  }

  // Runs one backend call, shows any error, then refreshes both data sources
  async function run(fn) {
    setBusy(true);
    setNotice(null);
    try {
      await fn();
    } catch (e) {
      setNotice(e.message);
    } finally {
      setBusy(false);
      refreshAll();
    }
  }

  function handleAdd(e) {
    e.preventDefault();
    run(async () => {
      const params = { scenario: newScenario };
      if (newId.trim()) params.id = newId.trim();
      const created = await api.simCreate(params);
      setNewId("");
      if (connectNow) {
        try {
          await api.simAction(created.deviceId, "connect");
        } catch (err) {
          throw new Error(`${created.deviceId} was created, but connecting failed: ${err.message}`);
        }
      }
    });
  }

  const onAction = (id, action, params) => run(() => api.simAction(id, action, params));
  const onRemove = (id) => {
    if (window.confirm(`Remove ${id}? It will be disconnected first.`)) {
      run(() => api.simRemove(id));
    }
  };

  return (
    <div className="stack">
      {(sim.error || server.error) && (
        <div className="banner">
          <strong>Backend unreachable.</strong> The simulator needs the Java backend running.
        </div>
      )}
      {notice && (
        <div className="notice">
          <span>{notice}</span>
          <button onClick={() => setNotice(null)}>Dismiss</button>
        </div>
      )}

      <div className="card">
        <div className="card-head">
          <h2>Add a simulated device</h2>
        </div>
        <p className="card-sub">
          Each device is a Java client that opens its own TCP connection to the central server on
          port 5003 and sends logs over it. These are simulated application events, not real
          operating-system logs.
        </p>
        <form className="sim-form" onSubmit={handleAdd}>
          <div className="field">
            <label htmlFor="devId">Device ID (optional)</label>
            <input
              id="devId"
              type="text"
              placeholder="Auto: DEVICE_01, DEVICE_02…"
              value={newId}
              onChange={(e) => setNewId(e.target.value)}
              maxLength={30}
            />
          </div>
          <div className="field">
            <label htmlFor="devScenario">Initial behaviour</label>
            <select id="devScenario" value={newScenario} onChange={(e) => setNewScenario(e.target.value)}>
              {scenarios.map((s) => (
                <option key={s} value={s}>{pretty(s)}</option>
              ))}
            </select>
          </div>
          <label className="check">
            <input type="checkbox" checked={connectNow} onChange={(e) => setConnectNow(e.target.checked)} />
            Connect immediately
          </label>
          <button className="btn btn-primary" type="submit" disabled={busy}>
            <Plus size={15} /> Add device
          </button>
        </form>
      </div>

      {devices.length === 0 ? (
        <div className="card empty">
          {sim.data ? "No simulated devices yet. Add one above." : "Loading…"}
        </div>
      ) : (
        <div className="sim-grid">
          {devices.map((d) => (
            <DeviceCard
              key={d.deviceId}
              device={d}
              server={serverById[d.deviceId]}
              scenarios={scenarios}
              busy={busy}
              onAction={onAction}
              onRemove={onRemove}
            />
          ))}
        </div>
      )}
    </div>
  );
}