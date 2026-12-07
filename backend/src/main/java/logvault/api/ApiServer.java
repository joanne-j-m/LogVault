package logvault.api;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import logvault.device.DeviceManager;
import logvault.device.DeviceManager.DeviceInfo;
import logvault.logs.LogRecord;
import logvault.monitoring.AlertManager;
import logvault.monitoring.RiskAnalyzer;
import logvault.server.LogServer;

// HTTP API for the dashboard. It READS from the SAME services the TCP server writes to.
public class ApiServer {

    public static final int PORT = 8080;
    private static final List<String> SEV = List.of("INFO", "WARNING", "ERROR", "CRITICAL");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final LogServer tcp;
    private final HttpServer http;

    public ApiServer(LogServer tcp) throws IOException {
        this.tcp = tcp;
        this.http = HttpServer.create(new InetSocketAddress(PORT), 0);
        http.createContext("/api/", this::handle);
        http.setExecutor(Executors.newFixedThreadPool(8));   // 8 threads answer HTTP requests
    }

    public void start() {
        http.start();
        System.out.println("[API] HTTP API listening on http://localhost:" + PORT + "/api/");
    }

    public void stop() {
        http.stop(0);
    }
    
    public HttpServer getHttpServer() {
        return http;
    }

    // ---------- request handling ----------

    private void handle(HttpExchange ex) throws IOException {
        try {
            // CORS headers so the React app (another port) is allowed to call us
            ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
            ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");

            String method = ex.getRequestMethod();
            if (method.equals("OPTIONS")) { send(ex, 204, ""); return; }
            if (!method.equals("GET")) { send(ex, 405, error("Method not allowed")); return; }

            String path = ex.getRequestURI().getPath();                 // e.g. /api/devices/DEVICE_01
            Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
            String rest = path.length() > 5 ? path.substring(5) : "";   // remove "/api/"
            String[] seg = rest.isEmpty() ? new String[0] : rest.split("/");

            Object body = null;
            if (seg.length == 1) {
                switch (seg[0]) {
                    case "health" -> body = health();
                    case "devices" -> body = devices();
                    case "logs" -> body = logs(q);
                    case "stats" -> body = stats();
                    case "alerts" -> body = alerts(q);
                    case "risk" -> body = risk();
                    case "timeline" -> body = timeline(q);
                    default -> { }
                }
            } else if (seg.length == 2 && seg[0].equals("devices")) {
                body = deviceDetail(URLDecoder.decode(seg[1], StandardCharsets.UTF_8));
            }

            if (body == null) send(ex, 404, error("Not found: " + path));
            else send(ex, 200, Json.stringify(body));

        } catch (Exception e) {
            System.out.println("[API] Error: " + e);
            send(ex, 500, error("Internal server error"));
        } finally {
            ex.close();
        }
    }

    private void send(HttpExchange ex, int code, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        if (bytes.length == 0) {
            ex.sendResponseHeaders(code, -1);
        } else {
            ex.sendResponseHeaders(code, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    private static String error(String message) {
        return Json.stringify(Map.of("error", message));
    }

    // ---------- endpoints ----------

    private Object health() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", "ok");
        m.put("tcpPort", LogServer.PORT);
        m.put("apiPort", PORT);
        m.put("tcpRunning", tcp.isRunning());
        return m;
    }

    private Object devices() {
        List<Object> list = new ArrayList<>();
        for (DeviceInfo d : tcp.getDeviceManager().getAll()) {
            list.add(deviceMap(d));
        }
        return list;
    }

    private Object deviceDetail(String id) {
        DeviceInfo d = tcp.getDeviceManager().get(id);
        if (d == null) return null;
        Map<String, Object> m = deviceMap(d);
        m.put("recentLogs", logList(null, id, null, 20));
        List<Object> al = new ArrayList<>();
        for (AlertManager.Alert a : tcp.getAlertManager().getRecent(500)) {
            if (a.getDeviceId().equals(id) && al.size() < 10) al.add(alertMap(a));
        }
        m.put("recentAlerts", al);
        return m;
    }

    private Object logs(Map<String, String> q) {
        int limit = intParam(q, "limit", 100, 1, 1000);
        List<Object> list = logList(q.get("severity"), q.get("device"), q.get("search"), limit);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("count", list.size());
        m.put("logs", list);
        return m;
    }

    private Object stats() {
        DeviceManager dm = tcp.getDeviceManager();
        List<DeviceInfo> all = dm.getAll();
        int connected = 0;
        for (DeviceInfo d : all) if (d.connected()) connected++;
        double overall = tcp.getRiskAnalyzer().getOverallRisk();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalDevices", all.size());
        m.put("connectedDevices", connected);
        m.put("disconnectedDevices", all.size() - connected);
        m.put("totalLogs", tcp.getLogHandler().getTotalLogs());
        m.put("severityCounts", tcp.getLogHandler().getSeverityCounts());
        m.put("deviceLogCounts", tcp.getLogHandler().getDeviceCounts());
        m.put("invalidRecords", tcp.getLogHandler().getInvalidCount());
        m.put("totalAlerts", tcp.getAlertManager().getTotalAlerts());
        m.put("overallRisk", overall);
        m.put("overallRiskCategory", RiskAnalyzer.category(overall));
        return m;
    }

    private Object alerts(Map<String, String> q) {
        int limit = intParam(q, "limit", 50, 1, 500);
        List<Object> list = new ArrayList<>();
        for (AlertManager.Alert a : tcp.getAlertManager().getRecent(limit)) {
            list.add(alertMap(a));
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("total", tcp.getAlertManager().getTotalAlerts());
        m.put("alerts", list);
        return m;
    }

    private Object risk() {
        RiskAnalyzer ra = tcp.getRiskAnalyzer();
        double overall = ra.getOverallRisk();
        List<Object> list = new ArrayList<>();
        for (DeviceInfo d : tcp.getDeviceManager().getAll()) {
            double r = ra.getDeviceRisk(d.id());
            Map<String, Object> dm = new LinkedHashMap<>();
            dm.put("deviceId", d.id());
            dm.put("risk", r);
            dm.put("category", RiskAnalyzer.category(r));
            list.add(dm);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("overall", overall);
        m.put("overallCategory", RiskAnalyzer.category(overall));
        m.put("devices", list);
        return m;
    }

    // Log counts per time bucket, for the activity chart
    private Object timeline(Map<String, String> q) {
        int minutes = intParam(q, "minutes", 5, 1, 60);
        int bucketSec = intParam(q, "bucket", 10, 1, 300);
        String dev = q.get("device");
        long bucketMs = bucketSec * 1000L;
        int n = Math.max(1, minutes * 60 / bucketSec);
        long end = System.currentTimeMillis() / bucketMs * bucketMs;
        long start = end - (n - 1) * bucketMs;

        int[][] counts = new int[n][4];
        for (LogRecord r : tcp.getLogHandler().getRecent(5000)) {      // newest first
            if (!isBlankOrAll(dev) && !r.getDeviceId().equals(dev)) continue;
            long t = r.getTimestamp().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            if (t < start) break;                                       // older than the window
            int idx = (int) ((t - start) / bucketMs);
            if (idx >= 0 && idx < n) counts[idx][SEV.indexOf(r.getSeverity())]++;
        }

        List<Object> points = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("time", LocalTime.ofInstant(Instant.ofEpochMilli(start + i * bucketMs),
                    ZoneId.systemDefault()).format(TIME));
            int total = 0;
            for (int s = 0; s < 4; s++) {
                p.put(SEV.get(s), counts[i][s]);
                total += counts[i][s];
            }
            p.put("total", total);
            points.add(p);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("bucketSeconds", bucketSec);
        m.put("points", points);
        return m;
    }

    // ---------- helpers ----------

    private Map<String, Object> deviceMap(DeviceInfo d) {
        double r = tcp.getRiskAnalyzer().getDeviceRisk(d.id());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("deviceId", d.id());
        m.put("ip", d.ip());
        m.put("status", d.connected() ? "CONNECTED" : "DISCONNECTED");
        m.put("connectedSince", d.connectedAt() == 0 ? null : formatMillis(d.connectedAt()));
        m.put("durationSeconds", d.durationSeconds());
        m.put("totalLogs", d.totalLogs());
        Map<String, Object> sev = new LinkedHashMap<>();
        sev.put("INFO", d.info());
        sev.put("WARNING", d.warning());
        sev.put("ERROR", d.error());
        sev.put("CRITICAL", d.critical());
        m.put("severityCounts", sev);
        m.put("risk", r);
        m.put("riskCategory", RiskAnalyzer.category(r));
        return m;
    }

    private List<Object> logList(String sev, String dev, String search, int limit) {
        List<Object> out = new ArrayList<>();
        for (LogRecord r : tcp.getLogHandler().getRecent(5000)) {
            if (!matches(r, sev, dev, search)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("timestamp", r.getTimestampText());
            m.put("deviceId", r.getDeviceId());
            m.put("severity", r.getSeverity());
            m.put("message", r.getMessage());
            m.put("riskClass", riskClass(r.getSeverity()));
            out.add(m);
            if (out.size() >= limit) break;
        }
        return out;
    }

    private Map<String, Object> alertMap(AlertManager.Alert a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("timestamp", a.getTimestampText());
        m.put("deviceId", a.getDeviceId());
        m.put("level", a.getLevel());
        m.put("rule", a.getRule());
        m.put("message", a.getMessage());
        return m;
    }

    private static boolean matches(LogRecord r, String sev, String dev, String search) {
        if (!isBlankOrAll(sev) && !r.getSeverity().equalsIgnoreCase(sev)) return false;
        if (!isBlankOrAll(dev) && !r.getDeviceId().equals(dev)) return false;
        if (search != null && !search.isBlank()) {
            String s = search.toLowerCase();
            if (!r.getMessage().toLowerCase().contains(s)
                    && !r.getDeviceId().toLowerCase().contains(s)) return false;
        }
        return true;
    }

    private static boolean isBlankOrAll(String s) {
        return s == null || s.isBlank() || s.equalsIgnoreCase("ALL");
    }

    // Risk classification shown next to each log line
    private static String riskClass(String severity) {
        return switch (severity) {
            case "WARNING" -> "Medium";
            case "ERROR" -> "High";
            case "CRITICAL" -> "Critical";
            default -> "Low";
        };
    }

    private static String formatMillis(long ms) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault()).format(DATE_TIME);
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) return map;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            String k = eq < 0 ? pair : pair.substring(0, eq);
            String v = eq < 0 ? "" : pair.substring(eq + 1);
            map.put(URLDecoder.decode(k, StandardCharsets.UTF_8), URLDecoder.decode(v, StandardCharsets.UTF_8));
        }
        return map;
    }

    private static int intParam(Map<String, String> q, String key, int def, int min, int max) {
        try {
            int v = Integer.parseInt(q.get(key));
            return Math.max(min, Math.min(max, v));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}