import com.dsh.cip.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class Last276 {
    public static void main(String[] a) throws Exception {
        String host = a.length>0?a[0]:"192.168.0.23";
        int port = a.length>1?Integer.parseInt(a[1]):44818;
        CipClient c = new CipClient(host, port, 10000, true);
        c.connect();
        byte[][] ps = new byte[][]{
            seg(0x2A, 276, 4, false, false),   // X1 2A LE nopad
            seg(0x2A, 276, 4, false, true),    // X2 2A BE nopad
            padFirst(0x29, 276, false),        // X3 29 pad+LE
            padFirst(0x29, 276, true),         // X4 29 pad+BE
            seg(0x28, 276 & 0xFF, 1, false, false), // X5 28 0x14
            seg(0x25, 276, 2, true, true),     // X6 25 BE+pad
            seg(0x29, 276, 2, true, true),     // X7 29 BE+pad (ref)
        };
        String[] names = {"X1 2ALE-nopad","X2 2ABE-nopad","X3 29pad+LE","X4 29pad+BE","X5 28trunc","X6 25BE+pad","X7 29BE+pad"};
        for (int i = 0; i < ps.length; i++) {
            try {
                byte[] r = c.readTagPathRaw(ps[i], 1);
                StringBuilder sb = new StringBuilder();
                for (int k = 6; k < r.length; k++) sb.append(String.format("%02X ", r[k]));
                System.out.printf("%s -> len=%d data=%s real=%.3f%n", names[i], r.length, sb.toString().trim(), realAt(r));
            } catch (Exception e) {
                System.out.println(names[i] + " ERR " + e.getMessage());
            }
        }
        // X8 count 3 with 29 BE+pad
        try {
            byte[] r = c.readTagPathRaw(seg(0x29, 276, 2, true, true), 3);
            StringBuilder sb = new StringBuilder();
            for (int k = 6; k < r.length; k += 4) {
                long bits = 0;
                for (int j = 0; j < 4; j++) bits |= ((long)(r[k+j] & 0xFF)) << (8*j);
                sb.append(String.format("%.3f ", Float.intBitsToFloat((int) bits)));
            }
            System.out.println("X8 29BE+pad cnt3 -> " + sb.toString().trim());
        } catch (Exception e) { System.out.println("X8 ERR " + e.getMessage()); }
        c.close();
    }
    static byte[] seg(int type, int idx, int nBytes, boolean pad, boolean be) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] nm = "A1".getBytes(StandardCharsets.UTF_8);
        p.write(0x91); p.write(nm.length); p.write(nm, 0, nm.length);
        if ((nm.length & 1) == 1) p.write(0);
        p.write(type);
        for (int i = 0; i < nBytes; i++) {
            int shift = be ? (nBytes - 1 - i) * 8 : i * 8;
            p.write((idx >>> shift) & 0xFF);
        }
        if (pad) p.write(0);
        return p.toByteArray();
    }
    static byte[] padFirst(int type, int idx, boolean be) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] nm = "A1".getBytes(StandardCharsets.UTF_8);
        p.write(0x91); p.write(nm.length); p.write(nm, 0, nm.length);
        if ((nm.length & 1) == 1) p.write(0);
        p.write(type); p.write(0);
        p.write(be ? (idx >>> 8) & 0xFF : idx & 0xFF);
        p.write(be ? idx & 0xFF : (idx >>> 8) & 0xFF);
        return p.toByteArray();
    }
    static double realAt(byte[] r) {
        if (r.length < 10) return Double.NaN;
        long bits = 0;
        for (int i = 0; i < 4; i++) bits |= ((long)(r[6+i] & 0xFF)) << (8*i);
        return Float.intBitsToFloat((int) bits);
    }
}
