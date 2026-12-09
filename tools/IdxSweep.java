import com.dsh.cip.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class IdxSweep {
    public static void main(String[] a) throws Exception {
        String host = a.length>0?a[0]:"192.168.0.23";
        int port = a.length>1?Integer.parseInt(a[1]):44818;
        CipClient c = new CipClient(host, port, 8000, true);
        c.connect();
        int[] targets = {1, 276};
        for (int idx : targets) {
            System.out.println("=== target " + idx + " (expect 20.0 if 1, 70.0 if 276) ===");
            tryV(c, "t1 0x28[" + idx + "]", pathSeg(0x28, idx, 1, false));
            tryV(c, "t2 0x29 LE+pad", pathSeg(0x29, idx, 2, true));
            tryV(c, "t3 0x29 BE+pad", pathSeg(0x29, idx, 2, true, true));
            tryV(c, "t4 0x2A 32+pad", pathSeg(0x2A, idx, 4, true));
            tryV(c, "t5 0x28lo+0x28hi", pathSeg2(idx, false));
            tryV(c, "t6 0x28hi+0x28lo", pathSeg2(idx, true));
            tryV(c, "t7 sym A1[%d]", sym("A1[" + idx + "]"));
            tryV(c, "t8 sym A1_%d", sym("A1_" + idx));
            tryV(c, "t9 0x29 LE nopad", pathSeg(0x29, idx, 2, false));
        }
        c.close();
    }
    static void tryV(CipClient c, String label, byte[] path) {
        try {
            byte[] r = c.readTagPathRaw(path, 1);
            StringBuilder hx = new StringBuilder();
            for (int i = 4; i < r.length; i++) hx.append(String.format("%02X ", r[i]));
            double real = Double.NaN;
            if (r.length >= 10) {
                long bits = 0;
                for (int i = 0; i < 4; i++) bits |= ((long)(r[6+i] & 0xFF)) << (8*i);
                real = Float.intBitsToFloat((int) bits);
            }
            System.out.printf("%-20s -> len=%d %s real=%.3f%n", label, r.length, hx.toString().trim(), real);
        } catch (Exception e) {
            System.out.printf("%-20s -> ERR %s%n", label, e.getMessage());
        }
    }
    static byte[] pathSeg(int seg, int idx, int nBytes, boolean pad) { return pathSeg(seg, idx, nBytes, pad, false); }
    static byte[] pathSeg(int seg, int idx, int nBytes, boolean pad, boolean bigEndian) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] nm = "A1".getBytes(StandardCharsets.UTF_8);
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
    static byte[] pathSeg2(int idx, boolean hiFirst) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] nm = "A1".getBytes(StandardCharsets.UTF_8);
        p.write(0x91); p.write(nm.length); p.write(nm, 0, nm.length);
        if ((nm.length & 1) == 1) p.write(0);
        int lo = idx & 0xFF, hi = (idx >>> 8) & 0xFF;
        if (hiFirst) { p.write(0x28); p.write(hi); p.write(0x28); p.write(lo); }
        else { p.write(0x28); p.write(lo); p.write(0x28); p.write(hi); }
        return p.toByteArray();
    }
    static byte[] sym(String full) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] nm = full.getBytes(StandardCharsets.UTF_8);
        p.write(0x91); p.write(nm.length); p.write(nm, 0, nm.length);
        if ((nm.length & 1) == 1) p.write(0);
        return p.toByteArray();
    }
}
