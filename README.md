# LogVault

**Centralized Log Collection, Network Monitoring and Risk Analysis System**

LogVault is a Computer Networks project. Simulated devices connect to one central Java server over **real TCP sockets** and send log events. The server identifies each device, validates and timestamps every log, stores it centrally, calculates risk scores, raises alerts, and exposes everything to a React dashboard through a separate Java HTTP API.

> The logs are **simulated application events** (for example "High memory usage" or "Database connection failed"). They are not real operating-system logs.

---

## 1. Architecture

```
 React Dashboard (browser, port 5173)
        |   fetch() polling every 2 s + control commands (HTTP/JSON)
        v
 +------------------- ONE Java program (logvault.Main) -------------------+
 |                                                                        |
 |  ApiServer + SimulatorApi (HTTP, port 8080)                            |
 |      | reads                         | commands                        |
 |      v                               v                                 |
 |  SHARED SERVICES (thread-safe)    SimulatorManager                     |
 |   LogHandler    DeviceManager        -> SimulatedDevice (thread)       |
 |   RiskAnalyzer  AlertManager              | new Socket(...)            |
 |      ^                                    |                            |
 |      | writes                             |                            |
 |  LogServer (ServerSocket, TCP port 5003) <-+                           |
 |      one ClientHandler per connection (ExecutorService, 50 threads)    |
 +------------------------------------------------------------------------+
        ^
        |  real TCP connections
   DeviceClient (standalone process, run from a terminal)
```

- **Device to server:** pure TCP (`Socket` and `ServerSocket`). Every log, from the dashboard or from a terminal, travels this way.
- **Dashboard to backend:** HTTP and JSON, using Java's built-in `com.sun.net.httpserver.HttpServer`. No framework is needed.
- **One application:** the TCP server and the HTTP API run in the same JVM and share the same service objects, so what the API shows is exactly what the TCP server received.
- **Dashboard buttons never fabricate logs.** A click tells a Java `SimulatedDevice` to open a socket and send logs. The server receives, stores and scores them like any other client.

## 2. Technology

| Part | Technology |
|---|---|
| Backend (everything) | Java 21: sockets, `ExecutorService`, `HttpServer`, file I/O |
| Storage | CSV text files in `backend/logs/` |
| Frontend | React, Vite, Recharts, lucide-react (JavaScript/JSX and CSS) |

There is **no Python anywhere**. Node.js and npm are used only to run the React frontend. The backend uses no external libraries.

## 3. Project structure

```
LogVault/
  README.md
  build-backend.bat  start-backend.bat  start-frontend.bat  start-all.bat
  backend/
    src/main/java/logvault/
      Main.java                  starts TCP server + HTTP API together
      server/    LogServer.java        ServerSocket, accept loop, thread pool
                 ClientHandler.java    one per connection: protocol, validation
      client/    DeviceClient.java     standalone TCP device (own terminal)
                 SimulatedDevice.java  controllable TCP device (used by the dashboard)
                 LogGenerator.java     scenario-based event generator
      device/    DeviceManager.java    connection status of devices the server has seen
                 SimulatorManager.java registry of dashboard-created devices
      logs/      LogRecord.java        one stored log event
                 LogHandler.java       central synchronized store (memory + CSV)
      monitoring/ RiskAnalyzer.java    risk scoring
                  AlertManager.java    alert rules, cooldown, alerts.txt
      api/       ApiServer.java        read endpoints
                 SimulatorApi.java     control endpoints
                 Json.java             small JSON writer
    logs/        received_logs.txt, alerts.txt   (created at run time)
    out/         compiled classes
  frontend/
    src/
      App.jsx  main.jsx  index.css
      pages/       Overview, Devices, DeviceDetail, Simulator, Logs, AlertsRisk
      components/  Sidebar, TopBar, StatCard, DeviceCard, RecentAlerts, ActivityFeed
      charts/      ActivityChart, SeverityChart, DeviceChart, RiskGauge, RiskBarChart
      services/    api.js        all backend calls
      hooks/       usePolling.js
      utils/       format.js
```

Java package names match folder names: `logvault/server/LogServer.java` is the class `logvault.server.LogServer`.

## 4. Requirements

- Windows 10/11 (the scripts are `.bat` files; the Java and React code is portable)
- JDK 21 (`java -version` and `javac -version` must both say 21)
- Node.js LTS and npm (`node -v`, `npm -v`)
- VS Code (optional, recommended)

## 5. Running

**Easiest:** double-click `start-all.bat`. It compiles and starts the backend, starts the frontend and opens http://localhost:5173.

**Manually, in two terminals:**

```
cd LogVault\backend
javac -d out (Get-ChildItem -Recurse src -Filter *.java).FullName
java -cp out logvault.Main
```

```
cd LogVault\frontend
npm install
npm run dev
```

| Port | Used for |
|---|---|
| 5003 | TCP log server |
| 8080 | HTTP API |
| 5173 | React dev server |

**Run a device as an independent TCP client (no dashboard needed):**

```
java -cp out logvault.client.DeviceClient DEVICE_77 20 mixed 500
```

Arguments: `DEVICE_ID  count  scenario  delayMs`. Scenarios: `normal`, `warnings`, `errors`, `suspicious`, `mixed`.

**Stop:** press Ctrl+C in each window. The backend disconnects its devices cleanly and prints a summary.

## 6. TCP protocol

One message per line (newline-delimited), fields separated by `|`. `BufferedReader.readLine()` returns exactly one complete message, so message boundaries stay correct however the network splits the bytes.

| Direction | Message | Meaning |
|---|---|---|
| Client to server | `HELLO\|DEVICE_01` | Identify (must be the first message) |
| Server to client | `WELCOME\|DEVICE_01` or `REJECT\|reason` | Accepted, or refused (bad handshake or duplicate ID) |
| Client to server | `LOG\|WARNING\|High memory usage` | One log event |
| Server to client | `ACK` or `ERR\|reason` | Stored, or invalid |
| Client to server | `BYE` | Clean disconnect |

Validation: severity must be INFO, WARNING, ERROR or CRITICAL; the message must be non-blank and at most 200 characters; unknown message types are counted as invalid. The **server** assigns the timestamp. If a connection ends without `BYE`, the server reports an unexpected disconnect and raises an alert.

## 7. Concurrency and safety

- `ServerSocket.accept()` runs in one loop; each accepted `Socket` is handed to a `ClientHandler` running on an `ExecutorService` pool of 50 threads.
- Shared services (`LogHandler`, `RiskAnalyzer`, `AlertManager`, `DeviceManager`) use `synchronized` methods, so many device threads and the HTTP threads can use them safely. File writes happen inside the synchronized section, so lines never interleave.
- Device IDs are unique among connected devices (`ConcurrentHashMap.putIfAbsent`).
- Server shutdown closes the server socket, closes every client socket and stops the thread pool.

## 8. Risk model

Each device has a risk score from **0 to 100**.

```
weight:  INFO 0, WARNING 3, ERROR 8, CRITICAL 20
raw   =  sum( weight x 0.5 ^ (age / 60 s) )      events older than 5 minutes are dropped
risk  =  100 x (1 - e^(-raw / 40))               always between 0 and 100
```

An event loses half its influence every 60 seconds, so recent problems count more and risk falls back by itself. Many events add up, which covers frequency.

**Categories:** Low (below 25), Medium (25 to 49), High (50 to 74), Critical (75 and above).

**Network risk** = 0.6 x highest device risk + 0.4 x average device risk.

### Alert rules (each device and rule has a 20-second cooldown)

| Rule | Trigger | Level |
|---|---|---|
| CRITICAL_EVENT | any CRITICAL log | CRITICAL |
| SUSPICIOUS_ACTIVITY | 2 or more CRITICAL in 60 s | CRITICAL |
| REPEATED_ERRORS | 3 or more ERROR in 30 s | WARNING |
| WARNING_BURST | 5 or more WARNING in 30 s | WARNING |
| RISK_HIGH / RISK_CRITICAL | device risk rises into that category | WARNING / CRITICAL |
| UNEXPECTED_DISCONNECT | connection lost without BYE | WARNING |

## 9. HTTP API

Read endpoints (`GET`): `/api/health`, `/api/devices`, `/api/devices/{id}`, `/api/logs?severity=&device=&search=&limit=`, `/api/stats`, `/api/alerts?limit=`, `/api/risk`, `/api/timeline?minutes=&bucket=&device=`

Control endpoints (under `/api/simulator/`):

| Request | Action |
|---|---|
| `GET devices` | List simulated devices and scenarios |
| `POST devices?id=&scenario=` | Create a device |
| `POST devices/{id}/connect` | Open the real TCP connection |
| `POST devices/{id}/disconnect` | Send BYE and close |
| `POST devices/{id}/start?scenario=&delay=` | Start (or change) continuous logging |
| `POST devices/{id}/stop` | Stop logging, stay connected |
| `POST devices/{id}/burst?scenario=&count=` | Send a quick batch of events |
| `DELETE devices/{id}` | Disconnect and remove |

## 10. Dashboard features

- **Overview:** device counts, log totals, severity counts, network risk meter, log activity over time, severity donut, logs per device, recent alerts, live activity feed.
- **Devices:** table of every device the server has seen; click one for status, IP, connection duration, logs sent, severity split, log-frequency chart, risk, recent events and alerts.
- **Device Simulator:** add a device, connect and disconnect, start and stop, choose scenario and speed, generate normal, warning/error or suspicious events, remove.
- **Live Logs:** near-real-time table with severity and device filters, search, row limit and pause. Filtering runs in the Java backend.
- **Alerts & Risk:** risk gauge, risk per device, device risk table, alert history with filters, and a description of the scoring model.

All values come from the Java backend. The frontend contains no mock data.

## 11. Testing guide

1. **TCP without the dashboard:** run `DeviceClient DEVICE_77 12 mixed 500`. The backend window shows `[SOCKET]`, `[DEVICE]`, `[RECEIVE]`, `[LOG]` and `[RISK]` lines, and the device appears on the Devices page.
2. **Dashboard creates real sockets:** add a device with "Connect immediately". The backend prints the connection lines at the moment of the click.
3. **Concurrency:** start 10 devices at once (see the script in the project notes). Different `pool-1-thread-N` names appear. Compare `(Invoke-RestMethod http://localhost:8080/api/stats).totalLogs` with `(Get-Content backend\logs\received_logs.txt).Count - 1` after clearing the log files. The numbers must match.
4. **Disconnects:** press Ctrl+C on a terminal device. The server prints `disconnected UNEXPECTEDLY` and an `UNEXPECTED_DISCONNECT` alert appears. Reconnecting the same ID works.
5. **Invalid input:** send `LOG|BOGUS|x` or random text through a raw TCP client. It is rejected with `ERR`, counted as invalid, and shown on the Overview.
6. **Risk reacts:** switch a device from Normal to Errors to Suspicious. The meter, gauge, charts and alerts change. Stop the devices and wait; the risk decays.
7. **Shutdown and recovery:** Ctrl+C the backend. The dashboard shows "Backend unreachable"; restart it and the dashboard recovers on its own.
8. **Port conflict:** starting a second backend fails with "Address already in use" and leaves the first one running.
9. **Build check:** `npm run build` in `frontend` finishes without errors.

## 12. Suggested demo script (about 8 minutes)

1. **Start** with `start-all.bat`. Show the empty dashboard.
2. **Show the TCP core** in the code, opening in this order: `LogServer.java` (`ServerSocket`, `accept()`, `ExecutorService`), `ClientHandler.java` (`readLine()` framing, the HELLO handshake, validation), `DeviceClient.java` (`new Socket(...)`).
3. **Run a terminal device** (`DeviceClient DEVICE_77 ...`) next to the backend window to show real socket traffic, then show it on the dashboard.
4. **Add three devices** from the Simulator page with different behaviours. Point at the backend output as the buttons are clicked.
5. **Show monitoring:** risk meters, alerts, the Live Logs filters, a device detail page.
6. **Show storage:** open `backend/logs/received_logs.txt` and `alerts.txt`, and show `LogHandler.java` (synchronized writes).
7. **Show fault handling:** Ctrl+C a terminal device (unexpected disconnect alert), then stop the backend (dashboard banner) and restart it.

## 13. Known limitations

- The dashboard's counters, devices and risk start from zero when the backend restarts. The CSV files keep the full history but are not reloaded.
- Dashboard-created devices run inside the backend process, so a backend restart removes them. Terminal devices (`DeviceClient`) are separate processes.
- Events are simulated, not real operating-system logs.
- Everything runs on localhost with no authentication, which suits a lab or demo.
- The server keeps the newest 5000 logs and 500 alerts in memory.

## 14. Troubleshooting

| Problem | Fix |
|---|---|
| `java -version` shows 1.8 | Put the JDK 21 `bin` folder first in the Windows PATH and restart VS Code. |
| `Address already in use` | Another backend is running. Stop it with Ctrl+C in its window. |
| Dashboard says "Backend unreachable" | Start the backend and check that port 8080 is not blocked by a firewall. |
| `npm` scripts are blocked in PowerShell | Run `Set-ExecutionPolicy -Scope CurrentUser -ExecutionPolicy RemoteSigned`. |
| Changes in Java do not show up | Recompile with the `javac` command, then restart the backend. |