import com.dsh.cip.*;

public class Scan {
    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "192.168.0.23";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 44818;
        CipClient c = new CipClient(host, port, 8000, true);
        c.connect();
        int nz = 0;
        int start = 0;
        while (start < 504) {
            int n = Math.min(120, 504 - start);
            TagChunk ch = c.readTag("A1", start, n, ValueType.AUTO);
            for (int i = 0; i < n; i++) {
                String real = ch.formatAs(i, ValueType.REAL);
                String dint = ch.formatAs(i, ValueType.DINT);
                double r = Double.parseDouble(real);
                if (r == 0.0) continue;
                nz++;
                if (nz <= 130 || Math.abs(r - 70.0) < 0.001 || Math.abs(r - 500.0) < 0.001
                        || Math.abs(r - 50.0) < 0.001 || r > 1e6 || r < -1e6) {
                    System.out.printf("A1[%d] real=%s dint=%s raw=%s%n", start + i, real, dint, hex(ch.raw, i*4, 4));
                }
            }
            start += n;
        }
        System.out.println("non-zero count = " + nz);
        c.close();
    }
    static String hex(byte[] b, int off, int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = off; i < off + len; i++) sb.append(String.format("%02X ", b[i]));
        return sb.toString().trim();
    }
}
