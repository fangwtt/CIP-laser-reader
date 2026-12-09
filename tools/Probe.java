import com.dsh.cip.*;

public class Probe {
    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "192.168.0.23";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 44818;
        boolean connected = args.length > 2 && args[2].equals("c");
        CipClient c = new CipClient(host, port, 5000, connected);
        c.connect();
        System.out.println("=== A1[270..290] AUTO ===");
        try {
            TagChunk ch = c.readTag("A1", 270, 21, ValueType.AUTO);
            for (int i = 0; i < 21; i++) {
                int idx = 270 + i;
                System.out.printf("A1[%d] type=%s raw=%s real=%s dint=%s%n", idx,
                        ch.typeName, hex(ch.raw, i * 4, 4),
                        fmt(ch.formatAs(i, ValueType.REAL)),
                        fmt(ch.formatAs(i, ValueType.DINT)));
            }
        } catch (Exception e) { System.out.println("A1 270 fail: " + e); }
        System.out.println("=== common A[0..16] AUTO ===");
        try {
            TagChunk ch = c.readTag("A", 0, 17, ValueType.AUTO);
            for (int i = 0; i < 17; i++) {
                System.out.printf("A[%d] type=%s raw=%s real=%s dint=%s%n", i,
                        ch.typeName, hex(ch.raw, i * 4, 4),
                        fmt(ch.formatAs(i, ValueType.REAL)),
                        fmt(ch.formatAs(i, ValueType.DINT)));
            }
        } catch (Exception e) { System.out.println("common A fail: " + e); }
        c.close();
    }
    static String hex(byte[] b, int off, int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = off; i < off + len; i++) sb.append(String.format("%02X ", b[i]));
        return sb.toString().trim();
    }
    static String fmt(String s) { return s == null ? "-" : s; }
}
