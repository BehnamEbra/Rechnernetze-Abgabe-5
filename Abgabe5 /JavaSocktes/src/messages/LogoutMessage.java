package messages;

import coded.Message;

// Message zum Ausloggen
// Format: LOGOUT (keine Parameter)
public class LogoutMessage implements Message {
    public static final String TYPE = "LOGOUT";

    @Override
    public String encodePayload() { return TYPE; }

    @Override
    public String getType() { return TYPE; }

    // Parst "LOGOUT" -> LogoutMessage
    public static LogoutMessage decode(String[] parts) {
        if (parts.length != 1) throw new IllegalArgumentException("Format: LOGOUT");
        return new LogoutMessage();
    }
}