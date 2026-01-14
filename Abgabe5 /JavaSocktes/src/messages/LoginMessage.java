package messages;

import coded.Message;

// Message zum Einloggen
// Format: LOGIN <username> <passwort>
public class LoginMessage implements Message {
    public static final String TYPE = "LOGIN";

    private final String username;
    private final String passwort;

    public LoginMessage(String username, String passwort) {
        this.username = username;
        this.passwort = passwort;
    }

    public String getUsername() { return username; }
    public String getPasswort() { return passwort; }

    @Override
    public String encodePayload() {
        return TYPE + " " + username + " " + passwort;
    }

    @Override
    public String getType() { return TYPE; }

    // Parst "LOGIN alice pass123" -> LoginMessage
    public static LoginMessage decode(String[] parts) {
        if (parts.length != 3) {
            throw new IllegalArgumentException("Format: LOGIN <username> <passwort>");
        }else{
        return new LoginMessage(parts[1], parts[2]);
    }
}
}
