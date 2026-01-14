package messages;

import coded.Message;

// Message wenn jemand eine Chat-Einladung ablehnt
// Format: DECLINE <username_des_einladers>
public class DeclineMessage implements Message {
    public static final String TYPE = "DECLINE";
    private final String inviterUser; // Wer hat mich eingeladen (den ich ablehne)?

    public DeclineMessage(String inviterUser) {
        this.inviterUser = inviterUser;
    }

    public String getInviterUser() {
        return inviterUser;
    }

    @Override
    public String encodePayload() { return TYPE + " " + inviterUser; }

    @Override
    public String getType() { return TYPE; }

    // Parst "DECLINE alice" -> DeclineMessage mit inviterUser="alice"
    public static DeclineMessage decode(String[] parts) {
        if (parts.length != 2) throw new IllegalArgumentException("Format: DECLINE <user>");
        return new DeclineMessage(parts[1]);
    }
}