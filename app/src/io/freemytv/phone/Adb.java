package io.freemytv.phone;

import android.content.Context;
import android.os.SystemClock;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

import javax.crypto.Cipher;

/**
 * The ADB client: it talks to the TV's adbd over the network (the port the TV's "USB debugging (network)" or
 * wireless debugging opens), the same way a computer's adb does. Every command here is run on the TV as the shell
 * user, which is why the phone app needs no root on the TV for anything except WalaTV's own activation file.
 *
 * <p>Only what Free My TV Phone uses is implemented: a shell command, a file push, `root`, and the version handshake.
 * The key pair lives in this app's private storage and never leaves the phone.
 */
final class Adb implements Closeable {
    private static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f,
            CLSE = 0x45534c43, WRTE = 0x45545257, STLS = 0x534c5453;
    private static final int VERSION = 0x01000001, MAX_DATA = 256 * 1024;
    private static final int AUTH_TOKEN = 1, AUTH_SIGNATURE = 2, AUTH_RSAPUBLICKEY = 3;
    /** Start of the PKCS#1 block of a SHA-1 signature (adbd treats the token as if it were the digest). */
    private static final byte[] SHA1_PREFIX = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};

    private static final class Message {
        int command, arg0, arg1;
        byte[] data;
    }

    private final Socket socket;
    private final DataInputStream in;
    private final OutputStream out;
    private int nextLocalId = 1;

    private Adb(Socket socket) throws IOException {
        this.socket = socket;
        in = new DataInputStream(socket.getInputStream());
        out = socket.getOutputStream();
    }

    static boolean listening(String host, int port) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), 900);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * A connection plus what the TV's adbd says about its port. `root()` restarts adbd, which drops the socket, so the
     * next command reconnects first — that is what `adb()` does here, so callers never hold a dead socket.
     */
    static final class Connection implements Closeable {
        final String host;
        int port;
        Adb adb;
        private final Context c;

        private Connection(Context c, String host, int port, Adb adb) {
            this.c = c;
            this.host = host;
            this.port = port;
            this.adb = adb;
        }

        static Connection open(Context c, String host, int port, Runnable waiting) throws IOException {
            return new Connection(c, host, port, connect(c, host, port, 120_000, waiting));
        }

        /** The live connection, reconnecting if adbd was restarted (root) since the last command. */
        Adb adb() throws IOException {
            if (adb == null) adb = connect(c, host, port, 120_000, null);
            return adb;
        }

        /** Asks the TV to restart its adbd as root; the current socket goes away, and adb() reconnects after. */
        String root() throws IOException {
            String out = adb().root();
            closeQuietly(adb);
            adb = null;
            return out;
        }

        /** Runs a shell command, retrying once on a fresh connection when the TV dropped the old one. */
        String shell(String command) throws IOException {
            try {
                return adb().shell(command);
            } catch (IOException e) {
                closeQuietly(adb);
                adb = null;
                return adb().shell(command);
            }
        }

        void push(byte[] data, String path) throws IOException {
            try {
                adb().push(data, path);
            } catch (IOException e) {
                closeQuietly(adb);
                adb = null;
                adb().push(data, path);
            }
        }

        @Override public void close() {
            closeQuietly(adb);
            adb = null;
        }

        private static void closeQuietly(Adb a) {
            if (a != null) a.close();
        }
    }

    /** The first ADB message ("host::"): what a TV's adbd answers to show it is listening. */
    static byte[] hello() {
        ByteBuffer b = ByteBuffer.allocate(24 + 7).order(ByteOrder.LITTLE_ENDIAN);
        byte[] data = "host::\0".getBytes(StandardCharsets.US_ASCII);
        b.putInt(CNXN).putInt(VERSION).putInt(MAX_DATA).putInt(data.length).putInt(0).putInt(CNXN ^ 0xffffffff);
        b.put(data);
        return b.array();
    }

    /** Whether the bytes on this socket are an ADB answer (its header, CNXN or AUTH), not some other service. */
    static boolean answered(Socket s) throws IOException {
        byte[] header = new byte[24];
        new DataInputStream(s.getInputStream()).readFully(header);
        ByteBuffer b = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        int command = b.getInt();
        b.getInt();
        b.getInt();
        int length = b.getInt();
        b.getInt();
        int magic = b.getInt();
        return (command ^ 0xffffffff) == magic && (command == CNXN || command == AUTH) && length >= 0 && length <= 4096;
    }

    /**
     * Connects and authenticates. If the TV doesn't know this phone's key yet, it shows "Allow USB debugging?".
     * `waiting` is called once, as soon as the TV is asked: the screen then explains what to press on the TV.
     */
    static Adb connect(Context c, String host, int port, int approvalMs, Runnable waiting) throws IOException {
        KeyPair keys = keys(c);
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), 6000);
            s.setSoTimeout(10_000);
        } catch (IOException e) {
            s.close();
            throw new IOException("Can't reach the TV at " + host + ":" + port
                    + ". Is network debugging on? (TV Settings > Device > About > Network debugging)");
        }
        Adb adb;
        try {
            adb = new Adb(s);
        } catch (IOException e) {
            s.close();
            throw e;
        }
        try {
            adb.send(CNXN, VERSION, MAX_DATA, "host::\0".getBytes(StandardCharsets.US_ASCII));
            boolean signed = false, offeredKey = false;
            long offeredAt = 0;
            while (true) {
                Message m;
                try {
                    m = adb.read();
                } catch (EOFException | SocketTimeoutException e) {
                    throw new IOException(offeredKey
                            ? "The debugging permission wasn't accepted on the TV"
                            : "The TV's ADB didn't respond");
                }
                if (m.command == CNXN) {
                    s.setSoTimeout(30_000);
                    return adb;
                }
                if (m.command == STLS) throw new IOException("The TV asked for TLS (wireless debugging): use its network debugging on port 5555");
                if (m.command != AUTH || m.arg0 != AUTH_TOKEN) throw new IOException("Unexpected reply from the TV's ADB");
                if (!signed) {
                    adb.send(AUTH, AUTH_SIGNATURE, 0, sign(keys.getPrivate(), m.data));
                    signed = true;
                } else if (!offeredKey) {
                    adb.send(AUTH, AUTH_RSAPUBLICKEY, 0, publicKeyBlob(keys.getPublic()));
                    offeredKey = true;
                    offeredAt = SystemClock.elapsedRealtime();
                    if (waiting != null) waiting.run();
                    s.setSoTimeout(15_000);
                } else {
                    // The TV answered AUTH again after the key: either it is still asking (someone hasn't pressed
                    // Allow yet) or it refused. Wait for the permission, and give up after the allowed time.
                    if (SystemClock.elapsedRealtime() - offeredAt > approvalMs) {
                        throw new IOException("The debugging permission wasn't accepted on the TV. Press Allow there, then try again.");
                    }
                    SystemClock.sleep(1500);
                    Adb fresh = signedIn(keys, host, port);
                    if (fresh != null) {
                        adb.close();
                        return fresh;
                    }
                    s.setSoTimeout(15_000);
                }
            }
        } catch (IOException | RuntimeException e) {
            adb.close();
            throw e;
        }
    }

    private static Adb signedIn(KeyPair keys, String host, int port) {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), 3000);
            s.setSoTimeout(5000);
            Adb adb = new Adb(s);
            adb.send(CNXN, VERSION, MAX_DATA, "host::\0".getBytes(StandardCharsets.US_ASCII));
            Message m = adb.read();
            if (m.command == AUTH && m.arg0 == AUTH_TOKEN) {
                adb.send(AUTH, AUTH_SIGNATURE, 0, sign(keys.getPrivate(), m.data));
                m = adb.read();
            }
            if (m.command == CNXN) {
                s.setSoTimeout(30_000);
                return adb;
            }
        } catch (IOException | RuntimeException ignored) {
        }
        try { s.close(); } catch (IOException ignored) {}
        return null;
    }

    /** Runs a command in the TV's shell and returns its output (stdout and stderr together). */
    String shell(String command) throws IOException {
        int local = nextLocalId++;
        send(OPEN, local, 0, ("shell:" + command + "\0").getBytes(StandardCharsets.UTF_8));
        int remote = 0;
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        while (true) {
            Message m = read();
            if (m.arg1 != local) continue;
            if (m.command == OKAY) {
                remote = m.arg0;
            } else if (m.command == WRTE) {
                result.write(m.data);
                send(OKAY, local, m.arg0, null);
            } else if (m.command == CLSE) {
                if (remote == 0 && m.arg0 == 0) throw new IOException("The TV's ADB refused the command");
                send(CLSE, local, m.arg0, null);
                return result.toString("UTF-8");
            }
        }
    }

    /** Copies a file to the TV (`/data/local/tmp/...` is writable by the shell, which is where the phone puts things). */
    void push(byte[] data, String remotePath) throws IOException {
        int local = nextLocalId++;
        send(OPEN, local, 0, "sync:\0".getBytes(StandardCharsets.US_ASCII));
        int remote;
        while (true) {
            Message m = read();
            if (m.arg1 != local) continue;
            if (m.command == OKAY) { remote = m.arg0; break; }
            if (m.command == CLSE) throw new IOException("The TV's ADB refused the file transfer");
        }
        try {
            // The sync protocol answers every chunk: "OKAY" (8 bytes) or "FAIL" and a reason. Reading them is what
            // makes a big push reliable, so each step waits for its own answer.
            // adbd's v1 SEND takes one string "path,MODE", not a path followed by a binary mode: older adbd answers
            // "missing , in ID_SEND" to the latter, which is why every push (settings, wallpapers, TV APKs) failed.
            byte[] spec = (remotePath + ",0644").getBytes(StandardCharsets.UTF_8);
            ByteBuffer head = ByteBuffer.allocate(8 + spec.length).order(ByteOrder.LITTLE_ENDIAN);
            head.put("SEND".getBytes(StandardCharsets.US_ASCII)).putInt(spec.length).put(spec);
            sendStream(local, remote, head.array());

            // adbd acknowledges only the whole transfer (after DONE), not each SEND/DATA packet: waiting for an answer
            // here blocks forever. An early FAIL stays in the socket and is read by the one syncReply below.
            for (int at = 0; at < data.length; at += 60 * 1024) {
                int length = Math.min(60 * 1024, data.length - at);
                ByteBuffer chunk = ByteBuffer.allocate(8 + length).order(ByteOrder.LITTLE_ENDIAN);
                chunk.put("DATA".getBytes(StandardCharsets.US_ASCII)).putInt(length).put(data, at, length);
                sendStream(local, remote, chunk.array());
            }
            ByteBuffer done = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
            done.put("DONE".getBytes(StandardCharsets.US_ASCII)).putInt((int) (System.currentTimeMillis() / 1000));
            sendStream(local, remote, done.array());
            syncReply(local, "the file couldn't be saved");
        } finally {
            send(CLSE, local, remote, null);
        }
    }

    /** One 8-byte sync answer ("OKAY", or "FAIL" and a length); a FAIL carries the TV's reason after them. */
    private void syncReply(int local, String when) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        while (buf.size() < 8) {
            byte[] part = readStream(local);
            if (part == null) throw new IOException(when);
            buf.write(part);
        }
        byte[] head = buf.toByteArray();
        if (new String(head, 0, 4, StandardCharsets.US_ASCII).equals("OKAY")) return;
        int n = ByteBuffer.wrap(head, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        ByteArrayOutputStream why = new ByteArrayOutputStream();
        why.write(head, 8, head.length - 8);
        while (why.size() < n) {
            byte[] part = readStream(local);
            if (part == null) break;
            why.write(part);
        }
        byte[] text = why.toByteArray();
        throw new IOException(when + (n > 0 ? ": " + new String(text, 0, Math.min(n, text.length), StandardCharsets.UTF_8) : ""));
    }

    /** Asks the TV's adbd to restart as root (a TV that allows it answers "restarting adbd as root"). */
    String root() throws IOException {
        int local = nextLocalId++;
        send(OPEN, local, 0, "root:\0".getBytes(StandardCharsets.US_ASCII));
        int remote = 0;
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        while (true) {
            Message m = read();
            if (m.arg1 != local) continue;
            if (m.command == OKAY) {
                remote = m.arg0;
            } else if (m.command == WRTE) {
                result.write(m.data);
                send(OKAY, local, m.arg0, null);
            } else if (m.command == CLSE) {
                send(CLSE, local, m.arg0, null);
                return result.toString("UTF-8").trim();
            }
        }
    }

    @Override public void close() {
        try { socket.close(); } catch (IOException ignored) {}
    }

    private void sendStream(int local, int remote, byte[] data) throws IOException {
        send(WRTE, local, remote, data);
    }

    /** The next piece of a sync stream's answer; null when the TV closed it. */
    private byte[] readStream(int local) throws IOException {
        while (true) {
            Message m = read();
            if (m.arg1 != local) continue;
            if (m.command == WRTE) {
                send(OKAY, local, m.arg0, null);
                return m.data;
            }
            if (m.command == CLSE) {
                send(CLSE, local, m.arg0, null);
                return null;
            }
        }
    }

    private Message read() throws IOException {
        byte[] header = new byte[24];
        in.readFully(header);
        ByteBuffer b = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        Message m = new Message();
        m.command = b.getInt();
        m.arg0 = b.getInt();
        m.arg1 = b.getInt();
        int length = b.getInt();
        b.getInt(); // checksum (newer adbd doesn't check it)
        int magic = b.getInt();
        if ((m.command ^ 0xffffffff) != magic) throw new IOException("Invalid ADB message");
        if (length < 0 || length > 1024 * 1024) throw new IOException("ADB message too large");
        m.data = new byte[length];
        in.readFully(m.data);
        return m;
    }

    private void send(int command, int arg0, int arg1, byte[] data) throws IOException {
        int length = data == null ? 0 : data.length;
        int sum = 0;
        if (data != null) for (byte x : data) sum += x & 0xff;
        ByteBuffer b = ByteBuffer.allocate(24 + length).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(command).putInt(arg0).putInt(arg1).putInt(length).putInt(sum).putInt(command ^ 0xffffffff);
        if (data != null) b.put(data);
        out.write(b.array());
        out.flush();
    }

    // MARK: - This phone's key (private storage, never sent anywhere but the TV)

    private static synchronized KeyPair keys(Context c) throws IOException {
        File dir = c.getFilesDir();
        File privateFile = new File(dir, "adbkey"), publicFile = new File(dir, "adbkey.pub");
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            if (privateFile.exists() && publicFile.exists()) {
                try {
                    return new KeyPair(factory.generatePublic(new X509EncodedKeySpec(readFile(publicFile))),
                            factory.generatePrivate(new PKCS8EncodedKeySpec(readFile(privateFile))));
                } catch (GeneralSecurityException | IOException e) {
                    // Corrupted file: new key; the TV asks again.
                }
            }
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            writeFile(privateFile, pair.getPrivate().getEncoded());
            writeFile(publicFile, pair.getPublic().getEncoded());
            return pair;
        } catch (GeneralSecurityException e) {
            throw new IOException("ADB key: " + e.getMessage());
        }
    }

    private static byte[] sign(PrivateKey key, byte[] token) throws IOException {
        try {
            byte[] block = new byte[256];
            block[1] = 1;
            int separator = block.length - SHA1_PREFIX.length - token.length - 1;
            for (int i = 2; i < separator; i++) block[i] = (byte) 0xff;
            System.arraycopy(SHA1_PREFIX, 0, block, separator + 1, SHA1_PREFIX.length);
            System.arraycopy(token, 0, block, separator + 1 + SHA1_PREFIX.length, token.length);
            Cipher cipher = Cipher.getInstance("RSA/ECB/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            return cipher.doFinal(block);
        } catch (GeneralSecurityException e) {
            throw new IOException("ADB signature: " + e.getMessage());
        }
    }

    /** Public key in adbd's format (RSAPublicKey struct in base64, plus a name). */
    private static byte[] publicKeyBlob(PublicKey key) {
        RSAPublicKey rsa = (RSAPublicKey) key;
        BigInteger n = rsa.getModulus();
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger n0inv = r32.subtract(n.mod(r32).modInverse(r32));
        BigInteger rr = BigInteger.ONE.shiftLeft(4096).mod(n);
        ByteBuffer b = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64);
        b.putInt(n0inv.intValue());
        b.put(littleEndian(n, 256));
        b.put(littleEndian(rr, 256));
        b.putInt(rsa.getPublicExponent().intValue());
        String text = Base64.encodeToString(b.array(), Base64.NO_WRAP) + " freemytv-phone\0";
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] littleEndian(BigInteger value, int size) {
        byte[] big = value.toByteArray();
        byte[] little = new byte[size];
        for (int i = 0; i < size && i < big.length; i++) little[i] = big[big.length - 1 - i];
        return little;
    }

    private static byte[] readFile(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return out.toByteArray();
        }
    }

    private static void writeFile(File f, byte[] data) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
            out.getFD().sync();
        }
        if (!tmp.renameTo(f)) throw new IOException("could not save " + f.getName());
    }
}
