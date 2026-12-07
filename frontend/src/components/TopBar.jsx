export default function TopBar({ title, online, stats }) {
  return (
    <header className="topbar">
      <div>
        <h1>{title}</h1>
        <div className="topbar-sub">Centralized log collection and risk analysis</div>
      </div>
      <div className="topbar-right">
        {stats && (
          <span className="chip">
            Network risk
            <strong>{stats.overallRisk.toFixed(1)}%</strong>
            <span className={"badge badge-" + stats.overallRiskCategory}>
              {stats.overallRiskCategory}
            </span>
          </span>
        )}
        <span className="chip">
          <span className={"dot " + (online ? "ok" : "bad")} />
          {online ? "Backend online" : "Backend offline"}
        </span>
      </div>
    </header>
  );
}