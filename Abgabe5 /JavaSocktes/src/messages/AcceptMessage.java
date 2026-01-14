package messages;

import coded.Message;

// Message wenn jemand eine Chat-Einladung annimmt
// Format: ACCEPT <username_des_einladers>
public class AcceptMessage implements Message {
    public static final String TYPE = "ACCEPT";
    private final String inviterUser; // Wer hat mich eingeladen?

    public AcceptMessage(String inviterUser) {
        this.inviterUser = inviterUser;
    }

    public String getInviterUser() {
        return inviterUser;
    }

    @Override
    public String encodePayload() {
        return TYPE + " " + inviterUser;
    }

    @Override
    public String getType() {
        return TYPE;
    }

    // Parst "ACCEPT alice" -> AcceptMessage mit inviterUser="alice"
    public static AcceptMessage decode(String[] parts) {
        if (parts.length != 2)
            throw new IllegalArgumentException("Format: ACCEPT <user>");
        return new AcceptMessage(parts[1]);
    }
}