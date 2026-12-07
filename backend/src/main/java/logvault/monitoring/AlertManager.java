package logvault.monitoring;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Applies the alert rules, keeps recent alerts in memory and appends them to alerts.txt.
public class AlertManager {

    public static class Alert {
        private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        private final LocalDateTime timestamp = LocalDateTime.now();
        private final String deviceId, level, rule, message;

        Alert(String deviceId, String level, String rule, String message) {
            this.deviceId = deviceId;
            this.level = level;
            this.rule = rule;
            this.message = message;
        }

        public String getTimestampText() { return timestamp.format(FMT); }
        public String getDeviceId() { return deviceId; }
        public String getLevel() { return level; }
        public String getRule() { return rule; }
        public String getMessage() { return message; }

        public String toCsvLine() {
            return getTimestampText() + "," + deviceId + "," + level + "," + rule + ",\""
                    + message.replace("\"", "\"\"") + "\"";
        }
    }

    private static final int MAX_IN_MEMORY = 500;
    private static final long COOLDOWN_MS = 20_000;
    private static final List<String> ORDER = List.of("Low", "Medium", "High", "Critical");

    private final ArrayDeque<Alert> alerts = new ArrayDeque<>();
    private final Map<String, Long> lastFired = new HashMap<>();      // "DEVICE|RULE" -> time
    private final Map<String, String> lastCategory = new HashMap<>(); // device -> last risk category
    private final BufferedWriter writer;
    private int totalAlerts = 0;
    private boolean closed = false;

    public AlertManager(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        boolean isNew = !Files.exists(file) || Files.size(file) == 0;
        writer = Files.newBufferedWriter(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        if (isNew) {
            writer.write("timestamp,device_id,level,rule,message");
            writer.newLine();
            writer.flush();
        }
    }

    // Called after every valid log has been stored and recorded in the RiskAnalyzer
    public synchronized void evaluate(String deviceId, String severity, String message, RiskAnalyzer risk) {
        if (severity.equals("CRITICAL")) {
            fire(deviceId, "CRITICAL", "CRITICAL_EVENT", "Critical event: " + message);
        }
        if (risk.countRecent(deviceId, "CRITICAL", 60_000) >= 2) {
            fire(deviceId, "CRITICAL", "SUSPICIOUS_ACTIVITY",
                    "Suspicious activity: 2 or more critical events within 60 seconds");
        }
        if (risk.countRecent(deviceId, "ERROR", 30_000) >= 3) {
            fire(deviceId, "WARNING", "REPEATED_ERRORS",
                    "Repeated errors: 3 or more errors within 30 seconds");
        }
        if (risk.countRecent(deviceId, "WARNING", 30_000) >= 5) {
            fire(deviceId, "WARNING", "WARNING_BURST",
                    "Warning burst: 5 or more warnings within 30 seconds");
        }

        // Alert when the device's risk category rises into High or Critical
        String cat = RiskAnalyzer.category(risk.getDeviceRisk(deviceId));
        String prev = lastCategory.getOrDefault(deviceId, "Low");
        lastCategory.put(deviceId, cat);
        if (ORDER.indexOf(cat) > ORDER.indexOf(prev) && ORDER.indexOf(cat) >= 2) {
            fire(deviceId, cat.equals("Critical") ? "CRITICAL" : "WARNING",
                    "RISK_" + cat.toUpperCase(), "Device risk level rose to " + cat);
        }
    }

    public synchronized void deviceLostUnexpectedly(String deviceId) {
        fire(deviceId, "WARNING", "UNEXPECTED_DISCONNECT", "Connection lost without a clean BYE");
    }

    // Creates the alert unless the same rule fired for this device in the last 20 s
    private void fire(String deviceId, String level, String rule, String message) {
        long now = System.currentTimeMillis();
        String key = deviceId + "|" + rule;
        Long last = lastFired.get(key);
        if (last != null && now - last < COOLDOWN_MS) return;
        lastFired.put(key, now);

        Alert a = new Alert(deviceId, level, rule, message);
        alerts.addLast(a);
        if (alerts.size() > MAX_IN_MEMORY) alerts.removeFirst();
        totalAlerts++;

        System.out.println("[ALERT] " + level + " - " + deviceId + " - " + message);

        if (!closed) {
            try {
                writer.write(a.toCsvLine());
                writer.newLine();
                writer.flush();
            } catch (IOException e) {
                System.out.println("[STORAGE] Could not write alert: " + e.getMessage());
            }
        }
    }

    // Newest first
    public synchronized List<Alert> getRecent(int n) {
        List<Alert> all = new ArrayList<>(alerts);
        List<Alert> result = new ArrayList<>();
        for (int i = all.size() - 1; i >= 0 && result.size() < n; i--) {
            result.add(all.get(i));
        }
        return result;
    }

    public synchronized int getTotalAlerts() { return totalAlerts; }

    public synchronized void close() {
        closed = true;
        try { writer.close(); } catch (IOException ignored) { }
    }
}