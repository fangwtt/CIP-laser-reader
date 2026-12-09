import com.dsh.cip.*;
public class One {
    public static void main(String[] a) throws Exception {
        String host = a.length>0?a[0]:"192.168.0.23";
        int port = a.length>1?Integer.parseInt(a[1]):44818;
        boolean conn = a.length>2 && a[2].equals("c");
        CipClient c = new CipClient(host, port, 6000, conn);
        c.connect();
        for (int idx : new int[]{0, 276}) {
            try {
                TagChunk ch = c.readTag("A1", idx, 1, ValueType.AUTO);
                System.out.printf("A1[%d] ok: type=%s value=%s hex=%s%n", idx,
                    ch.typeName, ch.format(0), hex(ch.raw));
            } catch (Exception e) {
                System.out.printf("A1[%d] ERR: %s%n", idx, e);
            }
        }
        c.close();
    }
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format("%02X ",x));return s.toString().trim();}
}
