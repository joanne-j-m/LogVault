package logvault.device;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// Tracks every device the server has seen. It is updated by ClientHandler
// (the TCP side), so "connected" always reflects a REAL socket connection.
public class DeviceManager {

    // A read-only snapshot of one device. A Java "record" is a short way
    // to write a simple, unchangeable data holder.
    public record DeviceInfo(String id, String ip, boolean connected,
                             long connectedAt, long disconnectedAt,
                             int totalLogs, int info, int warning, int error, int critical) {

        // While connected: time since connecting. After: length of the last session.
        public long durationSeconds() {
            if (connectedAt == 0) return 0;
            long end = connected ? System.currentTimeMillis() : disconnectedAt;
            return Math.max(0, (end - connectedAt) / 1000);
        }
    }

    // Mutable internal record, never given out directly
    private static class Entry {
        String ip = "";
        boolean connected;
        long connectedAt, disconnectedAt;
        int total, info, warning, error, critical;
    }

    private final Map<String, Entry> entries = new TreeMap<>();

    public synchronized void onConnected(String id, String ip) {
        Entry e = entries.computeIfAbsent(id, k -> new Entry());
        e.ip = ip;
        e.connected = true;
        e.connectedAt = System.currentTimeMillis();
    }

    public synchronized void onDisconnected(String id) {
        Entry e = entries.get(id);
        if (e != null && e.connected) {
            e.connected = false;
            e.disconnectedAt = System.currentTimeMillis();
        }
    }

    public synchronized void onLog(String id, String severity) {
        Entry e = entries.get(id);
        if (e == null) return;
        e.total++;
        switch (severity) {
            case "INFO" -> e.info++;
            case "WARNING" -> e.warning++;
            case "ERROR" -> e.error++;
            case "CRITICAL" -> e.critical++;
            default -> { }
        }
    }

    private DeviceInfo snapshot(String id, Entry e) {
        return new DeviceInfo(id, e.ip, e.connected, e.connectedAt, e.disconnectedAt,
                e.total, e.info, e.warning, e.error, e.critical);
    }

    public synchronized List<DeviceInfo> getAll() {
        List<DeviceInfo> list = new ArrayList<>();
        for (Map.Entry<String, Entry> en : entries.entrySet()) {
            list.add(snapshot(en.getKey(), en.getValue()));
        }
        return list;
    }

    // null if the device has never connected
    public synchronized DeviceInfo get(String id) {
        Entry e = entries.get(id);
        return e == null ? null : snapshot(id, e);
    }
}