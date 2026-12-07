// One statistic. 'marker' is an optional small colour square next to the label.
export default function StatCard({ label, value, note, marker, valueClass, children }) {
  return (
    <div className="card stat">
      <div className="stat-label">
        {marker && <span className="swatch" style={{ background: marker }} />}
        {label}
      </div>
      <div className={"stat-value " + (valueClass || "")}>{value}</div>
      {note && <div className="stat-note">{note}</div>}
      {children}
    </div>
  );
}