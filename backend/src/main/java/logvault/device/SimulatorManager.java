package logvault.device;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import logvault.client.SimulatedDevice;

// Registry of the simulated devices that the dashboard has created.
public class SimulatorManager {

    private final Map<String, SimulatedDevice> devices = new TreeMap<>();

    // First unused DEVICE_01, DEVICE_02, ... or null if none are free
    public synchronized String nextFreeId() {
        for (int i = 1; i < 1000; i++) {
            String id = String.format("DEVICE_%02d", i);
            if (!devices.containsKey(id)) return id;
        }
        return null;
    }

    // Returns null if the ID is already taken
    public synchronized SimulatedDevice create(String id) {
        if (devices.containsKey(id)) return null;
        SimulatedDevice d = new SimulatedDevice(id);
        devices.put(id, d);
        return d;
    }

    public synchronized SimulatedDevice get(String id) { return devices.get(id); }
    public synchronized SimulatedDevice remove(String id) { return devices.remove(id); }
    public synchronized int size() { return devices.size(); }
    public synchronized List<SimulatedDevice> list() { return new ArrayList<>(devices.values()); }

    // Called on backend shutdown: say a clean BYE for every device
    public void shutdown() {
        for (SimulatedDevice d : list()) d.disconnect();
    }
}