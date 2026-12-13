import java.util.logging.Level;
import java.util.logging.Logger;

public final class AppLog {
    private static final Logger LOGGER = Logger.getLogger("MessagingApp");

    private AppLog() {
    }

    public static void info(String event, Object... fields) {
        log(Level.INFO, event, null, fields);
    }

    public static void warning(String event, Object... fields) {
        log(Level.WARNING, event, null, fields);
    }

    public static void failure(String event, Throwable error, Object... fields) {
        log(Level.SEVERE, event, error, fields);
    }

    private static void log(Level level, String event, Throwable error, Object... fields) {
        StringBuilder message = new StringBuilder("{\"event\":");
        appendJsonString(message, event);
        for (int i = 0; i + 1 < fields.length; i += 2) {
            message.append(',');
            appendJsonString(message, String.valueOf(fields[i]));
            message.append(':');
            appendJsonValue(message, fields[i + 1]);
        }
        if (error != null) {
            message.append(",\"error_type\":");
            appendJsonString(message, error.getClass().getName());
            message.append(",\"error_message\":");
            appendJsonString(message, error.getMessage());
        }
        message.append('}');
        LOGGER.log(level, message.toString(), error);
    }

    private static void appendJsonValue(StringBuilder output, Object value) {
        if (value == null) {
            output.append("null");
        } else if (value instanceof Number || value instanceof Boolean) {
            output.append(value);
        } else {
            appendJsonString(output, String.valueOf(value));
        }
    }

    private static void appendJsonString(StringBuilder output, String value) {
        output.append('"');
        if (value != null) {
            for (int i = 0; i < value.length(); i++) {
                char character = value.charAt(i);
                switch (character) {
                    case '"':
                        output.append("\\\"");
                        break;
                    case '\\':
                        output.append("\\\\");
                        break;
                    case '\b':
                        output.append("\\b");
                        break;
                    case '\f':
                        output.append("\\f");
                        break;
                    case '\n':
                        output.append("\\n");
                        break;
                    case '\r':
                        output.append("\\r");
                        break;
                    case '\t':
                        output.append("\\t");
                        break;
                    default:
                        if (character < 0x20) {
                            output.append(String.format("\\u%04x", (int) character));
                        } else {
                            output.append(character);
                        }
                }
            }
        }
        output.append('"');
    }
}
