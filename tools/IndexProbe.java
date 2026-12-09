import com.dsh.cip.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Tries several array-index encodings for A1[276] and prints raw bytes + REAL/DINT. */
public class IndexProbe {
    static CipClient c;
    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "192.168.0.23";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 44818;
        c = new CipClient(host, port, 8000, true);
        c.connect();
        int idx = 276;
        tryVariant("G  ctrl 0x28[0]  ", "A1", 0, path8(0));
        tryVariant("H  0x28[20]     ", "A1", 20, path8(20));
        tryVariant("I  0x28[255]    ", "A1", 255, path8(255));
        tryVariant("J  0x29[276]cnt2", "A1", idx, pathStd(idx), 2);
        tryVariant("A  std 0x29+pad ", "A1", idx, pathStd(idx));
        tryVariant("B  0x29 no pad   ", "A1", idx, path29NoPad(idx));
        tryVariant("C  0x2A 32bit    ", "A1", idx, path2A(idx));
        tryVariant("D  0x28+0x28     ", "A1", idx, path28x2(idx));
        tryVariant("E  sym A1[276]   ", "A1", idx, pathSymBracket("A1", idx));
        tryVariant("F  sym A1.276    ", "A1", idx, pathSymDot("A1", idx));
        c.close();
    }
    static void tryVariant(String label, String tag, int idx, byte[] path) {
        tryVariant(label, tag, idx, path, 1);
    }
    static void tryVariant(String label, String tag, int idx, byte[] path, int count) {
        try {
            byte[] reply = c.readTagPathRaw(path, count);
            if (reply == null || reply.length < 8) {
                StringBuilder hx = new StringBuilder();
                if (reply != null) for (byte b : reply) hx.append(String.format("%02X ", b));
                System.out.println(label + " -> short reply len=" + (reply == null ? "null" : reply.length)
                        + " bytes: " + hx.toString().trim());
                return;
            }
            int general = reply[2] & 0xFF;
            if (general != 0) {
                System.out.println(label + " -> status " + String.format("0x%02X", general));
                return;
            }
            int type = (reply[4] & 0xFF) | ((reply[5] & 0xFF) << 8);
            StringBuilder hex = new StringBuilder();
            for (int i = 6; i < Math.min(14, reply.length); i++) hex.append(String.format("%02X ", reply[i]));
            double real = -1;
            if (reply.length >= 10) {
                long bits = 0;
                for (int i = 0; i < 4; i++) bits |= ((long)(reply[6+i] & 0xFF)) << (8*i);
                real = Float.intBitsToFloat((int) bits);
            }
            System.out.printf("%s -> type 0x%04X raw %s real=%.3f%n", label, type, hex.toString().trim(), real);
        } catch (Exception e) {
            System.out.println(label + " -> error: " + e.getMessage());
        }
    }
    static byte[] path8(int idx) { return build(0x28, new byte[]{(byte)(idx & 0xFF)}); }
    static byte[] pathStd(int idx) { return build(0x29, new byte[]{(byte)(idx & 0xFF), (byte)(idx >>> 8), 0}); }
    static byte[] path29NoPad(int idx) { return build(0x29, new byte[]{(byte)(idx & 0xFF), (byte)(idx >>> 8)}); }
    static byte[] path2A(int idx) { return build(0x2A, new byte[]{(byte)(idx & 0xFF), (byte)(idx >>> 8), (byte)(idx >>> 16), (byte)(idx >>> 24), 0}); }
    static byte[] path28x2(int idx) { return build2(new byte[]{0x28, (byte)(idx & 0xFF)}, new byte[]{0x28, (byte)((idx >>> 8) & 0xFF)}); }
    static byte[] pathSymBracket(String tag, int idx) { return sym(tag + "[" + idx + "]"); }
    static byte[] pathSymDot(String tag, int idx) { return sym(tag + "." + idx); }
    static byte[] build(int seg, byte[] payload) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] name = "A1".getBytes(StandardCharsets.UTF_8);
        p.write(0x91); p.write(name.length); p.write(name, 0, name.length);
        if ((name.length & 1) == 1) p.write(0);
        p.write(seg); p.write(payload, 0, payload.length);
        return p.toByteArray();
    }
    static byte[] build2(byte[] a, byte[] b) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] name = "A1".getBytes(StandardCharsets.UTF_8);
        p.write(0x91); p.write(name.length); p.write(name, 0, name.length);
        if ((name.length & 1) == 1) p.write(0);
        p.write(a, 0, a.length); p.write(b, 0, b.length);
        return p.toByteArray();
    }
    static byte[] sym(String full) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] name = full.getBytes(StandardCharsets.UTF_8);
        p.write(0x91); p.write(name.length); p.write(name, 0, name.length);
        if ((name.length & 1) == 1) p.write(0);
        return p.toByteArray();
    }
}
