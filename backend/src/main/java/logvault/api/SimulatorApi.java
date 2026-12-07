package logvault.api;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import logvault.client.LogGenerator.Scenario;
import logvault.client.SimulatedDevice;
import logvault.device.SimulatorManager;

// Control endpoints under /api/simulator/. It only COMMANDS devices; the logs
// themselves travel over real TCP sockets to the LogServer.
public class SimulatorApi {

    private static final int MAX_DEVICES = 40;     // server pool has 50 threads
    private static final Pattern ID_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,30}");

    private record Reply(int code, Object body) {
        static Reply ok(Object body) { return new Reply(200, body); }
        static Reply fail(int code, String message) { return new Reply(code, Map.of("error", message)); }
    }

    private final SimulatorManager sim;

    public SimulatorApi(HttpServer http, SimulatorManager sim) {
        this.sim = sim;
        // The longest matching path wins, so this takes precedence over "/api/"
        http.createContext("/api/simulator/", this::handle);
    }

    private void handle(HttpExchange ex) throws IOException {
        try {
            ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
            ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");

            String method = ex.getRequestMethod();
            if (method.equals("OPTIONS")) { send(ex, 204, ""); return; }

            String rest = ex.getRequestURI().getPath().substring("/api/simulator/".length());
            String[] seg = rest.isEmpty() ? new String[0] : rest.split("/");
            Reply r = route(method, seg, parseQuery(ex.getRequestURI().getRawQuery()));
            send(ex, r.code(), Json.stringify(r.body()));

        } catch (Exception e) {
            System.out.println("[SIM-API] Error: " + e);
            send(ex, 500, Json.stringify(Map.of("error", "Internal server error")));
        } finally {
            ex.close();
        }
    }

    private Reply route(String method, String[] seg, Map<String, String> q) {
        if (seg.length == 0 || !seg[0].equals("devices")) return Reply.fail(404, "Not found");

        if (seg.length == 1) {
            if (method.equals("GET")) return Reply.ok(overview());
            if (method.equals("POST")) return create(q);
            return Reply.fail(405, "Method not allowed");
        }

        String id = URLDecoder.decode(seg[1], StandardCharsets.UTF_8).toUpperCase();
        SimulatedDevice d = sim.get(id);

        if (seg.length == 2) {
            if (method.equals("GET")) {
                return d == null ? Reply.fail(404, "No such simulated device: " + id) : Reply.ok(d.toMap());
            }
            if (method.equals("DELETE")) {
                if (d == null) return Reply.fail(404, "No such simulated device: " + id);
                d.disconnect();
                sim.remove(id);
                return Reply.ok(Map.of("removed", id));
            }
            return Reply.fail(405, "Method not allowed");
        }

        if (seg.length == 3 && method.equals("POST")) {
            if (d == null) return Reply.fail(404, "No such simulated device: " + id);
            return action(d, seg[2], q);
        }
        return Reply.fail(404, "Not found");
    }

    private Object overview() {
        List<Object> devices = new ArrayList<>();
        for (SimulatedDevice d : sim.list()) devices.add(d.toMap());
        List<String> scenarios = new ArrayList<>();
        for (Scenario s : Scenario.values()) scenarios.add(s.name());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("scenarios", scenarios);
        m.put("devices", devices);
        return m;
    }

    private Reply create(Map<String, String> q) {
        String id = q.get("id");
        if (id == null || id.isBlank()) {
            id = sim.nextFreeId();
            if (id == null) return Reply.fail(409, "No free device IDs");
        } else {
            id = id.trim().toUpperCase();
        }
        // IDs go into the TCP protocol, so '|' and newlines must never be allowed
        if (!ID_PATTERN.matcher(id).matches()) {
            return Reply.fail(400, "Invalid device ID (letters, digits, _ and - only, max 30 characters)");
        }
        Scenario sc = parseScenario(q.get("scenario"), Scenario.NORMAL);
        if (sc == null) return Reply.fail(400, unknownScenario());
        if (sim.size() >= MAX_DEVICES) return Reply.fail(409, "Device limit reached (" + MAX_DEVICES + ")");

        SimulatedDevice d = sim.create(id);
        if (d == null) return Reply.fail(409, "Device already exists: " + id);
        d.setScenario(sc);
        return Reply.ok(d.toMap());
    }

    private Reply action(SimulatedDevice d, String name, Map<String, String> q) {
        switch (name) {
            case "connect" -> {
                String err = d.connect();
                if (err != null) return Reply.fail(409, err);
            }
            case "disconnect" -> d.disconnect();
            case "start" -> {
                Scenario sc = parseScenario(q.get("scenario"), d.getScenario());
                if (sc == null) return Reply.fail(400, unknownScenario());
                int delay = intParam(q, "delay", d.getDelayMs(), 50, 10000);
                String err = d.startSimulation(sc, delay);
                if (err != null) return Reply.fail(409, err);
            }
            case "stop" -> d.stopSimulation();
            case "burst" -> {
                Scenario sc = parseScenario(q.get("scenario"), Scenario.MIXED);
                if (sc == null) return Reply.fail(400, unknownScenario());
                int count = intParam(q, "count", 10, 1, 50);
                String err = d.burst(sc, count);
                if (err != null) return Reply.fail(409, err);
            }
            default -> {
                return Reply.fail(404, "Unknown action: " + name);
            }
        }
        return Reply.ok(d.toMap());
    }

    // ---------- helpers ----------

    // Missing value -> the default. Unknown name -> null (caller reports an error).
    private static Scenario parseScenario(String raw, Scenario def) {
        if (raw == null || raw.isBlank()) return def;
        try {
            return Scenario.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String unknownScenario() {
        return "Unknown scenario. Use: NORMAL, WARNINGS, ERRORS, SUSPICIOUS, MIXED";
    }

    private static int intParam(Map<String, String> q, String key, int def, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(q.get(key))));
        } catch (NumberFormatException e) {
            return def;
        }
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
}