import com.dsh.cip.*;
public class OneC {
    public static void main(String[] a) throws Exception {
        CipClient c = new CipClient(a[0], Integer.parseInt(a[1]), 6000, true);
        c.connect();
        TagChunk ch = c.readTag("C", 32, 1, ValueType.AUTO);
        System.out.println("C[32] = " + ch.format(0) + " type=" + ch.typeName);
        ch = c.readTag("A1", 276, 1, ValueType.AUTO);
        System.out.println("A1[276] = " + ch.format(0) + " type=" + ch.typeName);
        ch = c.readTag("A1", 255, 1, ValueType.AUTO);
        System.out.println("A1[255] = " + ch.format(0) + " type=" + ch.typeName);
        ch = c.readTag("A1", 284, 1, ValueType.AUTO);
        System.out.println("A1[284] = " + ch.format(0) + " type=" + ch.typeName);
        c.close();
    }
}
