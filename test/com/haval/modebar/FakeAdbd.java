package com.haval.modebar;
import java.io.*; import java.math.BigInteger; import java.net.*; import java.nio.*; import java.security.*; import java.security.spec.*; import java.util.*;
/** As strict as adbd of Android 9: checks sums, the key's layout and the signature. */
class FakeAdbd extends Thread implements Closeable {
    enum Mode { OPEN, ASKS, ASKS_THEN_SIGNATURE, DENIES, SILENT }
    final ServerSocket server; final Mode mode; final List<String> commands = new ArrayList<>(); volatile Throwable error; volatile boolean ended; volatile String key; Runnable onCommand = () -> {}; String output = "";
    static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f, CLSE = 0x45534c43, WRTE = 0x45545257;
    int cmd, a0, a1; byte[] data; DataInputStream in; OutputStream out;
    FakeAdbd(Mode m) throws IOException { mode = m; server = new ServerSocket(0, 5, InetAddress.getByAddress(new byte[] {127, 0, 0, 1})); setDaemon(true); start(); }
    int port() { return server.getLocalPort(); }
    public void close() throws IOException { server.close(); }
    void send(int c, int x, int y, byte[] d) throws IOException { int s = 0; for (byte b : d) s += b & 255; ByteBuffer b = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN); b.putInt(c).putInt(x).putInt(y).putInt(d.length).putInt(s).putInt(~c); out.write(b.array()); out.flush(); out.write(d); out.flush(); }
    void read() throws IOException { byte[] h = new byte[24]; in.readFully(h); ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN); cmd = b.getInt(); a0 = b.getInt(); a1 = b.getInt(); data = new byte[b.getInt()]; int s = b.getInt(); if (b.getInt() != ~cmd) throw new IOException("magic"); in.readFully(data); for (byte x : data) s -= x & 255; if (s != 0) throw new IOException("sum"); }
    static void want(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    static BigInteger le(ByteBuffer b) { byte[] v = new byte[256]; b.get(v); for (int i = 0; i < 128; i++) { byte t = v[i]; v[i] = v[255 - i]; v[255 - i] = t; } return new BigInteger(1, v); }
    static PublicKey parse(String k) throws Exception {
        byte[] raw = Base64.getDecoder().decode(k.substring(0, k.indexOf(' '))); want(raw.length == 524, "key size " + raw.length); ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN); want(b.getInt() == 64, "words"); int n0 = b.getInt(); BigInteger n = le(b), rr = le(b); int e = b.getInt();
        want(n.intValue() * n0 == -1, "n0inv"); want(rr.equals(BigInteger.ONE.shiftLeft(4096).mod(n)), "rr"); want(e == 65537, "e"); return KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(n, BigInteger.valueOf(e)));
    }
    @Override public void run() {
        try (Socket s = server.accept()) {
            in = new DataInputStream(s.getInputStream()); out = s.getOutputStream(); read(); want(cmd == CNXN && a0 == 0x01000000 && a1 == 4096 && new String(data).equals("host::\0"), "hello");
            if (mode != Mode.OPEN) {
                byte[] token = new byte[20]; new SecureRandom().nextBytes(token); send(AUTH, 1, 0, token); read(); want(cmd == AUTH && a0 == 3 && data[data.length - 1] == 0, "public key first"); key = new String(data, 0, data.length - 1); PublicKey pk = parse(key);
                if (mode == Mode.DENIES) return;
                if (mode == Mode.SILENT) { in.read(); ended = true; return; }
                if (mode == Mode.ASKS_THEN_SIGNATURE) { send(AUTH, 1, 0, token); read(); want(cmd == AUTH && a0 == 2, "signature"); Signature v = Signature.getInstance("NONEwithRSA"); v.initVerify(pk); byte[] p = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14}; v.update(p); v.update(token); want(v.verify(data), "bad signature"); }
            }
            send(CNXN, 0x01000000, 4096, "device::ro.product.name=x;\0".getBytes()); read(); want(cmd == OPEN && a0 != 0 && a1 == 0, "open"); int peer = a0; String c = new String(data, 0, data.length - 1); want(c.startsWith("shell:") && data[data.length - 1] == 0, c); commands.add(c.substring(6)); onCommand.run();
            send(OKAY, 7, peer, new byte[0]); if (!output.isEmpty()) { send(WRTE, 7, peer, output.getBytes("UTF-8")); read(); want(cmd == OKAY && a0 == peer && a1 == 7, "ack"); }
            send(CLSE, 7, peer, new byte[0]); read(); want(cmd == CLSE && a1 == 7, "close"); want(in.read() == -1, "more after the command"); ended = true;
        } catch (Throwable t) { if (!server.isClosed()) { error = t; } }
    }
}
