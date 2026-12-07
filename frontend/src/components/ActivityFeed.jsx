export default function ActivityFeed({ logs }) {
  if (!logs) return <div className="empty">Loading…</div>;
  if (logs.length === 0) {
    return <div className="empty">Waiting for logs from connected devices…</div>;
  }
  return (
    <div>
      {logs.map((l, i) => (
        <div className="feed-row" key={l.timestamp + l.deviceId + i}>
          <span className="feed-time">{l.timestamp.slice(11)}</span>
          <span className="feed-device">{l.deviceId}</span>
          <span className={"badge badge-" + l.severity}>{l.severity}</span>
          <span className="feed-msg">{l.message}</span>
        </div>
      ))}
    </div>
  );
}