package messages;

import coded.Message;

// Message um jemanden zu einem Chat einzuladen
// Format: INVITE <username_den_ich_einlade>
public class InviteMessage implements Message {
    public static final String TYPE = "INVITE";
    private final String targetUser; // Wen will ich einladen?

    public InviteMessage(String targetUser) {
        this.targetUser = targetUser;
    }

    public String getTargetUser() {
        return targetUser;
    }

    @Override
    public String encodePayload() { return TYPE + " " + targetUser; }

    @Override
    public String getType() { return TYPE; }

    // Parst "INVITE bob" -> InviteMessage mit targetUser="bob"
    public static InviteMessage decode(String[] parts) {
        if (parts.length != 2) throw new IllegalArgumentException("Format: INVITE <user>");
        return new InviteMessage(parts[1]);
    }
}