package logvault.logs;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

// One stored log event. Immutable: fields never change after creation.
public class LogRecord {

    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final LocalDateTime timestamp;
    private final String deviceId;
    private final String severity;
    private final String message;

    public LogRecord(String deviceId, String severity, String message) {
        this.timestamp = LocalDateTime.now();   // assigned by the SERVER on receipt
        this.deviceId = deviceId;
        this.severity = severity;
        this.message = message;
    }

    public LocalDateTime getTimestamp() { return timestamp; }
    public String getTimestampText()    { return timestamp.format(FMT); }
    public String getDeviceId()         { return deviceId; }
    public String getSeverity()         { return severity; }
    public String getMessage()          { return message; }

    // CSV line: timestamp,device,severity,"message"
    // The message is quoted and any " inside it is doubled, so commas can't break the format.
    public String toCsvLine() {
        return getTimestampText() + "," + deviceId + "," + severity + ",\""
                + message.replace("\"", "\"\"") + "\"";
    }
}