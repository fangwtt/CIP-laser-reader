import com.dsh.cip.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class SymDump {
    public static void main(String[] a) throws Exception {
        String host = a.length>0?a[0]:"192.168.0.23";
        int port = a.length>1?Integer.parseInt(a[1]):44818;
        CipClient c = new CipClient(host, port, 10000, true);
        c.connect();
        int found = 0;
        for (int inst = 1; inst <= 400 && found < 80; inst++) {
            byte[] req = inst <= 255
                    ? new byte[]{0x01, 0x02, 0x20, 0x6B, 0x24, (byte) inst}
                    : new byte[]{0x01, 0x03, 0x20, 0x6B, 0x25, (byte)(inst & 0xFF), (byte)((inst >>> 8) & 0xFF), 0x00};
            try {
                byte[] r = c.readTagPathRawRaw(req);
                if (r.length >= 6 && (r[2] & 0xFF) == 0) {
                    // attributes follow: attr1 = symbol name (STRING: count + chars) at offset 4
                    int off = 4;
                    String name = parseString(r, off);
                    if (name != null && !name.isEmpty()) {
                        System.out.println(inst + ": " + name);
                        found++;
                    }
                } else if (r.length >= 4 && (r[2] & 0xFF) == 0x0E) {
                    break; // no more instances
                }
            } catch (Exception e) {
                System.out.println("inst " + inst + " ERR " + e.getMessage());
            }
        }
        System.out.println("found=" + found);
        c.close();
    }
    static String parseString(byte[] b, int off) {
        try {
            int len = b[off] & 0xFF;
            if (len == 0 || off + 1 + len > b.length) return null;
            return new String(b, off + 1, len, StandardCharsets.UTF_8);
        } catch (Exception e) { return null; }
    }
}
