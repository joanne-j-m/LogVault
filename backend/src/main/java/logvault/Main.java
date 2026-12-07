package logvault;

import java.io.IOException;

import logvault.api.ApiServer;
import logvault.api.SimulatorApi;
import logvault.device.SimulatorManager;
import logvault.server.LogServer;

// Starts the TCP log server AND the HTTP API in one program, sharing the same services.
public class Main {

    public static void main(String[] args) throws IOException {
        LogServer tcp = new LogServer();
        ApiServer api = new ApiServer(tcp);              // read endpoints (same LogServer object)
        SimulatorManager sim = new SimulatorManager();
        new SimulatorApi(api.getHttpServer(), sim);      // control endpoints

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            sim.shutdown();      // devices disconnect cleanly first
            api.stop();
            tcp.stop();
        }));

        Thread tcpThread = new Thread(() -> {
            try {
                tcp.start();
            } catch (IOException e) {
                System.out.println("[FATAL] Could not start TCP server on port " + LogServer.PORT
                        + ": " + e.getMessage());
                System.out.println("Is another LogVault server still running?");
                System.exit(1);
            }
        }, "tcp-accept");
        tcpThread.start();

        api.start();
    }
}