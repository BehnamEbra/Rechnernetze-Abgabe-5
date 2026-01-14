package messages;

import coded.Message;

// Erfolgs-Message vom Server
// Format: OK <text> - z.B. "OK LOGIN" oder "OK INVITE an alice"
// Der Text kann mehrere Wörter haben, deshalb müssen wir alle Teile nach "OK" zusammenfügen
public class OkMessage implements Message {
    public static final String TYPE = "OK";
    private final String text; // z.B. "LOGIN" oder "INVITE an alice"

    public OkMessage(String text) {
        this.text = text;
    }

    public String getText() {
        return text;
    }

    @Override
    public String encodePayload() { return TYPE + " " + text; }

    @Override
    public String getType() { return TYPE; }

    // Parst "OK LOGIN" oder "OK INVITE an alice" -> OkMessage
    // Wichtig: Text kann mehrere Wörter sein, deshalb alles nach "OK" zusammenfügen
    public static OkMessage decode(String[] parts) {
        if (parts.length < 2) throw new IllegalArgumentException("Format: OK <text>");
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < parts.length; i++) {
            if (i > 1) sb.append(" ");
            sb.append(parts[i]);
        }
        return new OkMessage(sb.toString());
    }
}