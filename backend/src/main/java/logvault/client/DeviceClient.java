package logvault.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

import logvault.client.LogGenerator.Scenario;

public class DeviceClient {

    public static void main(String[] args) {
        if (args.length < 1) {
            System.out.println("Usage: java logvault.client.DeviceClient <DEVICE_ID> [count] [scenario] [delayMs]");
            System.out.println("Scenarios: normal, warnings, errors, suspicious, mixed");
            return;
        }
        String deviceId = args[0];
        int count = (args.length > 1) ? Integer.parseInt(args[1]) : 10;
        Scenario scenario = Scenario.MIXED;
        if (args.length > 2) {
            try {
                scenario = Scenario.valueOf(args[2].toUpperCase());
            } catch (IllegalArgumentException e) {
                System.out.println("Unknown scenario '" + args[2] + "', using MIXED.");
            }
        }
        int delayMs = (args.length > 3) ? Integer.parseInt(args[3]) : 1000;
        LogGenerator generator = new LogGenerator();

        try (Socket socket = new Socket("127.0.0.1", 5003)) {
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));

            out.println("HELLO|" + deviceId);
            String reply = in.readLine();
            System.out.println("[" + deviceId + "] server replied: " + reply);
            if (reply == null || !reply.startsWith("WELCOME")) {
                System.out.println("[" + deviceId + "] not accepted, exiting.");
                return;
            }

            for (int i = 1; i <= count; i++) {
                String[] log = generator.next(scenario);
                out.println("LOG|" + log[0] + "|" + log[1]);
                String ack = in.readLine();
                System.out.println("[" + deviceId + "] sent " + log[0] + " - " + log[1] + "  -> " + ack);
                Thread.sleep(delayMs);
            }

            out.println("BYE");
            System.out.println("[" + deviceId + "] finished, disconnected.");

        } catch (IOException | InterruptedException e) {
            System.out.println("[" + deviceId + "] ERROR: " + e.getMessage());
        }
    }
}