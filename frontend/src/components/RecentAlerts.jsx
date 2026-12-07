export default function RecentAlerts({ alerts }) {
  if (!alerts) return <div className="empty">Loading…</div>;
  if (alerts.length === 0) return <div className="empty">No alerts raised yet.</div>;
  return (
    <div>
      {alerts.map((a, i) => (
        <div className="alert-row" key={a.timestamp + a.rule + a.deviceId + i}>
          <span className={"badge badge-" + a.level}>{a.level}</span>
          <div className="alert-body">
            <div className="alert-msg">{a.message}</div>
            <div className="alert-meta">
              {a.deviceId} · {a.rule}
            </div>
          </div>
          <span className="alert-time">{a.timestamp.slice(11)}</span>
        </div>
      ))}
    </div>
  );
}