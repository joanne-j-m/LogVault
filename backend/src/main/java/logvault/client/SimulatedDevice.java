package logvault.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import logvault.client.LogGenerator.Scenario;

// A device client that can be controlled at runtime (by the HTTP API).
// It talks to the central server over a REAL TCP socket, using the same
// HELLO / LOG / BYE protocol as DeviceClient.
public class SimulatedDevice {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 5003;
    private static final int TIMEOUT_MS = 5000;

    private final String id;
    private final LogGenerator generator = new LogGenerator();
    private final AtomicInteger sent = new AtomicInteger();

    // Only one thread may use the socket at a time (simulation thread, burst thread)
    private final Object ioLock = new Object();
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;

    private volatile boolean connected = false;
    private volatile Thread simThread = null;     // non-null while simulating
    private volatile Scenario scenario = Scenario.NORMAL;
    private volatile int delayMs = 1000;
    private volatile String lastError = "";

    public SimulatedDevice(String id) {
        this.id = id;
    }

    public String getId() { return id; }
    public boolean isConnected() { return connected; }
    public boolean isSimulating() { return simThread != null; }
    public Scenario getScenario() { return scenario; }
    public void setScenario(Scenario s) { this.scenario = s; }
    public int getDelayMs() { return delayMs; }

    // Opens the TCP connection and does the HELLO handshake.
    // Returns null on success, or an error message.
    public String connect() {
        synchronized (ioLock) {
            if (connected) return "Already connected";
            Socket s = new Socket();
            try {
                s.connect(new InetSocketAddress(HOST, PORT), TIMEOUT_MS);   // the real TCP handshake
                s.setSoTimeout(TIMEOUT_MS);
                PrintWriter w = new PrintWriter(s.getOutputStream(), true);
                BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream()));

                w.println("HELLO|" + id);
                String reply = r.readLine();
                if (reply == null || !reply.startsWith("WELCOME")) {
                    s.close();
                    lastError = "Server refused: " + (reply == null ? "connection closed" : reply);
                    return lastError;
                }
                socket = s;
                out = w;
                in = r;
                connected = true;
                sent.set(0);
                lastError = "";
                return null;
            } catch (IOException e) {
                try { s.close(); } catch (IOException ignored) { }
                lastError = "Could not connect: " + e.getMessage();
                return lastError;
            }
        }
    }

    // Sends one log and waits for the server's ACK. Returns true if accepted.
    public boolean sendLog(String severity, String message) {
        synchronized (ioLock) {
            if (!connected) return false;
            try {
                out.println("LOG|" + severity + "|" + message);
                if (out.checkError()) throw new IOException("write failed");
                String ack = in.readLine();
                if (ack == null) throw new IOException("server closed the connection");
                if (!ack.equals("ACK")) {
                    lastError = "Server replied: " + ack;
                    return false;
                }
                sent.incrementAndGet();
                return true;
            } catch (IOException e) {
                lastError = "Connection lost: " + e.getMessage();
                closeQuietly();
                return false;
            }
        }
    }

    // Clean disconnect: stop simulating, say BYE, close the socket.
    public void disconnect() {
        stopSimulation();
        synchronized (ioLock) {
            if (!connected) return;
            out.println("BYE");
            closeQuietly();
        }
    }

    // Starts continuous log generation. If already running, scenario and speed change live.
    public synchronized String startSimulation(Scenario s, int delay) {
        if (!connected) return "Device is not connected";
        scenario = s;
        delayMs = delay;
        if (simThread != null) return null;
        Thread t = new Thread(this::simulationLoop, "sim-" + id);
        t.setDaemon(true);
        simThread = t;      // set before start() so the loop sees itself as current
        t.start();
        return null;
    }

    public synchronized void stopSimulation() {
        Thread t = simThread;
        simThread = null;   // the loop notices this and ends
        if (t != null) t.interrupt();
    }

    // Sends 'count' events quickly, independent of the continuous simulation
    public String burst(Scenario s, int count) {
        if (!connected) return "Device is not connected";
        Thread t = new Thread(() -> {
            for (int i = 0; i < count && connected; i++) {
                String[] log = generator.next(s);
                sendLog(log[0], log[1]);
                try {
                    Thread.sleep(150);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "burst-" + id);
        t.setDaemon(true);
        t.start();
        return null;
    }

    private void simulationLoop() {
        Thread me = Thread.currentThread();
        try {
            while (simThread == me && connected) {
                String[] log = generator.next(scenario);
                sendLog(log[0], log[1]);
                Thread.sleep(delayMs);
            }
        } catch (InterruptedException ignored) {
        } finally {
            if (simThread == me) simThread = null;
        }
    }

    // Must be called while holding ioLock
    private void closeQuietly() {
        connected = false;
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) { }
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("deviceId", id);
        m.put("connected", connected);
        m.put("simulating", isSimulating());
        m.put("scenario", scenario.name());
        m.put("delayMs", delayMs);
        m.put("logsSent", sent.get());
        m.put("lastError", lastError);
        return m;
    }
}