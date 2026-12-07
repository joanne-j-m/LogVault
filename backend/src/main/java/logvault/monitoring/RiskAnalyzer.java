package logvault.monitoring;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

// Calculates risk (0-100) per device and for the whole network.
// Shared by all client threads, so every public method is synchronized.
public class RiskAnalyzer {

    private static final long WINDOW_MS = 300_000;      // keep events for 5 minutes
    private static final double HALF_LIFE_MS = 60_000;  // influence halves every 60 s
    private static final double SCALE = 40.0;           // controls how fast risk saturates

    private static class Event {
        final long time;
        final String severity;
        Event(long time, String severity) {
            this.time = time;
            this.severity = severity;
        }
    }

    private final Map<String, ArrayDeque<Event>> events = new HashMap<>();

    public static double weight(String severity) {
        return switch (severity) {
            case "WARNING" -> 3;
            case "ERROR" -> 8;
            case "CRITICAL" -> 20;
            default -> 0;
        };
    }

    public static String category(double risk) {
        if (risk < 25) return "Low";
        if (risk < 50) return "Medium";
        if (risk < 75) return "High";
        return "Critical";
    }

    public synchronized void record(String deviceId, String severity) {
        long now = System.currentTimeMillis();
        ArrayDeque<Event> q = events.computeIfAbsent(deviceId, k -> new ArrayDeque<>());
        q.addLast(new Event(now, severity));
    }

    // Drop old events, then turn the remaining ones into a 0-100 score
    private double riskOf(ArrayDeque<Event> q, long now) {
        while (!q.isEmpty() && now - q.peekFirst().time > WINDOW_MS) {
            q.removeFirst();
        }
        double raw = 0;
        for (Event e : q) {
            double age = now - e.time;
            raw += weight(e.severity) * Math.pow(0.5, age / HALF_LIFE_MS);
        }
        double risk = 100.0 * (1.0 - Math.exp(-raw / SCALE));
        return round1(Math.min(100.0, Math.max(0.0, risk)));
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    public synchronized double getDeviceRisk(String deviceId) {
        ArrayDeque<Event> q = events.get(deviceId);
        if (q == null) return 0;
        return riskOf(q, System.currentTimeMillis());
    }

    public synchronized Map<String, Double> getAllDeviceRisks() {
        long now = System.currentTimeMillis();
        Map<String, Double> result = new TreeMap<>();
        for (Map.Entry<String, ArrayDeque<Event>> e : events.entrySet()) {
            result.put(e.getKey(), riskOf(e.getValue(), now));
        }
        return result;
    }

    // 60% worst device + 40% average of all devices seen this session
    public synchronized double getOverallRisk() {
        Map<String, Double> risks = getAllDeviceRisks();
        if (risks.isEmpty()) return 0;
        double max = 0, sum = 0;
        for (double r : risks.values()) {
            max = Math.max(max, r);
            sum += r;
        }
        double overall = 0.6 * max + 0.4 * (sum / risks.size());
        return round1(Math.min(100.0, Math.max(0.0, overall)));
    }

    // How many events of this severity did the device produce in the last windowMs?
    public synchronized int countRecent(String deviceId, String severity, long windowMs) {
        ArrayDeque<Event> q = events.get(deviceId);
        if (q == null) return 0;
        long cutoff = System.currentTimeMillis() - windowMs;
        int count = 0;
        for (Event e : q) {
            if (e.time >= cutoff && e.severity.equals(severity)) count++;
        }
        return count;
    }
}