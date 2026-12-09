import com.dsh.cip.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class BeScan {
    public static void main(String[] a) throws Exception {
        String host = a.length>0?a[0]:"192.168.0.23";
        int port = a.length>1?Integer.parseInt(a[1]):44818;
        CipClient c = new CipClient(host, port, 9000, true);
        c.connect();
        StringBuilder zeros = new StringBuilder();
        for (int idx = 0; idx <= 260; idx++) {
            byte[] r = c.readTagPathRaw(pathBe(idx), 1);
            double v = realAt(r);
            if (v != 0.0) {
                if (idx < 60 || Math.abs(v - 70.0) < 0.001 || Math.abs(v - 50.0) < 0.001
                        || idx >= 240) {
                    System.out.printf("BE[%d] = %.4f%n", idx, v);
                }
            }
        }
        // common A
        System.out.println("--- tag A (common) ---");
        for (int idx = 0; idx <= 16; idx++) {
            byte[] r = c.readTagPathRaw(pathBeTag("A", idx), 1);
            double v = realAt(r);
            long bits = 0;
            for (int i = 0; i < 4; i++) bits |= ((long)(r[6+i] & 0xFF)) << (8*i);
            System.out.printf("A[%d] = %.6f  dint=%d raw=%s%n", idx, v, (int) bits, hex(r, 6, 4));
        }
        c.close();
    }
    static byte[] pathBe(int idx) { return pathBeTag("A1", idx); }
    static byte[] pathBeTag(String tag, int idx) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] nm = tag.getBytes(StandardCharsets.UTF_8);
        p.write(0x91); p.write(nm.length); p.write(nm, 0, nm.length);
        if ((nm.length & 1) == 1) p.write(0);
        p.write(0x29); p.write((idx >>> 8) & 0xFF); p.write(idx & 0xFF); p.write(0);
        return p.toByteArray();
    }
    static double realAt(byte[] r) {
        if (r.length < 10) return Double.NaN;
        long bits = 0;
        for (int i = 0; i < 4; i++) bits |= ((long)(r[6+i] & 0xFF)) << (8*i);
        return Float.intBitsToFloat((int) bits);
    }
    static String hex(byte[] b, int off, int len) {
        StringBuilder s = new StringBuilder();
        for (int i = off; i < off + len; i++) s.append(String.format("%02X ", b[i]));
        return s.toString().trim();
    }
}
