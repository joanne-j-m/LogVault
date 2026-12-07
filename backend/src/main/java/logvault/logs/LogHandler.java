package logvault.logs;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// The central log store. Shared by ALL client-handler threads, so every
// method is synchronized: only one thread can be inside at a time.
public class LogHandler {

    private static final int MAX_IN_MEMORY = 5000;   // keep only the newest 5000 in RAM

    private final ArrayDeque<LogRecord> records = new ArrayDeque<>();
    private final Map<String, Integer> severityCounts = new LinkedHashMap<>();
    private final Map<String, Integer> deviceCounts = new TreeMap<>();
    private final BufferedWriter writer;
    private int totalLogs = 0;
    private int invalidCount = 0;
    private boolean closed = false;

    public LogHandler(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        boolean isNew = !Files.exists(file) || Files.size(file) == 0;
        // APPEND: old logs are kept between runs
        writer = Files.newBufferedWriter(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        if (isNew) {
            writer.write("timestamp,device_id,severity,message");
            writer.newLine();
            writer.flush();
        }
        for (String s : new String[]{"INFO", "WARNING", "ERROR", "CRITICAL"}) {
            severityCounts.put(s, 0);
        }
    }

    // Create a record, store it in memory and append it to the file.
    public synchronized LogRecord add(String deviceId, String severity, String message) {
        LogRecord rec = new LogRecord(deviceId, severity, message);

        records.addLast(rec);
        if (records.size() > MAX_IN_MEMORY) {
            records.removeFirst();
        }
        totalLogs++;
        severityCounts.merge(severity, 1, Integer::sum);
        deviceCounts.merge(deviceId, 1, Integer::sum);

        if (!closed) {
            try {
                writer.write(rec.toCsvLine());
                writer.newLine();
                writer.flush();          // push to disk immediately
            } catch (IOException e) {
                System.out.println("[STORAGE] Could not write log to file: " + e.getMessage());
            }
        }
        return rec;
    }

    public synchronized void recordInvalid() { invalidCount++; }

    public synchronized int getTotalLogs()   { return totalLogs; }
    public synchronized int getInvalidCount(){ return invalidCount; }

    // Copies are returned so callers can't modify our internal data.
    public synchronized Map<String, Integer> getSeverityCounts() { return new LinkedHashMap<>(severityCounts); }
    public synchronized Map<String, Integer> getDeviceCounts()   { return new TreeMap<>(deviceCounts); }

    // Newest n records, newest first
    public synchronized List<LogRecord> getRecent(int n) {
        List<LogRecord> all = new ArrayList<>(records);
        List<LogRecord> result = new ArrayList<>();
        for (int i = all.size() - 1; i >= 0 && result.size() < n; i--) {
            result.add(all.get(i));
        }
        return result;
    }

    public synchronized void close() {
        closed = true;
        try { writer.close(); } catch (IOException ignored) { }
    }
}