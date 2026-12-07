package logvault.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Set;

import logvault.logs.LogRecord;
import logvault.monitoring.RiskAnalyzer;

public class ClientHandler implements Runnable {

    private static final Set<String> SEVERITIES = Set.of("INFO", "WARNING", "ERROR", "CRITICAL");
    private static final int MAX_MESSAGE_LENGTH = 200;

    private final Socket socket;
    private final LogServer server;
    private String deviceId = null;

    public ClientHandler(Socket socket, LogServer server) {
        this.socket = socket;
        this.server = server;
    }

    @Override
    public void run() {
        String ip = socket.getInetAddress().getHostAddress();
        boolean cleanExit = false;

        try (BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {

            String first = in.readLine();
            if (first == null || !first.startsWith("HELLO|") || first.substring(6).trim().isEmpty()) {
                out.println("REJECT|First message must be HELLO|DEVICE_ID");
                System.out.println("[REJECT] Connection from " + ip + " sent an invalid handshake.");
                return;
            }
            String id = first.substring(6).trim();

            if (!server.registerDevice(id, this)) {
                out.println("REJECT|Device ID already connected");
                System.out.println("[REJECT] " + id + " is already connected. Connection refused.");
                return;
            }
            deviceId = id;
            server.getDeviceManager().onConnected(deviceId, ip);
            out.println("WELCOME|" + id);
            System.out.println("[DEVICE] " + id + " connected.");
            System.out.println("[NETWORK] Client IP: " + ip + "  (handled by " + Thread.currentThread().getName() + ")");

            String line;
            while ((line = in.readLine()) != null) {
                if (line.equals("BYE")) {
                    cleanExit = true;
                    break;
                } else if (line.startsWith("LOG|")) {
                    handleLog(line, out);
                } else {
                    server.getLogHandler().recordInvalid();
                    out.println("ERR|Unknown message type");
                    System.out.println("[INVALID] " + deviceId + " sent unknown message: " + line);
                }
            }

        } catch (IOException e) {
            System.out.println("[ERROR] Connection problem with "
                    + (deviceId != null ? deviceId : ip) + ": " + e.getMessage());
        } finally {
            if (deviceId != null) {
                server.getDeviceManager().onDisconnected(deviceId);   // mark first...
                server.unregisterDevice(deviceId, this);              // ...then free the ID
                System.out.println(cleanExit
                        ? "[DEVICE] " + deviceId + " disconnected (clean BYE)."
                        : "[DEVICE] " + deviceId + " disconnected UNEXPECTEDLY.");
                if (!cleanExit && server.isRunning()) {
                    server.getAlertManager().deviceLostUnexpectedly(deviceId);
                }
            }
            close();
        }
    }

    // Expected format: LOG|SEVERITY|message
    private void handleLog(String line, PrintWriter out) {
        String[] parts = line.split("\\|", 3);
        if (parts.length < 3 || !SEVERITIES.contains(parts[1])
                || parts[2].isBlank() || parts[2].length() > MAX_MESSAGE_LENGTH) {
            server.getLogHandler().recordInvalid();
            out.println("ERR|Invalid log format");
            System.out.println("[INVALID] " + deviceId + " sent a malformed log: " + line);
            return;
        }

        // 1. Store centrally (server adds the timestamp)
        LogRecord rec = server.getLogHandler().add(deviceId, parts[1], parts[2]);
        server.getDeviceManager().onLog(deviceId, rec.getSeverity());
        System.out.println("[RECEIVE] Data received from " + deviceId + ".");
        System.out.println("[LOG] " + rec.getTimestampText() + " " + rec.getSeverity() + " - " + rec.getMessage());

        // 2. Monitor: update risk
        RiskAnalyzer risk = server.getRiskAnalyzer();
        risk.record(deviceId, rec.getSeverity());
        double deviceRisk = risk.getDeviceRisk(deviceId);
        System.out.println(String.format("[RISK] %s - %.1f%% (%s) | NETWORK - %.1f%%",
                deviceId, deviceRisk, RiskAnalyzer.category(deviceRisk), risk.getOverallRisk()));

        // 3. Apply alert rules
        server.getAlertManager().evaluate(deviceId, rec.getSeverity(), rec.getMessage(), risk);

        out.println("ACK");
    }

    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) { }
    }
}