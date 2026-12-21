package com.haval.modebar;

import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

import javax.crypto.Cipher;

/**
 * Runs one command through the debugging service (adbd) of this very device, as "adb shell" does.
 *
 * The key lives only as long as the object: even if the user ticks "always allow", nobody can connect
 * with it later.
 */
final class LocalAdb implements Closeable {
    /** The user, or the lack of an answer from them, kept the device from letting us in. */
    static final class NotAllowedException extends IOException {
        private static final long serialVersionUID = 1;

        NotAllowedException(Throwable cause) {
            super("debugging was not allowed", cause);
        }
    }

    private static final int CNXN = 0x4e584e43;
    private static final int AUTH = 0x48545541;
    private static final int OPEN = 0x4e45504f;
    private static final int OKAY = 0x59414b4f;
    private static final int CLSE = 0x45534c43;
    private static final int WRTE = 0x45545257;

    private static final int AUTH_TOKEN = 1;
    private static final int AUTH_SIGNATURE = 2;
    private static final int AUTH_PUBLIC_KEY = 3;

    private static final int VERSION = 0x01000000;
    private static final int MAX_DATA = 4096;
    private static final int STREAM = 1;
    private static final int KEY_BYTES = 256;
    /** What PKCS#1 puts before a SHA-1 digest; the token stands in for the digest. */
    private static final byte[] SHA1_PREFIX = {
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};

    private static final int CONNECT_MS = 3000;
    private static final int ANSWER_MS = 15000;
    /** Time for the user to notice and answer the system's question. */
    private static final int USER_MS = 60000;

    private final Socket socket = new Socket();
    private DataInputStream in;
    private OutputStream out;

    private static final class Message {
        int command;
        int arg0;
        byte[] data;
    }

    /** Connects and waits for the user's consent when the device asks for it. */
    void connect(int port, Runnable onQuestion) throws IOException {
        socket.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), port),
                CONNECT_MS);
        socket.setSoTimeout(ANSWER_MS);
        in = new DataInputStream(socket.getInputStream());
        out = socket.getOutputStream();
        send(CNXN, VERSION, MAX_DATA, text("host::"));

        KeyPair key = null;
        while (true) {
            Message message;
            try {
                message = receive();
            } catch (IOException e) {
                if (key != null) {
                    throw new NotAllowedException(e);
                }
                throw e;
            }
            if (message.command == CNXN) {
                socket.setSoTimeout(ANSWER_MS);
                return;
            }
            if (message.command != AUTH || message.arg0 != AUTH_TOKEN) {
                continue;
            }
            try {
                if (key == null) {
                    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                    generator.initialize(KEY_BYTES * 8);
                    key = generator.generateKeyPair();
                    onQuestion.run();
                    socket.setSoTimeout(USER_MS);
                    send(AUTH, AUTH_PUBLIC_KEY, 0, text(encode((RSAPublicKey) key.getPublic())));
                } else {
                    send(AUTH, AUTH_SIGNATURE, 0, sign(key, message.data));
                }
            } catch (GeneralSecurityException e) {
                throw new IOException(e);
            }
        }
    }

    /** Returns what the command printed. */
    String shell(String command) throws IOException {
        send(OPEN, STREAM, 0, text("shell:" + command));
        StringBuilder output = new StringBuilder();
        while (true) {
            Message message = receive();
            if (message.command == WRTE) {
                output.append(new String(message.data, StandardCharsets.UTF_8));
                send(OKAY, STREAM, message.arg0, new byte[0]);
            } else if (message.command == CLSE) {
                send(CLSE, STREAM, message.arg0, new byte[0]);
                return output.toString().trim();
            }
        }
    }

    /** May be called from another thread to give up waiting. */
    @Override
    public void close() throws IOException {
        socket.close();
    }

    private void send(int command, int arg0, int arg1, byte[] data) throws IOException {
        int sum = 0;
        for (byte value : data) {
            sum += value & 0xff;
        }
        ByteBuffer buffer = ByteBuffer.allocate(24 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(command).putInt(arg0).putInt(arg1).putInt(data.length).putInt(sum).putInt(~command);
        buffer.put(data);
        out.write(buffer.array());
        out.flush();
    }

    private Message receive() throws IOException {
        byte[] header = new byte[24];
        in.readFully(header);
        ByteBuffer buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        Message message = new Message();
        message.command = buffer.getInt();
        message.arg0 = buffer.getInt();
        buffer.getInt();
        int length = buffer.getInt();
        buffer.getInt();
        if (buffer.getInt() != ~message.command || length < 0 || length > 1 << 20) {
            throw new IOException("not an adb service");
        }
        message.data = new byte[length];
        in.readFully(message.data);
        return message;
    }

    private static byte[] text(String value) {
        return (value + '\0').getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] sign(KeyPair key, byte[] token) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, key.getPrivate());
        cipher.update(SHA1_PREFIX);
        return cipher.doFinal(token);
    }

    /** Android's own layout: sizes and numbers as little-endian words, with two values precomputed. */
    static String encode(RSAPublicKey key) {
        BigInteger modulus = key.getModulus();
        BigInteger word = BigInteger.ONE.shiftLeft(32);
        ByteBuffer buffer = ByteBuffer.allocate(12 + 2 * KEY_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(KEY_BYTES / 4);
        buffer.putInt(word.subtract(modulus.modInverse(word)).intValue());
        putNumber(buffer, modulus);
        putNumber(buffer, BigInteger.ONE.shiftLeft(KEY_BYTES * 16).mod(modulus));
        buffer.putInt(key.getPublicExponent().intValue());
        return Base64.getEncoder().encodeToString(buffer.array()) + " DrvMode@F7";
    }

    private static void putNumber(ByteBuffer buffer, BigInteger value) {
        byte[] bytes = value.toByteArray();
        for (int i = 0; i < KEY_BYTES; i++) {
            int from = bytes.length - 1 - i;
            buffer.put(from >= 0 ? bytes[from] : 0);
        }
    }
}
