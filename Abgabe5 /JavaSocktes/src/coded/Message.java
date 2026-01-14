package coded;

// Basis-Interface für alle Message-Typen (LOGIN, INVITE, etc.)
// Jede Message kann sich selbst encoden und ihren Typ sagen
public interface Message {
    // Gibt die Nachricht als String zurück, z.B. "LOGIN alice pass123"
    // Wird vom Server/Client verwendet um über TCP zu senden
    String encodePayload();

    // Der Typ der Nachricht, z.B. "LOGIN" oder "INVITE"
    // Brauchen wir um zu wissen welche Message-Klasse wir decoden müssen
    String getType();

    // Länge der encodeten Nachricht - manchmal nützlich für Protokolle
    // Default-Implementierung reicht für uns
    default int getLength() {
        return encodePayload().length();
    }

}
