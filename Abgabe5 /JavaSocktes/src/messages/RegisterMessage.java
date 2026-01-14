package messages;


import coded.Message;

// Message zum Registrieren eines neuen Users
// Format: REGISTER <username> <passwort>
// Beispiel: REGISTER alice pass123
public class RegisterMessage implements Message {
    public static final String TYPE = "REGISTER";

    private final String username;
    private final String passwort;

    public RegisterMessage(String username, String passwort) {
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

    // Parst "REGISTER alice pass123" -> RegisterMessage
    public static RegisterMessage decode(String[] parts) {
        if (parts.length != 3) {
            throw new IllegalArgumentException("Format: REGISTER <username> <passwort>");
        }
        return new RegisterMessage(parts[1], parts[2]);
    }
}