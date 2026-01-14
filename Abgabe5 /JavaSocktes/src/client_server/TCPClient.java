package client_server;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import javax.crypto.Cipher;

public class TCPClient {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 27999;

    // UDP-Chat-Zeug - wird erst gesetzt wenn Server CHAT_START sendet
    // Receiver-Thread die Änderung sieht
    private static volatile boolean chatActive = false;
    private static DatagramSocket udpSocket = null;
    private static InetAddress peerAddr = null;
    private static int peerPort = -1;

    //Abgabe 5 
    private static KeyPair keyPair = null;              // mein KeyPair (priv + pub)
    private static volatile PublicKey peerPublicKey = null; // Partner PublicKey (encrypt + verify)
    private static volatile String myUser = null;        // mein Username (nach LOGIN)
    private static volatile String chatPeerUser = null;  // Partner Username (aus INVITE/ACCEPT)


    public static void main(String[] args) throws NoSuchAlgorithmException {

        // Abgabe 5: KeyPair einmal pro Client erzeugen
        KeyPairGenerator kpGen = KeyPairGenerator.getInstance("RSA");
        kpGen.initialize(1024);
        keyPair = kpGen.generateKeyPair();

        System.out.println("[CLIENT] Verbinde zu " + HOST + ":" + PORT + " ...");

        try (
                Socket socket = new Socket(HOST, PORT);
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
                Scanner sc = new Scanner(System.in)
        ) {
            System.out.println("[CLIENT] Verbunden.");

            // Receiver-Thread: zeigt alles was vom Server kommt
            Thread receiver = new Thread(() -> {
                try {
                    String msg;
                    while ((msg = in.readLine()) != null) {

                        // 1) Nach erfolgreichem LOGIN: PublicKey beim Server ablegen
                        if (msg.equals("OK LOGIN") && myUser != null && keyPair != null) {
                            String pubB64 = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
                            synchronized (out) {
                                out.write("PUBKEY " + myUser + " " + pubB64 + "\n");
                                out.flush();
                            }
                        }

                        // 2) Partner-Key Antwort verarbeiten: PUBKEY <user> <base64>
                        if (msg.startsWith("PUBKEY ")) {
                            String[] p = msg.split(" ");
                            if (p.length == 3 && chatPeerUser != null && p[1].equals(chatPeerUser)) {
                                byte[] keyBytes = Base64.getDecoder().decode(p[2]);
                                X509EncodedKeySpec spec = new X509EncodedKeySpec(keyBytes);
                                peerPublicKey = KeyFactory.getInstance("RSA").generatePublic(spec);

                                System.out.println("\n[CLIENT] PublicKey von " + chatPeerUser + " gespeichert.");
                                System.out.print("> ");
                                continue;
                            }
                        }

                        // 3) CHAT_START: Partner-Key anfordern + UDP starten
                        if (msg.startsWith("CHAT_START")) {
                            if (chatPeerUser != null) {
                                synchronized (out) {
                                    out.write("GETKEY " + chatPeerUser + "\n");
                                    out.flush();
                                }
                            }
                            startUdpChat(msg);
                            continue;
                        }

                        System.out.println("\n[SERVER] " + msg);
                        System.out.print("> ");
                    }
                    System.out.println("\n[CLIENT] Server hat Verbindung beendet.");
                } catch (Exception e) {
                    System.out.println("\n[CLIENT] Empfang beendet: " + e.getMessage());
                }
            });
            receiver.setDaemon(true);
            receiver.start();

            // Haupt-Schleife: User-Eingabe verarbeiten
            while (true) {
                System.out.print("> ");
                String line = sc.nextLine();
                if (line == null) continue;
                line = line.trim();
                if (line.isEmpty()) continue;

                // Wenn Chat aktiv: normaler Text = Chat-Nachricht über UDP
                if (chatActive) {
                    if (line.equalsIgnoreCase("EXIT")) {
                        stopUdpChat();
                        System.out.println("[CLIENT] UDP Chat beendet. Du kannst wieder TCP Commands eingeben.");
                        continue;
                    }
                    sendUdp(line);
                    continue;
                }

                // username/peer merken für Key-Austausch 
                String upper = line.toUpperCase();

                if (upper.startsWith("LOGIN ")) {
                    String[] p = line.split(" ");
                    if (p.length >= 2) myUser = p[1];
                }

                if (upper.startsWith("INVITE ")) {
                    String[] p = line.split(" ");
                    if (p.length >= 2) chatPeerUser = p[1];
                }

                if (upper.startsWith("ACCEPT ")) {
                    String[] p = line.split(" ");
                    if (p.length >= 2) chatPeerUser = p[1];
                }
                

                // TCP Command an Server (LOGIN, INVITE, etc.)
                out.write(line + "\n");
                out.flush();

                if (line.equalsIgnoreCase("LOGOUT")) {
                    break;
                }
            }

        } catch (IOException e) {
            System.out.println("[CLIENT] Fehler: " + e.getMessage());
        }

        stopUdpChat();
        System.out.println("[CLIENT] Ende.");
    }

    private static void startUdpChat(String msg) {
        // Format: CHAT_START <myPort> <peerIp> <peerPort>
        String[] parts = msg.split(" ");
        if (parts.length != 4) {
            System.out.println("\n[CLIENT] CHAT_START kaputt: " + msg);
            System.out.print("> ");
            return;
        }

        int myPort;
        String ip;
        int pPort;

        try {
            myPort = Integer.parseInt(parts[1]);
            ip = parts[2];
            pPort = Integer.parseInt(parts[3]);
        } catch (Exception e) {
            System.out.println("\n[CLIENT] CHAT_START parse error: " + msg);
            System.out.print("> ");
            return;
        }

        try {
            udpSocket = new DatagramSocket(myPort);
            peerAddr = InetAddress.getByName(ip);
            peerPort = pPort;
            chatActive = true;

            System.out.println("\n[CLIENT] UDP CHAT AKTIV ");
            System.out.println("[CLIENT] Ich lausche UDP auf " + myPort + ", sende an " + ip + ":" + peerPort);
            System.out.println("[CLIENT] Tipp Nachrichten. 'EXIT' beendet den UDP-Chat.");
            if (peerPublicKey == null) {
                System.out.println("[CLIENT] Hinweis: Partner-Key evtl. noch nicht da (GETKEY läuft).");
            }

            // Receiver-Thread für UDP
            Thread udpReceiver = new Thread(() -> {
                byte[] buf = new byte[4096];

                while (chatActive && udpSocket != null && !udpSocket.isClosed()) {
                    try {
                        DatagramPacket in = new DatagramPacket(buf, buf.length);
                        udpSocket.receive(in);

                        // Paketformat: from|cipherB64|sigB64
                        String packet = new String(in.getData(), 0, in.getLength(), StandardCharsets.UTF_8); // NICHT trim()

                        String[] p = packet.split("\\|");
                        if (p.length != 3) {
                            System.out.println("\n[UDP RECV] (invalid packet)");
                            System.out.print("> ");
                            continue;
                        }

                        String from = p[0];
                        byte[] cipherBytes = Base64.getDecoder().decode(p[1]);
                        byte[] sigBytes = Base64.getDecoder().decode(p[2]);

                        if (peerPublicKey == null) {
                            System.out.println("\n[UDP RECV] (kein PublicKey vom Partner bekannt)");
                            System.out.print("> ");
                            continue;
                        }

                        // 1) Verify: Signatur über ciphertext prüfen
                        Signature verifier = Signature.getInstance("SHA256withRSA");
                        verifier.initVerify(peerPublicKey);
                        verifier.update(cipherBytes);
                        boolean ok = verifier.verify(sigBytes);

                        if (!ok) {
                            System.out.println("\n[UDP RECV] SIGNATURE INVALID (verworfen)");
                            System.out.print("> ");
                            continue;
                        }

                        // 2) Decrypt: ciphertext mit meinem PrivateKey entschlüsseln
                        Cipher rsa = Cipher.getInstance("RSA");
                        rsa.init(Cipher.DECRYPT_MODE, keyPair.getPrivate());
                        byte[] plain = rsa.doFinal(cipherBytes);

                        String text = new String(plain, StandardCharsets.UTF_8);
                        System.out.println("\n[UDP RECV] " + from + ": " + text);
                        System.out.print("> ");

                    } catch (Exception e) {
                        return;
                    }
                }
            });
            udpReceiver.setDaemon(true);
            udpReceiver.start();

            System.out.print("> ");

        } catch (Exception e) {
            System.out.println("\n[CLIENT] UDP Start fehlgeschlagen: " + e.getMessage());
            System.out.print("> ");
        }
    }

    private static void sendUdp(String text) {
        // Sicherheitscheck: nur senden wenn alles initialisiert ist
        if (udpSocket == null || peerAddr == null || peerPort < 0) return;

        if (keyPair == null || myUser == null) {
            System.out.println("\n[CLIENT] Nicht eingeloggt oder KeyPair fehlt.");
            System.out.print("> ");
            return;
        }

        if (peerPublicKey == null) {
            System.out.println("\n[CLIENT] Kein PublicKey vom Partner (GETKEY fehlt/noch nicht angekommen).");
            System.out.print("> ");
            return;
        }

        try {
            byte[] plain = text.getBytes(StandardCharsets.UTF_8);

            // 1) E2E: Encrypt für Empfänger (mit dessen PublicKey)
            Cipher rsa = Cipher.getInstance("RSA");
            rsa.init(Cipher.ENCRYPT_MODE, peerPublicKey);
            byte[] cipherBytes = rsa.doFinal(plain);

            // 2) Signing: Signiere den Ciphertext
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(keyPair.getPrivate());
            signer.update(cipherBytes);
            byte[] sigBytes = signer.sign();

            // 3) Paket: from|cipherB64|sigB64
            String packet =
                    myUser + "|" +
                    Base64.getEncoder().encodeToString(cipherBytes) + "|" +
                    Base64.getEncoder().encodeToString(sigBytes);

            byte[] out = packet.getBytes(StandardCharsets.UTF_8);
            DatagramPacket pkt = new DatagramPacket(out, out.length, peerAddr, peerPort);
            udpSocket.send(pkt);

        } catch (Exception e) {
            System.out.println("\n[CLIENT] UDP Send Fehler: " + e.getMessage());
            System.out.print("> ");
        }
    }

    private static void stopUdpChat() {
        chatActive = false;
        if (udpSocket != null) {
            try { udpSocket.close(); } catch (Exception ignored) {}
        }
        udpSocket = null;
        peerAddr = null;
        peerPort = -1;
    }
}