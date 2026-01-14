package client_server;

import messages.*;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ThreadedServer {

    private static final int PORT = 27999;

    // Alle registrierten User: username -> passwort
    private static final ConcurrentHashMap<String, String> users = new ConcurrentHashMap<>(); // relikt 

    private static final ConcurrentHashMap<String, byte[]> users2 = new ConcurrentHashMap<>();
    
    // Aktuell eingeloggte User: username -> Socket (brauchen wir um ihnen Nachrichten zu senden)
    private static final ConcurrentHashMap<String, Socket> aktiv = new ConcurrentHashMap<>();
    
    // Offene Einladungen: invitee -> inviter (wer hat wen eingeladen?)
    private static final ConcurrentHashMap<String, String> invites = new ConcurrentHashMap<>();
    
    // User die gerade in einem Chat sind (damit sie nicht nochmal eingeladen werden können)
    private static final Set<String> inChat = Collections.synchronizedSet(new HashSet<>());

    //PUBKEY <username> <base64PublicKey(String)>
    private static final ConcurrentHashMap<String, String> pubKeys = new ConcurrentHashMap<>();

    public static void main(String[] args) {
        System.out.println("[SERVER] Starte TCP-Server auf Port " + PORT);

        ServerSocket serverSocket;
        try {
            serverSocket = new ServerSocket(PORT);
        } catch (IOException e) {
            System.out.println("[SERVER] Port öffnen fehlgeschlagen: " + e.getMessage());
            return;
        }

        System.out.println("[SERVER] Warte auf Clients...");

        // Haupt-Schleife: für jeden neuen Client einen Thread starten
        // Jeder Client bekommt seinen eigenen Thread damit mehrere gleichzeitig bedient werden können
        while (true) {
            Socket socket;
            try {
                socket = serverSocket.accept(); // blockiert bis Client verbindet
            } catch (IOException e) {
                System.out.println("[SERVER] accept() Fehler: " + e.getMessage());
                continue;
            }

            System.out.println("[SERVER] Client verbunden: " + socket.getRemoteSocketAddress());
            final Socket clientSocket = socket;
            new Thread(() -> handleClient(clientSocket)).start(); // Neuer Thread für diesen Client
        }
    }

    private static void handleClient(Socket socket) {
        String currentUser = null;

        BufferedReader in;
        BufferedWriter out;

        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
        } catch (IOException e) {
            System.out.println("[SERVER] Streams öffnen fehlgeschlagen: " + e.getMessage());
            closeQuiet(socket);
            return;
        }

        safeWrite(out, "OK Verbunden. Befehle: REGISTER u p | LOGIN u p | LIST | INVITE u | ACCEPT u | DECLINE u | LOGOUT\n");

        // Haupt-Schleife: Commands vom Client lesen und verarbeiten
        while (true) {
            String line;
            try {
                line = in.readLine();
            } catch (IOException e) {
                System.out.println("[SERVER] Lesen fehlgeschlagen: " + e.getMessage());
                break;
            }
            if (line == null) break; // Client hat Verbindung geschlossen

            line = line.trim();
            if (line.isEmpty()) continue;

            System.out.println("[SERVER] <- " + line);

            String[] parts = line.split(" ");
            String cmd = parts[0].toUpperCase(); // Command case-insensitive machen

            String response;


            // NEU: PublicKey Directory Commands 
if (cmd.equals("PUBKEY")) {
    // PUBKEY <username> <base64PublicKey>
    if (parts.length != 3) {
        response = "ERROR PUBKEY format";
    } else {
        pubKeys.put(parts[1], parts[2]);
        response = "OK PUBKEY";
    }

} else if (cmd.equals("GETKEY")) {
    // GETKEY <username>
    if (parts.length != 2) {
        response = "ERROR GETKEY format";
    } else {
        String b64 = pubKeys.get(parts[1]);
        if (b64 == null) response = "ERROR NO_KEY";
        else response = "PUBKEY " + parts[1] + " " + b64;
    }} 

//ab hier alter Code
            else if (cmd.equals(RegisterMessage.TYPE)) {
                try {
                    RegisterMessage msg = RegisterMessage.decode(parts);
                    if (users2.containsKey(msg.getUsername())) {
                        response = "ERROR User existiert schon";
                    } else {
                          MessageDigest digester = MessageDigest.getInstance("SHA-256");
                          byte[] encodedhash = digester.digest(msg.getPasswort().getBytes(StandardCharsets.UTF_8));
                
                        users2.put(msg.getUsername(), encodedhash); // Neuen User speichern
                        response = "OK REGISTER";
                    }
                } catch (Exception e) {
                    response = "ERROR " + e.getMessage();
                }

            } else if (cmd.equals(LoginMessage.TYPE)) {
                try {
                    LoginMessage msg = LoginMessage.decode(parts);

                    byte[] savedPw = users2.get(msg.getUsername());

                    MessageDigest digester = MessageDigest.getInstance("SHA-256");
                    byte[] encodedhash = digester.digest(msg.getPasswort().getBytes(StandardCharsets.UTF_8));
                    boolean matching = Arrays.equals(savedPw,encodedhash );
                    if (savedPw == null) {
                        response = "ERROR Unbekannter User";


                    } else if (!matching) {
                        response = "ERROR Passwort falsch";
                    } else {
                        currentUser = msg.getUsername();
                        aktiv.put(currentUser, socket); // User als online markieren + Socket speichern
                        response = "OK LOGIN";
                    }
                } catch (Exception e) {
                    response = "ERROR " + e.getMessage();
                }

            } else if (cmd.equals(ListMessage.TYPE)) {
                try {
                    ListMessage.decode(parts);
                    response = "ONLINE " + aktiv.keySet(); // Einfach alle Keys aus aktiv-Map zurückgeben
                } catch (Exception e) {
                    response = "ERROR " + e.getMessage();
                }

            } else if (cmd.equals(InviteMessage.TYPE)) {
                try {
                    InviteMessage msg = InviteMessage.decode(parts);

                    if (currentUser == null) {
                        response = "ERROR Erst LOGIN";
                    } else {
                        String target = msg.getTargetUser();

                        if (target.equals(currentUser)) {
                            response = "ERROR Du kannst dich nicht selber einladen";
                        } else if (!aktiv.containsKey(target)) {
                            response = "ERROR User ist nicht online";
                        } else {
                            // synchronized wichtig: mehrere Threads könnten gleichzeitig einladen
                            synchronized (inChat) {
                                if (inChat.contains(currentUser)) {
                                    response = "ERROR Du bist schon im Chat";
                                } else if (inChat.contains(target)) {
                                    response = "ERROR " + target + " ist schon im Chat";
                                } else if (invites.containsKey(target)) {
                                    response = "ERROR " + target + " hat schon eine Einladung offen";
                                } else {
                                    invites.put(target, currentUser); // Einladung speichern
                                    sendToUser(target, "INVITE_FROM " + currentUser); // Target benachrichtigen
                                    response = "OK INVITE an " + target;
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    response = "ERROR " + e.getMessage();
                }

            } else if (cmd.equals(AcceptMessage.TYPE)) {
                try {
                    AcceptMessage msg = AcceptMessage.decode(parts);

                    if (currentUser == null) {
                        response = "ERROR Erst LOGIN";
                    } else {
                        String inviter = msg.getInviterUser();
                        String storedInviter = invites.get(currentUser); // Wer hat mich eingeladen?

                        if (storedInviter == null) {
                            response = "ERROR Keine Einladung offen";
                        } else if (!storedInviter.equals(inviter)) {
                            response = "ERROR Einladung ist nicht von " + inviter;
                        } else {
                            // synchronized wichtig: Race Conditions vermeiden
                            synchronized (inChat) {
                                if (inChat.contains(currentUser) || inChat.contains(inviter)) {
                                    response = "ERROR Einer von euch ist schon im Chat";
                                } else {
                                    invites.remove(currentUser); // Einladung löschen
                                    inChat.add(currentUser); // Beide als "im Chat" markieren
                                    inChat.add(inviter);

                                    // Inviter benachrichtigen dass Einladung angenommen wurde
                                    sendToUser(inviter, "INVITE_ACCEPTED " + currentUser);

                                    // >>> DER WICHTIGE TEIL: UDP-Chat starten <<<
                                    // Beide bekommen CHAT_START mit ihren Ports
                                    // inviter bekommt Port 6000, invitee (currentUser) bekommt Port 6001
                                    // Jeder bekommt die IP und den Port des anderen
                                    String ip = "127.0.0.1"; // localhost für Demo
                                    sendToUser(inviter,      "CHAT_START 6000 " + ip + " 6001");
                                    sendToUser(currentUser,  "CHAT_START 6001 " + ip + " 6000");

                                    response = "OK ACCEPT " + inviter;
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    response = "ERROR " + e.getMessage();
                }

            } else if (cmd.equals(DeclineMessage.TYPE)) {
                try {
                    DeclineMessage msg = DeclineMessage.decode(parts);

                    if (currentUser == null) {
                        response = "ERROR Erst LOGIN";
                    } else {
                        String inviter = msg.getInviterUser();
                        String storedInviter = invites.get(currentUser);

                        if (storedInviter == null) {
                            response = "ERROR Keine Einladung offen";
                        } else if (!storedInviter.equals(inviter)) {
                            response = "ERROR Einladung ist nicht von " + inviter;
                        } else {
                            invites.remove(currentUser); // Einladung löschen
                            sendToUser(inviter, "INVITE_DECLINED " + currentUser); // Inviter benachrichtigen
                            response = "OK DECLINE " + inviter;
                        }
                    }
                } catch (Exception e) {
                    response = "ERROR " + e.getMessage();
                }

            } else if (cmd.equals(LogoutMessage.TYPE)) {
                try {
                    LogoutMessage.decode(parts);

                    if (currentUser != null) {
                        aktiv.remove(currentUser); // Aus online-Liste entfernen

                        synchronized (inChat) {
                            inChat.remove(currentUser); // Aus Chat-Liste entfernen
                        }

                        invites.remove(currentUser); // Einladungen die an ihn gerichtet waren löschen

                        // Einladungen löschen die ER verschickt hat (er ist inviter)
                        // Iterator nötig weil wir während Iteration löschen
                        Iterator<Map.Entry<String, String>> it = invites.entrySet().iterator();
                        while (it.hasNext()) {
                            Map.Entry<String, String> entry = it.next();
                            if (currentUser.equals(entry.getValue())) { // entry.getValue() = inviter
                                it.remove();
                            }
                        }
                    }

                    response = "BYE";
                    safeWrite(out, response + "\n");
                    break; // Schleife beenden, Thread endet

                } catch (Exception e) {
                    response = "ERROR " + e.getMessage();
                }

            } else {
                response = "ERROR unknown command";
            }

            safeWrite(out, response + "\n");
            System.out.println("[SERVER] -> " + response);
        }

        if (currentUser != null) aktiv.remove(currentUser);
        closeQuiet(socket);
        System.out.println("[SERVER] Verbindung zu Client beendet.");
    }

    // Helper: schreibt sicher in den OutputStream (fehler werden geloggt aber nicht geworfen)
    private static void safeWrite(BufferedWriter out, String s) {
        try {
            out.write(s);
            out.flush();
        } catch (IOException e) {
            System.out.println("[SERVER] Senden fehlgeschlagen: " + e.getMessage());
        }
    }

    // Helper: Socket schließen ohne Exception zu werfen
    private static void closeQuiet(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {}
    }

    // Sendet eine Nachricht an einen User (z.B. INVITE_FROM, CHAT_START)
    // synchronized auf Socket damit mehrere Threads nicht gleichzeitig schreiben
    // (z.B. wenn jemand INVITE sendet während gleichzeitig ACCEPT verarbeitet wird)
    private static void sendToUser(String username, String text) {
        Socket s = aktiv.get(username);
        if (s == null) return; // User nicht online

        synchronized (s) { // Wichtig: verhindert dass zwei Threads gleichzeitig schreiben
            try {
                BufferedWriter w = new BufferedWriter(new OutputStreamWriter(s.getOutputStream()));
                w.write(text + "\n");
                w.flush();
            } catch (IOException ignored) {} // Socket könnte geschlossen sein, ignorieren
        }
    }
}