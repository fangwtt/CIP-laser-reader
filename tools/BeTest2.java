import com.dsh.cip.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class BeTest2 {
    public static void main(String[] a) throws Exception {
        String host = a.length>0?a[0]:"192.168.0.23";
        int port = a.length>1?Integer.parseInt(a[1]):44818;
        CipClient c = new CipClient(host, port, 8000, true);
        c.connect();
        for (int idx : new int[]{0,1,2,17,20,21,255,256,270,276}) {
            byte[] path = pathBe(idx);
            for (int cnt : new int[]{1,2}) {
                try {
                    byte[] r = c.readTagPathRaw(path, cnt);
                    StringBuilder sb = new StringBuilder();
                    for (int k = 0; k + 6 < r.length; k += 4) {
                        long bits = 0;
                        for (int i = 0; i < 4; i++) bits |= ((long)(r[6+k+i] & 0xFF)) << (8*i);
                        sb.append(String.format("%.3f ", Float.intBitsToFloat((int) bits)));
                    }
                    System.out.printf("BE[%d] cnt%d -> %s%n", idx, cnt, sb.toString().trim());
                } catch (Exception e) {
                    System.out.printf("BE[%d] cnt%d ERR %s%n", idx, cnt, e.getMessage());
                }
            }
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
}
