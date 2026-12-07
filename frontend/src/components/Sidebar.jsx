import { LayoutDashboard, Server, Cpu, ScrollText, Bell, Shield } from "lucide-react";

const ITEMS = [
  { id: "overview", label: "Overview", icon: LayoutDashboard },
  { id: "devices", label: "Devices", icon: Server },
  { id: "simulator", label: "Device Simulator", icon: Cpu },
  { id: "logs", label: "Live Logs", icon: ScrollText },
  { id: "alerts", label: "Alerts & Risk", icon: Bell },
];

export default function Sidebar({ page, onNavigate }) {
  return (
    <aside className="sidebar">
      <div className="brand">
        <div className="brand-mark">
          <Shield size={18} strokeWidth={2} />
        </div>
        <div>
          <div className="brand-name">LogVault</div>
          <div className="brand-sub">Network Operations</div>
        </div>
      </div>

      <div className="nav-label">Monitor</div>
      <nav className="nav">
        {ITEMS.map(({ id, label, icon: Icon }) => (
          <button
            key={id}
            className={"nav-item" + (page === id ? " active" : "")}
            onClick={() => onNavigate(id)}
            title={label}
          >
            <Icon size={17} strokeWidth={1.8} />
            <span>{label}</span>
          </button>
        ))}
      </nav>

      <div className="sidebar-footer">
        <div>TCP collector <strong>:5003</strong></div>
        <div>HTTP API <strong>:8080</strong></div>
      </div>
    </aside>
  );
}