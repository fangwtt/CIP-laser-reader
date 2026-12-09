import com.dsh.cip.CipClient;
import com.dsh.cip.TagChunk;
import com.dsh.cip.ValueType;

public final class CipClientTest {
    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 44818;
        CipClient client = new CipClient("127.0.0.1", port, 3000);
        client.connect();
        System.out.println("registered session OK, connected=" + client.isConnected());

        TagChunk first = client.readTag("A1", 0, 1, ValueType.AUTO);
        check("first type", first.typeName, "REAL");
        check("first value", first.format(0), "1");
        check("first width", String.valueOf(first.width), "4");
        if (first.raw.length != 4) throw new AssertionError("raw length " + first.raw.length);

        TagChunk run = client.readTag("A1", 298, 5, ValueType.AUTO);
        check("run type", run.typeName, "REAL");
        check("run start", run.format(0), "75.5");
        check("run end", run.format(4), "76.5");

        client.writeTag("A1", 300, ValueType.REAL, new double[]{123.5d});
        TagChunk written = client.readTag("A1", 300, 1, ValueType.AUTO);
        check("write A1[300]", written.format(0), "123.5");
        check("reinterpret DINT", written.formatAs(0, ValueType.DINT),
                Integer.toString(Float.floatToIntBits(123.5f)));
        if (written.hex(0).length() < 8) throw new AssertionError("hex=" + written.hex(0));

        client.writeTag("A", 7, ValueType.REAL, new double[]{1.0d});
        check("apply A[7]", client.readTag("A", 7, 1, ValueType.AUTO).format(0), "1");

        client.writeTag("B2", 499, ValueType.REAL, new double[]{-4.5d});
        check("write B2[499]", client.readTag("B2", 499, 1, ValueType.AUTO).format(0), "-4.5");

        client.writeTag("C", 1599, ValueType.REAL, new double[]{42.0d});
        check("write C[1599]", client.readTag("C", 1599, 1, ValueType.AUTO).format(0), "42");

        client.writeTag("A1", 0, ValueType.REAL, new double[]{10.0d});
        client.writeTag("A1", 1, ValueType.REAL, new double[]{20.0d});
        client.writeTag("A1", 2, ValueType.REAL, new double[]{30.0d});
        TagChunk multi = client.readTag("A1", 0, 3, ValueType.AUTO);
        check("multi 0", multi.format(0), "10");
        check("multi 1", multi.format(1), "20");
        check("multi 2", multi.format(2), "30");
        System.out.println("A1 READ/WRITE OK, type=" + first.typeName
                + ", hex=" + written.hex(0));

        try {
            client.readTag("NO_SUCH_TAG", 0, 1, ValueType.AUTO);
            throw new AssertionError("expected tag-not-found error");
        } catch (Exception e) {
            if (!e.getMessage().contains("路径目标未知")) {
                throw new AssertionError("unexpected error: " + e.getMessage());
            }
            System.out.println("tag-not-found error OK: " + e.getMessage());
        }
        client.close();

        CipClient connected = new CipClient("127.0.0.1", port, 3000, true);
        connected.connect();
        check("connected read", connected.readTag("A2", 10, 1, ValueType.AUTO).format(0), "3.5");
        connected.writeTag("A2", 10, ValueType.REAL, new double[]{88.25d});
        check("connected write", connected.readTag("A2", 10, 1, ValueType.AUTO).format(0), "88.25");
        connected.close();
        System.out.println("CONNECTED MODE OK");

        System.out.println("ALL TESTS PASSED");
    }

    private static void check(String what, String actual, String expected) {
        if (!expected.equals(actual)) {
            throw new AssertionError(what + " = " + actual + ", expected " + expected);
        }
    }
}
