import com.dsh.cip.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class BigIdx {
    public static void main(String[] a) throws Exception {
        String host = a.length>0?a[0]:"192.168.0.23";
        int port = a.length>1?Integer.parseInt(a[1]):44818;
        CipClient c = new CipClient(host, port, 9000, true);
        c.connect();
        // encodings for 276
        byte[][] paths = new byte[][]{
            pathSeg("A1", 0x29, 276, 2, true, true),   // BE+pad
            pathSeg("A1", 0x2A, 276, 4, true, true),   // 32 BE+pad
            pathSeg("A1", 0x2A, 276, 4, true, false),  // 32 LE+pad
            pathSeg("A1", 0x29, 276, 2, false, true),  // LE+pad
            pathSeg28x2("A1", 276, false),             // 28 lo,28 hi
            pathSeg28x2("A1", 276, true),              // 28 hi,28 lo
        };
        String[] labels = {"29BE+pad","2ABE+pad","2ALE+pad","29LE+pad","28lo+28hi","28hi+28lo"};
        for (int i = 0; i < paths.length; i++) {
            try {
                byte[] r = c.readTagPathRaw(paths[i], 1);
                System.out.printf("A1[276] %s -> %.4f%n", labels[i], realAt(r));
            } catch (Exception e) {
                System.out.printf("A1[276] %s ERR %s%n", labels[i], e.getMessage());
            }
        }
        // other tags at 276 (BE+pad)
        for (String tag : new String[]{"A2","A3","B1","B2","C","D"}) {
            try {
                byte[] r = c.readTagPathRaw(pathSeg(tag, 0x29, 276, 2, true, true), 1);
                System.out.printf("%s[276] 29BE+pad -> %.4f%n", tag, realAt(r));
            } catch (Exception e) {
                System.out.printf("%s[276] ERR %s%n", tag, e.getMessage());
            }
        }
        c.close();
    }
    static byte[] pathSeg(String tag, int seg, int idx, int nBytes, boolean pad, boolean bigEndian) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] nm = tag.getBytes(StandardCharsets.UTF_8);
        p.write(0x91); p.write(nm.length); p.write(nm, 0, nm.length);
        if ((nm.length & 1) == 1) p.write(0);
        p.write(seg);
        for (int i = 0; i < nBytes; i++) {
            int shift = bigEndian ? (nBytes - 1 - i) * 8 : i * 8;
            p.write((idx >>> shift) & 0xFF);
        }
        if (pad) p.write(0);
        return p.toByteArray();
    }
    static byte[] pathSeg28x2(String tag, int idx, boolean hiFirst) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] nm = tag.getBytes(StandardCharsets.UTF_8);
        p.write(0x91); p.write(nm.length); p.write(nm, 0, nm.length);
        if ((nm.length & 1) == 1) p.write(0);
        int lo = idx & 0xFF, hi = (idx >>> 8) & 0xFF;
        if (hiFirst) { p.write(0x28); p.write(hi); p.write(0x28); p.write(lo); }
        else { p.write(0x28); p.write(lo); p.write(0x28); p.write(hi); }
        return p.toByteArray();
    }
    static double realAt(byte[] r) {
        if (r.length < 10) return Double.NaN;
        long bits = 0;
        for (int i = 0; i < 4; i++) bits |= ((long)(r[6+i] & 0xFF)) << (8*i);
        return Float.intBitsToFloat((int) bits);
    }
}
