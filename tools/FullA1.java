import com.dsh.cip.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class FullA1 {
    public static void main(String[] a) throws Exception {
        String host = a.length>0?a[0]:"192.168.0.23";
        int port = a.length>1?Integer.parseInt(a[1]):44818;
        CipClient c = new CipClient(host, port, 10000, true);
        c.connect();
        for (int idx = 0; idx <= 255; idx++) {
            byte[] r = c.readTagPathRaw(pathBe(idx), 1);
            double v = realAt(r);
            System.out.printf("%d=%.3f%n", idx, v);
        }
        c.close();
    }
    static byte[] pathBe(int idx) {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        byte[] nm = "A1".getBytes(StandardCharsets.UTF_8);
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
}
