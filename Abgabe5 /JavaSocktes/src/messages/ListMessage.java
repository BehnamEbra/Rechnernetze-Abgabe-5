package messages;

import coded.Message;

// Message um alle online User zu sehen
// Format: LIST (keine Parameter)
public class ListMessage implements Message {
    public static final String TYPE = "LIST";

    @Override
    public String encodePayload() { return TYPE; }

    @Override
    public String getType() { return TYPE; }

    // Parst "LIST" -> ListMessage (einfach, keine Parameter)
    public static ListMessage decode(String[] parts) {
        if (parts.length != 1) throw new IllegalArgumentException("Format: LIST");
        return new ListMessage();
    }
}