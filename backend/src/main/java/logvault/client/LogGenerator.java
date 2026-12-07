package logvault.client;

import java.util.Random;

// Produces simulated log events. NOTE: these are simulated application events,
// not real operating-system logs.
public class LogGenerator {

    public enum Scenario {
        // cumulative percentages: below 'info' -> INFO, below 'warning' -> WARNING,
        // below 'error' -> ERROR, anything else -> CRITICAL
        NORMAL(90, 100, 100),
        WARNINGS(30, 90, 100),
        ERRORS(20, 40, 100),
        SUSPICIOUS(10, 30, 60),
        MIXED(60, 80, 90);

        final int info, warning, error;
        Scenario(int info, int warning, int error) {
            this.info = info;
            this.warning = warning;
            this.error = error;
        }
    }

    private static final String[] INFO = {
            "Application started", "User logged in",
            "Connection established", "Data transmission successful"};
    private static final String[] WARNING = {
            "High memory usage", "Unusually high network traffic",
            "Repeated login attempts", "Slow response time"};
    private static final String[] ERROR = {
            "Database connection failed", "Application crashed",
            "Request failed", "Connection interrupted"};
    private static final String[] CRITICAL = {
            "Multiple failed login attempts", "Repeated critical errors",
            "Suspicious activity detected"};

    private final Random random = new Random();

    // Returns {severity, message}
    public String[] next(Scenario scenario) {
        int r = random.nextInt(100);
        String severity;
        String[] pool;
        if (r < scenario.info)         { severity = "INFO";     pool = INFO; }
        else if (r < scenario.warning) { severity = "WARNING";  pool = WARNING; }
        else if (r < scenario.error)   { severity = "ERROR";    pool = ERROR; }
        else                           { severity = "CRITICAL"; pool = CRITICAL; }
        return new String[]{severity, pool[random.nextInt(pool.length)]};
    }
}