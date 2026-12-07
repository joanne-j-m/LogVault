import { useState } from "react";
import Sidebar from "./components/Sidebar.jsx";
import TopBar from "./components/TopBar.jsx";
import Overview from "./pages/Overview.jsx";
import Devices from "./pages/Devices.jsx";
import Simulator from "./pages/Simulator.jsx";
import Logs from "./pages/Logs.jsx";
import AlertsRisk from "./pages/AlertsRisk.jsx";
import { api } from "./services/api.js";
import { usePolling } from "./hooks/usePolling.js";

const TITLES = {
  overview: "Overview",
  devices: "Devices",
  simulator: "Device Simulator",
  logs: "Live Logs",
  alerts: "Alerts & Risk",
};

export default function App() {
  const [page, setPage] = useState("overview");
  const { data: stats, error } = usePolling(api.stats, 2000);
  const online = !error && stats !== null;

  return (
    <div className="app">
      <Sidebar page={page} onNavigate={setPage} />
      <div className="main">
        <TopBar title={TITLES[page]} online={online} stats={stats} />
        <main className="content">
          <div className="content-inner">
            {error && (
              <div className="banner">
                <strong>Backend unreachable.</strong> Cannot connect to{" "}
                <code>http://localhost:8080</code>. Start it with{" "}
                <code>java -cp out logvault.Main</code> from the backend folder. ({error})
              </div>
            )}

            {page === "overview" && <Overview stats={stats} />}
            {page === "devices" && <Devices />}
            {page === "simulator" && <Simulator />}
            {page === "logs" && <Logs />}
            {page === "alerts" && <AlertsRisk />}
          </div>
        </main>
      </div>
    </div>
  );
}