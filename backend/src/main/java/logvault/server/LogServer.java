package logvault.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import logvault.device.DeviceManager;
import logvault.logs.LogHandler;
import logvault.monitoring.AlertManager;
import logvault.monitoring.RiskAnalyzer;

public class LogServer {

    public static final int PORT = 5003;

    private final ExecutorService pool = Executors.newFixedThreadPool(50);
    private final ConcurrentHashMap<String, ClientHandler> devices = new ConcurrentHashMap<>();

    // Shared services used by every client handler AND by the HTTP API
    private final LogHandler logHandler;
    private final RiskAnalyzer riskAnalyzer = new RiskAnalyzer();
    private final AlertManager alertManager;
    private final DeviceManager deviceManager = new DeviceManager();

    private ServerSocket serverSocket;
    private volatile boolean running = true;

    public LogServer() throws IOException {
        this.logHandler = new LogHandler(Path.of("logs", "received_logs.txt"));
        this.alertManager = new AlertManager(Path.of("logs", "alerts.txt"));
    }

    public LogHandler getLogHandler() { return logHandler; }
    public RiskAnalyzer getRiskAnalyzer() { return riskAnalyzer; }
    public AlertManager getAlertManager() { return alertManager; }
    public DeviceManager getDeviceManager() { return deviceManager; }
    public boolean isRunning() { return running; }

    public void start() throws IOException {
        serverSocket = new ServerSocket(PORT);
        System.out.println("LOGVAULT CENTRAL SERVER");
        System.out.println();
        System.out.println("Server started on port " + PORT + ".");
        System.out.println("Logs are stored in: logs/received_logs.txt");
        System.out.println("Alerts are stored in: logs/alerts.txt");
        System.out.println("Waiting for incoming connections...");
        System.out.println();

        while (running) {
            try {
                Socket socket = serverSocket.accept();
                System.out.println("[SOCKET] New client connection accepted.");
                pool.submit(new ClientHandler(socket, this));
            } catch (IOException e) {
                if (running) {
                    System.out.println("[SERVER] Accept error: " + e.getMessage());
                }
            }
        }
    }

    public boolean registerDevice(String deviceId, ClientHandler handler) {
        return devices.putIfAbsent(deviceId, handler) == null;
    }

    public void unregisterDevice(String deviceId, ClientHandler handler) {
        devices.remove(deviceId, handler);
    }

    public void stop() {
        running = false;
        System.out.println();
        System.out.println("[SERVER] Shutting down...");
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (IOException ignored) { }
        for (ClientHandler h : devices.values()) {
            h.close();
        }
        pool.shutdownNow();

        System.out.println("[SUMMARY] Total logs stored this session: " + logHandler.getTotalLogs());
        System.out.println("[SUMMARY] By severity: " + logHandler.getSeverityCounts());
        System.out.println("[SUMMARY] By device:   " + logHandler.getDeviceCounts());
        System.out.println("[SUMMARY] Invalid records rejected: " + logHandler.getInvalidCount());
        System.out.println("[SUMMARY] Alerts raised: " + alertManager.getTotalAlerts());
        System.out.println("[SUMMARY] Device risks: " + riskAnalyzer.getAllDeviceRisks());
        System.out.println("[SUMMARY] Overall network risk: " + riskAnalyzer.getOverallRisk() + "%");
        logHandler.close();
        alertManager.close();
    }

    // Still works on its own (TCP only) if you want to demo just the sockets
    public static void main(String[] args) throws IOException {
        LogServer server = new LogServer();
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        server.start();
    }
}